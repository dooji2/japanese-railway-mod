package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.SelectionHintPayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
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
        UUID playerId = player.getUUID();
        if (!isCouplerAvailable(train, end)) {
            boolean uncoupled = TrainConsistManager.uncouple(train, end);
            if (uncoupled) {
                selectionsByPlayer.remove(playerId);
                pendingCouplesByPlayer.remove(playerId);
                clearHint(player);
                player.displayClientMessage(Component.translatable("message.jrm.coupling.uncoupled"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.jrm.coupling.uncouple_failed"), true);
            }

            return;
        }

        if (pendingCouplesByPlayer.remove(playerId) != null) {
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.coupling.canceled"), true);
            return;
        }

        PendingSelection existingSelection = selectionsByPlayer.get(playerId);
        if (existingSelection == null) {
            selectionsByPlayer.put(playerId, new PendingSelection(train, end));
            showHint(player, "message.jrm.coupling.select_other");
            return;
        }

        if (existingSelection.train == train && existingSelection.end == end) {
            selectionsByPlayer.remove(playerId);
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.coupling.selection_cleared"), true);
            return;
        }

        if (existingSelection.train == train) {
            selectionsByPlayer.put(playerId, new PendingSelection(train, end));
            showHint(player, "message.jrm.coupling.select_other");
            player.displayClientMessage(Component.translatable("message.jrm.coupling.selection_updated"), true);
            return;
        }

        if (!isCouplerAvailable(existingSelection.train, existingSelection.end)) {
            selectionsByPlayer.remove(playerId);
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.coupling.coupler_must_be_end"), true);
            return;
        }

        PendingCouple pendingCouple = new PendingCouple(playerId, existingSelection.train, existingSelection.end, train, end);
        pendingCouplesByPlayer.put(playerId, pendingCouple);
        selectionsByPlayer.remove(playerId);
        showHint(player, "message.jrm.coupling.ready_move_together");
    }

    public static void tick(Level level) {
        long gameTime = level.getGameTime();
        Long lastTick = lastTickByLevel.get(level);
        if (lastTick != null && lastTick == gameTime) {
            return;
        }

        lastTickByLevel.put(level, gameTime);
        ServerLevel serverLevel = (ServerLevel) level;

        Iterator<Map.Entry<UUID, PendingSelection>> selectionIterator = selectionsByPlayer.entrySet().iterator();
        while (selectionIterator.hasNext()) {
            Map.Entry<UUID, PendingSelection> entry = selectionIterator.next();
            PendingSelection pendingSelection = entry.getValue();
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(entry.getKey());
            if (pendingSelection.train.isRemoved() || pendingSelection.train.level() != level) {
                if (player != null) {
                    clearHint(player);
                }

                selectionIterator.remove();
                continue;
            }

            if (player == null) {
                selectionIterator.remove();
                continue;
            }

            if (player.level() != level) {
                clearHint(player);
                selectionIterator.remove();
                continue;
            }

            if (!isCouplerAvailable(pendingSelection.train, pendingSelection.end)) {
                clearHint(player);
                selectionIterator.remove();
            }
        }

        Iterator<Map.Entry<UUID, PendingCouple>> iterator = pendingCouplesByPlayer.entrySet().iterator();
        while (iterator.hasNext()) {
            PendingCouple pendingCouple = iterator.next().getValue();
            TrainEntity firstTrain = pendingCouple.leading;
            TrainEntity secondTrain = pendingCouple.trailing;
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(pendingCouple.playerId);
            if (firstTrain.isRemoved() || secondTrain.isRemoved()) {
                if (player != null) {
                    clearHint(player);
                }

                iterator.remove();
                continue;
            }

            if (firstTrain.level() != level || secondTrain.level() != level) {
                if (player != null) {
                    clearHint(player);
                }

                iterator.remove();
                continue;
            }

            if (player == null) {
                iterator.remove();
                continue;
            }

            if (player.level() != level) {
                clearHint(player);
                iterator.remove();
                continue;
            }

            Vec3 firstCouplerPosition = firstTrain.getCouplerPosition(pendingCouple.leadingEnd);
            Vec3 secondCouplerPosition = secondTrain.getCouplerPosition(pendingCouple.trailingEnd);
            if (firstCouplerPosition.distanceTo(secondCouplerPosition) > couplerDistance) {
                continue;
            }

            clearHint(player);
            boolean coupled = TrainConsistManager.couple(firstTrain, pendingCouple.leadingEnd, secondTrain, pendingCouple.trailingEnd);
            player.displayClientMessage(coupled ? Component.translatable("message.jrm.coupling.success") : Component.translatable("message.jrm.coupling.failed"), true);

            iterator.remove();
        }
    }

    private static boolean isCouplerAvailable(TrainEntity train, TrainCouplerEnd end) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        return consist == null || consist.isCouplerAvailable(train, end);
    }

    private static void showHint(Player player, String messageKey) {
        Services.PLATFORM.sendToPlayer((ServerPlayer) player, new SelectionHintPayload(SelectionHintPayload.Source.COUPLING, messageKey));
    }

    private static void clearHint(Player player) {
        Services.PLATFORM.sendToPlayer((ServerPlayer) player, SelectionHintPayload.clear(SelectionHintPayload.Source.COUPLING));
    }

    private record PendingSelection(TrainEntity train, TrainCouplerEnd end) {}
    private record PendingCouple(UUID playerId, TrainEntity leading, TrainCouplerEnd leadingEnd, TrainEntity trailing, TrainCouplerEnd trailingEnd) {}
}
