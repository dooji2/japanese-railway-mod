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

        UUID playerId = player.getUUID();
        if (!isCouplerAvailable(train, end)) {
            boolean uncoupled = TrainConsistManager.uncouple(train, end);
            if (uncoupled) {
                selectionsByPlayer.remove(playerId);
                pendingCouplesByPlayer.remove(playerId);
                player.displayClientMessage(Component.translatable("message.jrm.coupling.uncoupled"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.jrm.coupling.uncouple_failed"), true);
            }

            return;
        }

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

        if (!isCouplerAvailable(existingSelection.train, existingSelection.end)) {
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
            boolean coupled = TrainConsistManager.couple(firstTrain, pendingCouple.leadingEnd, secondTrain, pendingCouple.trailingEnd);
            if (player != null) {
                player.displayClientMessage(coupled ? Component.translatable("message.jrm.coupling.success") : Component.translatable("message.jrm.coupling.failed"), true);
            }

            iterator.remove();
        }
    }

    private static boolean isCouplerAvailable(TrainEntity train, TrainCouplerEnd end) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        return consist == null || consist.isCouplerAvailable(train, end);
    }

    private record PendingSelection(TrainEntity train, TrainCouplerEnd end) {}
    private record PendingCouple(UUID playerId, TrainEntity leading, TrainCouplerEnd leadingEnd, TrainEntity trailing, TrainCouplerEnd trailingEnd) {}
}
