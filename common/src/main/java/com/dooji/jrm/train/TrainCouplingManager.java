package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class TrainCouplingManager {
    private static final double couplerDistance = 0.75;
    private static final Map<UUID, PendingSelection> selectionsByPlayer = new HashMap<>();
    private static final Map<UUID, PendingCouple> pendingCouplesByPlayer = new HashMap<>();
    private static final Map<Level, Long> lastTickByLevel = new HashMap<>();

    public static void selectCoupler(Player player, TrainEntity train, TrainCouplerEnd end) {
        if (player == null || train == null || train.level().isClientSide) {
            return;
        }

        if (!isCouplerAvailable(train)) {
            player.displayClientMessage(Component.translatable("message.jrm.coupling.coupler_must_be_end"), true);
            return;
        }

        UUID playerId = player.getUUID();
        if (pendingCouplesByPlayer.remove(playerId) != null) {
            player.displayClientMessage(Component.translatable("message.jrm.coupling.canceled"), true);
            return;
        }

        PendingSelection existingSelection = selectionsByPlayer.get(playerId);
        if (existingSelection == null) {
            selectionsByPlayer.put(playerId, new PendingSelection(train, end));
            player.displayClientMessage(Component.translatable("message.jrm.coupling.select_other"), true);
            return;
        }

        if (existingSelection.train == train && existingSelection.end == end) {
            selectionsByPlayer.remove(playerId);
            player.displayClientMessage(Component.translatable("message.jrm.coupling.selection_cleared"), true);
            return;
        }

        if (existingSelection.train == train) {
            selectionsByPlayer.put(playerId, new PendingSelection(train, end));
            player.displayClientMessage(Component.translatable("message.jrm.coupling.selection_updated"), true);
            return;
        }

        if (!isCouplerAvailable(existingSelection.train)) {
            selectionsByPlayer.remove(playerId);
            player.displayClientMessage(Component.translatable("message.jrm.coupling.coupler_must_be_end"), true);
            return;
        }

        PendingCouple pendingCouple = new PendingCouple(playerId, existingSelection.train, existingSelection.end, train, end);
        pendingCouplesByPlayer.put(playerId, pendingCouple);
        selectionsByPlayer.remove(playerId);
        player.displayClientMessage(Component.translatable("message.jrm.coupling.ready_move_together"), true);
    }

    public static void tick(Level level) {
        if (level == null || level.isClientSide) {
            return;
        }

        long gameTime = level.getGameTime();
        Long lastTick = lastTickByLevel.get(level);
        if (lastTick != null && lastTick == gameTime) {
            return;
        }

        lastTickByLevel.put(level, gameTime);

        Iterator<Map.Entry<UUID, PendingCouple>> iterator = pendingCouplesByPlayer.entrySet().iterator();
        while (iterator.hasNext()) {
            PendingCouple pendingCouple = iterator.next().getValue();
            TrainEntity firstTrain = pendingCouple.leading;
            TrainEntity secondTrain = pendingCouple.trailing;
            if (firstTrain == null || secondTrain == null || firstTrain.isRemoved() || secondTrain.isRemoved()) {
                iterator.remove();
                continue;
            }

            if (firstTrain.level() != level || secondTrain.level() != level) {
                iterator.remove();
                continue;
            }

            Vec3 firstCouplerPosition = firstTrain.getCouplerPosition(pendingCouple.leadingEnd);
            Vec3 secondCouplerPosition = secondTrain.getCouplerPosition(pendingCouple.trailingEnd);
            if (firstCouplerPosition.distanceTo(secondCouplerPosition) > couplerDistance) {
                continue;
            }

            Player player = level.getPlayerByUUID(pendingCouple.playerId);
            OrderedCouple orderedCouple = resolveOrderByConsistRole(firstTrain, secondTrain);
            boolean coupled = orderedCouple != null && TrainConsistManager.couple(orderedCouple.leading, orderedCouple.trailing);
            if (player != null) {
                player.displayClientMessage(coupled ? Component.translatable("message.jrm.coupling.success") : Component.translatable("message.jrm.coupling.failed"), true);
            }

            iterator.remove();
        }
    }

    private static boolean isCouplerAvailable(TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        return consist == null || consist.isLead(train) || consist.isTail(train);
    }

    private static OrderedCouple resolveOrderByConsistRole(TrainEntity firstTrain, TrainEntity secondTrain) {
        if (firstTrain == null || secondTrain == null || firstTrain == secondTrain) {
            return null;
        }

        boolean firstIsTail = isTailOrSingle(firstTrain);
        boolean firstIsLead = isLeadOrSingle(firstTrain);
        boolean secondIsTail = isTailOrSingle(secondTrain);
        boolean secondIsLead = isLeadOrSingle(secondTrain);
        if (firstIsTail && secondIsLead) {
            return new OrderedCouple(firstTrain, secondTrain);
        }

        if (secondIsTail && firstIsLead) {
            return new OrderedCouple(secondTrain, firstTrain);
        }

        if (firstIsTail && firstIsLead && secondIsTail && secondIsLead) {
            return new OrderedCouple(firstTrain, secondTrain);
        }

        return null;
    }

    private static boolean isTailOrSingle(TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        return consist == null || consist.isTail(train);
    }

    private static boolean isLeadOrSingle(TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        return consist == null || consist.isLead(train);
    }

    private record PendingSelection(TrainEntity train, TrainCouplerEnd end) {}
    private record PendingCouple(UUID playerId, TrainEntity leading, TrainCouplerEnd leadingEnd, TrainEntity trailing, TrainCouplerEnd trailingEnd) {}
    private record OrderedCouple(TrainEntity leading, TrainEntity trailing) {}
}
