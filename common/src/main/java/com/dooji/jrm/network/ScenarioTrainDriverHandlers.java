package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainSelectionManager;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

public final class ScenarioTrainDriverHandlers {
    private ScenarioTrainDriverHandlers() {
    }

    public static void handleRouteSave(ServerPlayer player, UUID consistId, List<UUID> routeIds, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
        if (player == null || consistId == null) {
            return;
        }

        boolean running = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId).running() || ScenarioTrainAiController.isRunning(player.serverLevel(), consistId);
        List<UUID> routeIdsToSave = routeIds == null ? List.of() : routeIds;
        ScenarioTrainRouteRegistry.get(player.serverLevel()).setRoute(consistId, routeIdsToSave);
        ScenarioTrainDriverRegistry.get(player.serverLevel()).setService(consistId, serviceType, serviceName, serviceBackgroundColor, serviceTextColor);
        ScenarioTrainDriverController.onRouteChanged(player.serverLevel(), consistId);
        syncSelectedTrain(player, consistId);
        if (!running) {
            ScriptSync.broadcastTrain(player.serverLevel());
        }
    }

    public static void handleToggle(ServerPlayer player, UUID consistId, boolean enabled) {
        if (player == null || consistId == null) {
            return;
        }

        boolean running = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId).running() || ScenarioTrainAiController.isRunning(player.serverLevel(), consistId);
        ScenarioTrainDriverController.setEnabled(player.serverLevel(), consistId, enabled);
        syncSelectedTrain(player, consistId);
        if (enabled || !running) {
            ScriptSync.broadcastTrain(player.serverLevel());
        }
    }

    public static void handleLoop(ServerPlayer player, UUID consistId, boolean loopRoute) {
        if (player == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverController.setLoopRoute(player.serverLevel(), consistId, loopRoute);
        syncSelectedTrain(player, consistId);
        ScriptSync.broadcastTrain(player.serverLevel());
    }

    public static void handleStart(ServerPlayer player, UUID consistId) {
        if (player == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverController.startNow(player.serverLevel(), consistId);
        syncSelectedTrain(player, consistId);
    }

    public static void syncSelectedTrain(ServerPlayer player, UUID consistId) {
        if (player == null || consistId == null) {
            return;
        }

        ScenarioTrainSelectionManager.clearSelecting(player);
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(player.serverLevel());
        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId);
        Services.PLATFORM.sendToPlayer(player, new ScenarioSelectedTrainSyncPayload(
                consistId,
                routeRegistry.route(consistId),
                driverState.enabled(),
                driverState.loopRoute(),
                driverState.serviceType(),
                driverState.serviceName(),
                driverState.serviceBackgroundColor(),
                driverState.serviceTextColor()
        ));
    }
}
