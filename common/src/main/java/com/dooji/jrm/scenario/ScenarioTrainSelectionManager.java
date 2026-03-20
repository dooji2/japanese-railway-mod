package com.dooji.jrm.scenario;

import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class ScenarioTrainSelectionManager {
    private static final Set<UUID> selectingPlayers = new HashSet<>();

    private ScenarioTrainSelectionManager() {
    }

    public static void setSelecting(ServerPlayer player, boolean selecting) {
        if (selecting) {
            selectingPlayers.add(player.getUUID());
            return;
        }

        selectingPlayers.remove(player.getUUID());
    }

    public static boolean isSelecting(ServerPlayer player) {
        return selectingPlayers.contains(player.getUUID());
    }
}
