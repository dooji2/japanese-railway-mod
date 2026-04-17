package com.dooji.jrm.scenario;

import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ScenarioTrainSelectionManager {
    private static final Set<UUID> selectingPlayers = ConcurrentHashMap.newKeySet();

    private ScenarioTrainSelectionManager() {
    }

    public static void setSelecting(ServerPlayer player, boolean selecting) {
        if (player == null) {
            return;
        }

        if (selecting) {
            selectingPlayers.add(player.getUUID());
            return;
        }

        clearSelecting(player);
    }

    public static void clearSelecting(ServerPlayer player) {
        if (player == null) {
            return;
        }

        selectingPlayers.remove(player.getUUID());
    }

    public static boolean isSelecting(ServerPlayer player) {
        if (player == null) {
            return false;
        }

        return selectingPlayers.contains(player.getUUID());
    }
}
