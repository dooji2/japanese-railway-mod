package com.dooji.jrm.network;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.item.TrainItem;
import com.dooji.jrm.item.TrainItem.TrainPlacement;
import com.dooji.jrm.network.ScenarioTrainSpawnPayload.Car;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainDriverHandlers {
    private ScenarioTrainDriverHandlers() {
    }

    public static void handleSpawn(ServerPlayer player, ScenarioTrainSpawnPayload payload) {
        boolean spawned = spawnConsist(player, payload);
        Services.PLATFORM.sendToPlayer(player, new ScenarioTrainSpawnResultPayload(payload.requestId(), spawned));
    }

    private static boolean spawnConsist(ServerPlayer player, ScenarioTrainSpawnPayload payload) {
        if (!player.isHolding(JRMItems.scenarioEditor) || payload.cars().isEmpty()) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        List<PathSection> sections = ScenarioSidingMarkerRegistry.get(level).spawnPath(level, payload.sidingMarkerId());
        if (sections.isEmpty()) {
            return false;
        }

        double sidingLength = ScenarioRailPathing.sectionsLength(sections);
        Map<ResourceLocation, TrainDefinition> definitions = new HashMap<>();
        double consistLength = 0.0;
        for (Car car : payload.cars()) {
            TrainDefinition definition = definitions.get(car.modelId());
            if (definition == null) {
                definition = TrainRegistry.get(car.modelId());
                if (!definition.id().equals(car.modelId())) {
                    CompoundTag profile = payload.runtimeProfiles().get(car.modelId());
                    if (profile == null || !player.hasPermissions(4)) {
                        return false;
                    }

                    definition = TrainRuntimeProfile.load(profile, definition, car.modelId());
                }

                if (!definition.id().equals(car.modelId()) || definition.couplerFrontOffset() <= 0.0 || definition.couplerRearOffset() >= 0.0) {
                    return false;
                }

                definitions.put(car.modelId(), definition);
            }

            consistLength += definition.coupledLength();
        }

        if (consistLength > sidingLength + 1.0e-6 || RailSignalRegistry.get(level).isPathOccupied(level, sections)) {
            return false;
        }

        double distance = (sidingLength - consistLength) * 0.5;
        List<TrainPlacement> placements = new ArrayList<>();
        for (Car car : payload.cars()) {
            TrainDefinition definition = definitions.get(car.modelId());
            int forwardSign = car.inverted() ? 1 : -1;
            double center = distance + (car.inverted() ? -definition.couplerRearOffset() : definition.couplerFrontOffset());
            double frontDistance = center + definition.resolvedFrontOffset() * forwardSign;
            double rearDistance = center + definition.resolvedRearOffset() * forwardSign;
            if (!(center >= 0.0 && center <= sidingLength
                    && frontDistance >= 0.0 && frontDistance <= sidingLength
                    && rearDistance >= 0.0 && rearDistance <= sidingLength)) {
                return false;
            }

            RailAnchor centerAnchor = ScenarioRailPathing.pointAtDistance(sections, center).toAnchor();
            RailAnchor frontAnchor = ScenarioRailPathing.pointAtDistance(sections, frontDistance).toAnchor();
            RailAnchor rearAnchor = ScenarioRailPathing.pointAtDistance(sections, rearDistance).toAnchor();
            TrainPlacement placement = TrainItem.preparePlacement(level, definition, centerAnchor, frontAnchor, rearAnchor, forwardSign);
            if (placement == null) {
                return false;
            }

            placements.add(placement);
            distance += definition.coupledLength();
        }

        List<TrainConsist.Entry> entries = new ArrayList<>();
        for (int i = 0; i < placements.size(); i++) {
            TrainEntity train = TrainItem.spawnTrain(level, placements.get(i));
            if (train == null) {
                for (TrainConsist.Entry entry : entries) {
                    entry.train().discard();
                }

                return false;
            }

            entries.add(new TrainConsist.Entry(train, payload.cars().get(i).inverted()));
        }

        if (entries.size() > 1) {
            TrainConsistManager.register(TrainConsist.createConsist(entries.getFirst().train().getConsistId(), entries));
        }

        return true;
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
