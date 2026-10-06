package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioAssignedTrainTargets.AssignedTarget;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class ScenarioTrainAiRuntime {
    static final double trainSearchRadius = 256.0;
    static final long controlStepTicks = 10L;
    static final long platformDoorDelayTicks = 20L;
    static final double stopSnapDistance = 0.35;
    static final double stationArrivalSpeedMs = 0.18;
    static final double unlimitedCruiseSpeedKmh = 30.0;
    static final double cautionSignalSpeedKmh = 25.0;
    static final double signalControlMarginM = 2.0;
    static final double routeCommitProgressM = 2.0;

    private static final Map<ResourceKey<Level>, Map<UUID, ActiveRoute>> activeRoutesByDimension = new HashMap<>();

    private ScenarioTrainAiRuntime() {
    }

    static void clear() {
        activeRoutesByDimension.clear();
    }

    static Map<UUID, ActiveRoute> routes(Level level) {
        return activeRoutesByDimension.computeIfAbsent(level.dimension(), key -> new HashMap<>());
    }

    static List<AssignedTarget> enabledRouteTargets(ServerLevel level, UUID consistId) {
        return ScenarioAssignedTrainTargets.resolve(level, consistId);
    }

    static TrainBogieEntity bogieEntity(Level level, int bogieEntityId) {
        if (level == null || bogieEntityId == -1) {
            return null;
        }

        Entity entity = level.getEntity(bogieEntityId);
        if (entity instanceof TrainBogieEntity bogie) {
            return bogie;
        }

        return null;
    }

    static RailAnchor bogieAnchor(Level level, int bogieEntityId) {
        TrainBogieEntity bogie = bogieEntity(level, bogieEntityId);
        return bogie != null ? bogie.getAnchor() : null;
    }

    static Vec3 anchorPosition(RailAnchor anchor) {
        RailTrace railTrace = RailTrace.cached(anchor.railSegment());
        return RailGeometry.sampleAtProgress(anchor.railSegment(), railTrace.progressAtDistance(anchor.distanceAlong()));
    }

    static void applyImmediateNotch(TrainEntity train, int targetNotch) {
        int clampedTarget = Math.max(train.getEmergencyBrakeNotch(), Math.min(train.getMaxNotchForSounds(), targetNotch));
        int delta = clampedTarget - train.control().getThrottleNotch();
        if (delta != 0) {
            train.control().addThrottleNotch(delta);
        }
    }

    static PlatformMarker platformMarkerById(ServerLevel level, int markerId) {
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            if (platformMarker.markerId() == markerId) {
                return platformMarker;
            }
        }

        return null;
    }

    static PlatformMarker currentDwellMarker(ServerLevel level, ActiveRoute activeRoute) {
        if (activeRoute == null || activeRoute.dwellUntilTick <= 0L || activeRoute.nextStopIndex <= 0 || activeRoute.nextStopIndex > activeRoute.stops.size()) {
            return null;
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex - 1);
        if (!stopPlan.isPlatform()) {
            return null;
        }

        return platformMarkerById(level, stopPlan.markerId);
    }

    static long dwellTicks(PlatformMarker platformMarker) {
        return ScenarioTrainScheduling.scheduledDwellTicks(platformMarker);
    }

    static long dwellTicks(ServerLevel level, StopPlan stopPlan) {
        if (level == null || stopPlan == null || !stopPlan.isPlatform()) {
            return 0L;
        }

        return dwellTicks(platformMarkerById(level, stopPlan.markerId));
    }

    static ScenarioTrainAiController.RouteProgressSnapshot routeProgress(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return null;
        }

        ActiveRoute activeRoute = routes(level).get(consistId);
        if (activeRoute == null) {
            return null;
        }

        long gameTime = level.getGameTime();
        if (activeRoute.dwellUntilTick > 0L) {
            PlatformMarker platformMarker = currentDwellMarker(level, activeRoute);
            int platformMarkerId = platformMarker != null ? platformMarker.markerId() : -1;
            return new ScenarioTrainAiController.RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, platformMarkerId, 0.0, true, dwellTicksRemaining(activeRoute, gameTime));
        }

        if (activeRoute.nextStopIndex < 0 || activeRoute.nextStopIndex >= activeRoute.stops.size()) {
            return new ScenarioTrainAiController.RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, -1, Double.POSITIVE_INFINITY, false, 0L);
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex);
        double remainingDistance = stopPlan.progress - activeRoute.lastProgress;
        int platformMarkerId = stopPlan.isPlatform() ? stopPlan.markerId : -1;
        return new ScenarioTrainAiController.RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, platformMarkerId, remainingDistance, false, 0L);
    }

    static void savePendingRuntime(ServerLevel level, UUID consistId, Boolean preferredRearAnchor, Vec3 searchCenter, int globalTargetIndex, UUID leadTrainId, ScenarioTrainScheduling.ScheduleContext scheduleContext, PlannedRoute plannedRoute) {
        if (level == null || consistId == null || searchCenter == null || leadTrainId == null) {
            return;
        }

        Vec3 persistedSearchCenter = resolveSearchCenter(level, consistId, leadTrainId, searchCenter);
        if (persistedSearchCenter == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverRuntime previousRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        boolean sameTarget = previousRuntime != null && previousRuntime.globalTargetIndex() == globalTargetIndex && previousRuntime.cycleAnchorTimeMillis() == scheduleContext.cycleAnchorTimeMillis();
        long plannedElapsedTicks = sameTarget ? previousRuntime.plannedElapsedBeforeTargetTicks() : scheduleContext.plannedElapsedBeforeTargetTicks();
        long scheduledArrival = sameTarget ? previousRuntime.scheduledTargetArrivalTimeMillis() : -1L;
        if (scheduledArrival <= 0L && plannedRoute != null && scheduleContext.scheduledTaskStartTimeMillis() > 0L) {
            long runTicks = ScenarioTrainScheduling.fullLegRunTicks(plannedRoute.stops.getFirst().progress, ScenarioTrainScheduling.scheduledCruiseKmh(plannedRoute.leadTrain));
            List<AssignedTarget> targets = enabledRouteTargets(level, consistId);
            if (!sameTarget && previousRuntime != null && previousRuntime.globalTargetIndex() < globalTargetIndex && globalTargetIndex < targets.size()) {
                AssignedTarget previousTarget = targets.get(previousRuntime.globalTargetIndex());
                AssignedTarget target = targets.get(globalTargetIndex);
                if (previousTarget.isPlatform() && target.isPlatform()) {
                    runTicks = ScenarioPidsArrivalsService.legTicks(level, platformMarkerById(level, previousTarget.markerId()), platformMarkerById(level, target.markerId()), ScenarioTrainScheduling.scheduledCruiseKmh(plannedRoute.leadTrain));
                }
            }

            scheduledArrival = runTicks >= 0L ? scheduleContext.scheduledTaskStartTimeMillis() + (plannedElapsedTicks + runTicks) * 50L : -1L;
        }

        ScenarioTrainDriverRegistry.DriverRuntime nextRuntime = new ScenarioTrainDriverRegistry.DriverRuntime(
                leadTrainId,
                preferredRearAnchor != null && preferredRearAnchor,
                persistedSearchCenter,
                Math.max(0, globalTargetIndex),
                scheduleContext.scheduledTaskEntryIndex(),
                scheduleContext.scheduledTaskStartTimeMillis(),
                plannedElapsedTicks,
                scheduledArrival,
                scheduleContext.cycleAnchorTimeMillis(),
                scheduleContext.cycleAnchorScheduledMinutes(),
                scheduleContext.relativeCycleScheduling(),
                sameTarget ? previousRuntime.dwellTicksRemaining() : 0L,
                sameTarget && previousRuntime.dwelling(),
                sameTarget ? previousRuntime.platformDoorSide() : "none",
                sameTarget ? previousRuntime.remainingDistance() : Double.POSITIVE_INFINITY,
                scheduleContext.scheduledTaskStartTimeMillis() > 0L ? Math.max(0L, (ScenarioWorldState.nowMillis(level) - scheduleContext.scheduledTaskStartTimeMillis()) / 50L - plannedElapsedTicks) : 0L,
                onboardPassengerCount(level, leadTrainId),
                sameTarget && previousRuntime.requiredPlatformDoorsOpened()
        );

        ScenarioTrainDriverRegistry.get(level).setRuntime(consistId, nextRuntime);
        applyScriptState(level, consistId, Double.POSITIVE_INFINITY, 0L);
        if (scriptRuntimeChanged(previousRuntime, nextRuntime)) {
            ScriptSync.broadcastTrain(level);
        }
    }

    static void saveRuntime(ServerLevel level, UUID consistId, ActiveRoute activeRoute, long gameTime) {
        if (level == null || consistId == null || activeRoute == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverRuntime previousRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        long dwellTicksRemaining = dwellTicksRemaining(activeRoute, gameTime);
        ScenarioTrainAiController.RouteProgressSnapshot routeProgress = routeProgress(level, consistId);
        boolean dwelling = routeProgress != null && routeProgress.dwelling();
        String platformDoorSide = "none";
        if (routeProgress != null && routeProgress.platformMarkerId() > 0) {
            PlatformMarker platformMarker = platformMarkerById(level, routeProgress.platformMarkerId());
            Entity leadEntity = level.getEntity(activeRoute.leadTrainId);
            if (leadEntity instanceof TrainEntity leadTrain) {
                platformDoorSide = ScenarioTrainAiDriving.resolvePlatformDoorSide(level, leadTrain, platformMarker).name().toLowerCase(Locale.ROOT);
            }
        }

        double remainingDistance = routeProgress != null ? routeProgress.remainingDistance() : Double.POSITIVE_INFINITY;
        int onboardPassengerCount = onboardPassengerCount(level, activeRoute.leadTrainId);
        long delayTicks = currentDelayTicks(level, activeRoute, gameTime);
        applyScriptState(level, consistId, remainingDistance, dwellTicksRemaining);
        Vec3 persistedSearchCenter = resolveSearchCenter(level, consistId, activeRoute.leadTrainId, activeRoute.searchCenter);
        if (persistedSearchCenter == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverRuntime nextRuntime = new ScenarioTrainDriverRegistry.DriverRuntime(
                activeRoute.leadTrainId,
                activeRoute.useRearAnchor,
                persistedSearchCenter,
                activeRoute.globalTargetIndex,
                activeRoute.scheduledTaskEntryIndex,
                activeRoute.scheduledTaskStartTimeMillis,
                plannedElapsedTicks(level, activeRoute, gameTime),
                activeRoute.scheduledTargetArrivalTimeMillis,
                activeRoute.cycleAnchorTimeMillis,
                activeRoute.cycleAnchorScheduledMinutes,
                activeRoute.relativeCycleScheduling,
                dwellTicksRemaining,
                dwelling,
                platformDoorSide,
                remainingDistance,
                delayTicks,
                onboardPassengerCount,
                activeRoute.requiredPlatformDoorsOpened
        );

        ScenarioTrainDriverRegistry.get(level).setRuntime(consistId, nextRuntime);
        if (scriptRuntimeChanged(previousRuntime, nextRuntime)) {
            ScriptSync.broadcastTrain(level);
        }
    }

    static void clearScriptState(ServerLevel level, UUID consistId) {
        applyScriptState(level, consistId, Double.POSITIVE_INFINITY, 0L);
    }

    static void applyScriptState(ServerLevel level, UUID consistId, double remainingDistance, long dwellTicksRemaining) {
        for (TrainEntity train : trainsInConsist(level, consistId)) {
            train.control().setScenarioRemainingDistance(remainingDistance);
            train.control().setScenarioDwellTicksRemaining((int) Math.max(0L, Math.min(Integer.MAX_VALUE, dwellTicksRemaining)));
        }
    }

    static List<TrainEntity> trainsInConsist(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return List.of();
        }

        TrainEntity leadTrain = TrainConsistManager.getLead(level, consistId);
        if (leadTrain != null) {
            TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
            if (consist != null) {
                List<TrainEntity> trains = new ArrayList<>(consist.cars().size());
                for (TrainConsist.CarState car : consist.cars()) {
                    trains.add(car.train());
                }

                return List.copyOf(trains);
            }

            return List.of(leadTrain);
        }

        List<TrainEntity> trains = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof TrainEntity train && consistId.equals(TrainConsistManager.getConsistId(train))) {
                trains.add(train);
            }
        }

        return List.copyOf(trains);
    }

    static Vec3 resolveSearchCenter(ServerLevel level, UUID consistId, UUID leadTrainId, Vec3 fallback) {
        if (level == null) {
            return fallback;
        }

        if (leadTrainId != null) {
            Entity leadEntity = level.getEntity(leadTrainId);
            if (leadEntity instanceof TrainEntity leadTrain && (consistId == null || consistId.equals(TrainConsistManager.getConsistId(leadTrain)))) {
                return leadTrain.position();
            }
        }

        if (consistId != null) {
            TrainEntity consistLead = TrainConsistManager.getLead(level, consistId);
            if (consistLead != null) {
                return consistLead.position();
            }

            List<TrainEntity> trains = trainsInConsist(level, consistId);
            if (!trains.isEmpty()) {
                return trains.get(0).position();
            }
        }

        return fallback;
    }

    static boolean scriptRuntimeChanged(ScenarioTrainDriverRegistry.DriverRuntime previousRuntime, ScenarioTrainDriverRegistry.DriverRuntime nextRuntime) {
        if (previousRuntime == null || nextRuntime == null) {
            return previousRuntime != nextRuntime;
        }

        return previousRuntime.globalTargetIndex() != nextRuntime.globalTargetIndex()
                || previousRuntime.dwelling() != nextRuntime.dwelling()
                || previousRuntime.onboardPassengerCount() != nextRuntime.onboardPassengerCount()
                || !previousRuntime.platformDoorSide().equals(nextRuntime.platformDoorSide());
    }

    static int onboardPassengerCount(ServerLevel level, UUID leadTrainId) {
        if (level == null || leadTrainId == null) {
            return 0;
        }

        Entity leadEntity = level.getEntity(leadTrainId);
        if (!(leadEntity instanceof TrainEntity leadTrain)) {
            return 0;
        }

        TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
        if (consist == null) {
            return onboardPassengerCount(leadTrain);
        }

        int onboardPassengerCount = 0;
        for (TrainConsist.CarState car : consist.cars()) {
            onboardPassengerCount += onboardPassengerCount(car.train());
        }

        return onboardPassengerCount;
    }

    static int onboardPassengerCount(TrainEntity train) {
        if (train == null || train.level() == null) {
            return 0;
        }

        double searchRange = Math.max(8.0, train.getDefinition().bodyLength() * 0.75);
        AABB aabb = train.getBoundingBox().inflate(searchRange);
        int onboardPassengerCount = train.walking().walkingPassengerCount();
        for (TrainSeatEntity seatEntity : train.level().getEntitiesOfClass(TrainSeatEntity.class, aabb)) {
            TrainEntity owner = seatEntity.getTrain();
            if (owner == null || !owner.getUUID().equals(train.getUUID())) {
                continue;
            }

            if (seatEntity.getSeatType().isDriver()) {
                continue;
            }

            if (seatEntity.getFirstPassenger() instanceof ServerPlayer player && player.isAlive()) {
                onboardPassengerCount++;
            }
        }

        return onboardPassengerCount;
    }

    static long dwellTicksRemaining(ActiveRoute activeRoute, long gameTime) {
        if (activeRoute == null) {
            return 0L;
        }

        if (activeRoute.departAfterCloseTick > gameTime) {
            return activeRoute.departAfterCloseTick - gameTime;
        }

        if (activeRoute.doorsCloseTick > gameTime) {
            return activeRoute.doorsCloseTick - gameTime;
        }

        if (activeRoute.doorsOpenTick > gameTime) {
            return activeRoute.doorsOpenTick - gameTime;
        }

        return 0L;
    }

    static long currentDelayTicks(ServerLevel level, ActiveRoute activeRoute, long gameTime) {
        if (level == null || activeRoute == null || activeRoute.scheduledTaskStartTimeMillis <= 0L) {
            return 0L;
        }

        long actualElapsedTicks = Math.max(0L, (ScenarioWorldState.nowMillis(level) - activeRoute.scheduledTaskStartTimeMillis) / 50L);
        long plannedElapsedTicks = plannedElapsedTicks(level, activeRoute, gameTime);
        return Math.max(0L, actualElapsedTicks - plannedElapsedTicks);
    }

    static ScenarioTrainScheduling.ScheduleContext scheduleContext(ServerLevel level, ActiveRoute activeRoute, long gameTime) {
        if (activeRoute == null) {
            return ScenarioTrainScheduling.unscheduled();
        }

        return new ScenarioTrainScheduling.ScheduleContext(
                activeRoute.scheduledTaskEntryIndex,
                activeRoute.scheduledTaskStartTimeMillis,
                activeRoute.plannedElapsedBeforeTargetTicks,
                currentDelayTicks(level, activeRoute, gameTime),
                activeRoute.cycleAnchorTimeMillis,
                activeRoute.cycleAnchorScheduledMinutes,
                activeRoute.relativeCycleScheduling
        );
    }

    private static long plannedElapsedTicks(ServerLevel level, ActiveRoute activeRoute, long gameTime) {
        if (activeRoute.scheduledTargetArrivalTimeMillis <= 0L) {
            return activeRoute.plannedElapsedBeforeTargetTicks;
        }

        long arrivalTicks = (activeRoute.scheduledTargetArrivalTimeMillis - activeRoute.scheduledTaskStartTimeMillis) / 50L;
        if (activeRoute.nextStopIndex > 0) {
            StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex - 1);
            long scheduledDwellTicks = dwellTicks(level, stopPlan);
            long elapsedTicks = scheduledDwellTicks;
            if (activeRoute.dwellUntilTick > 0L) {
                elapsedTicks = Math.max(0L, activeRoute.plannedElapsedBeforeTargetTicks - arrivalTicks);
                elapsedTicks += Math.max(0L, gameTime - activeRoute.dwellUntilTick);
            }

            return arrivalTicks + Math.min(scheduledDwellTicks, elapsedTicks);
        }

        double stopProgress = activeRoute.stops.getFirst().progress;
        double progressFraction = stopProgress > 1.0e-6 ? Math.clamp(activeRoute.lastProgress / stopProgress, 0.0, 1.0) : 1.0;
        long runTicks = Math.max(0L, arrivalTicks - activeRoute.plannedElapsedBeforeTargetTicks);
        return activeRoute.plannedElapsedBeforeTargetTicks + Math.round(runTicks * progressFraction);
    }

    static double consistLength(TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist != null) {
            return Math.max(train.getDefinition().bodyLength(), consist.totalLengthMeters());
        }

        return train.getDefinition().bodyLength();
    }

    static double leadEndOffset(TrainEntity leadTrain, boolean useRearAnchor) {
        double halfBodyLength = leadTrain.getDefinition().bodyLength() * 0.5;
        double bogieOffsetFromCenter = useRearAnchor ? Math.abs(leadTrain.getDefinition().resolvedRearOffset()) : Math.abs(leadTrain.getDefinition().resolvedFrontOffset());
        return Math.max(0.0, halfBodyLength - bogieOffsetFromCenter);
    }

    static TrainEntity resolvePantographTrain(TrainEntity train) {
        if (train == null) {
            return null;
        }

        if (train.getDefinition().hasPantograph()) {
            return train;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist == null) {
            return null;
        }

        for (TrainConsist.CarState car : consist.cars()) {
            if (car.definition().hasPantograph()) {
                return car.train();
            }
        }

        return null;
    }
}
