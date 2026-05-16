package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

public final class ScenarioTrainDriverHandlers {
    private ScenarioTrainDriverHandlers() {
    }

    public static void handleRouteSave(ServerPlayer player, UUID consistId, List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
        boolean running = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId).running() || ScenarioTrainAiController.isRunning(player.serverLevel(), consistId);
        ScenarioTrainRouteRegistry.get(player.serverLevel()).setTaskEntries(consistId, taskEntries);
        ScenarioTrainDriverRegistry.get(player.serverLevel()).setService(consistId, serviceType, serviceName, serviceBackgroundColor, serviceTextColor);
        ScenarioTrainDriverController.onRouteChanged(player.serverLevel(), consistId);
        if (ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId).enabled()) {
            ScenarioTrainDriverController.startNow(player.serverLevel(), consistId);
        }
        syncSelectedTrain(player, consistId);
        if (!running) {
            ScriptSync.broadcastTrain(player.serverLevel());
        }
    }

    public static void handleToggle(ServerPlayer player, UUID consistId, boolean enabled) {
        boolean running = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId).running() || ScenarioTrainAiController.isRunning(player.serverLevel(), consistId);
        ScenarioTrainDriverController.setEnabled(player.serverLevel(), consistId, enabled);
        if (enabled) {
            ScenarioTrainDriverController.startNow(player.serverLevel(), consistId);
        }
        syncSelectedTrain(player, consistId);
        if (enabled || !running) {
            ScriptSync.broadcastTrain(player.serverLevel());
        }
    }

    public static void handleLoop(ServerPlayer player, UUID consistId, boolean loopRoute) {
        ScenarioTrainDriverController.setLoopRoute(player.serverLevel(), consistId, loopRoute);
        syncSelectedTrain(player, consistId);
        ScriptSync.broadcastTrain(player.serverLevel());
    }

    public static void handleStart(ServerPlayer player, UUID consistId) {
        ScenarioTrainDriverController.startSchedule(player.serverLevel(), consistId);
        syncSelectedTrain(player, consistId);
    }

    public static void syncSelectedTrain(ServerPlayer player, UUID consistId) {
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(player.serverLevel());
        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(player.serverLevel()).state(consistId);
        Services.PLATFORM.sendToPlayer(player, new ScenarioSelectedTrainSyncPayload(
                consistId,
                routeRegistry.taskEntries(consistId),
                driverState.enabled(),
                driverState.loopRoute(),
                driverState.serviceType(),
                driverState.serviceName(),
                driverState.serviceBackgroundColor(),
                driverState.serviceTextColor()
        ));
    }
}
