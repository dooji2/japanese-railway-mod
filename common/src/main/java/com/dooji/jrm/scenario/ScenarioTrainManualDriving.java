package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

final class ScenarioTrainManualDriving {
    private ScenarioTrainManualDriving() {
    }

    static void tick(TrainEntity train) {
        if (train == null || !(train.level() instanceof ServerLevel level)) {
            return;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (consistId == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        if (!driverState.manualScheduleActive()) {
            return;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).get(consistId);
        if (activeRoute == null || !train.getUUID().equals(activeRoute.leadTrainId)) {
            return;
        }

        long gameTime = level.getGameTime();
        if (!ScenarioTrainInterlocking.hasAuthority(level, consistId)) {
            releaseToPending(level, consistId, activeRoute, activeRoute.globalTargetIndex, gameTime);
            return;
        }

        RailAnchor anchor = activeRoute.currentAnchor(train);
        if (anchor == null) {
            return;
        }

        activeRoute.searchCenter = ScenarioTrainAiRuntime.anchorPosition(anchor);
        double speedMs = Math.abs(train.getSpeed() * 20.0);
        activeRoute.lastProgress = ScenarioTrainAiDriving.resolveProgress(activeRoute, anchor, speedMs);
        activeRoute.commitProgress = Math.min(activeRoute.totalLength, Math.max(ScenarioTrainAiRuntime.routeCommitProgressM, ScenarioTrainAiRuntime.leadEndOffset(train, activeRoute.useRearAnchor)));
        double releaseProgress = Math.max(0.0, activeRoute.lastProgress - ScenarioTrainAiRuntime.consistLength(train));
        ScenarioTrainInterlocking.updateAuthorityProgress(level, consistId, activeRoute.leadTrainId, activeRoute.lastProgress, activeRoute.commitProgress, releaseProgress);

        if (activeRoute.dwellUntilTick > 0L) {
            if (tickDwell(level, consistId, train, activeRoute, gameTime)) {
                ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
                return;
            }
        }

        if (activeRoute.nextStopIndex >= activeRoute.stops.size()) {
            int nextGlobalIndex = activeRoute.globalTargetIndex + 1;
            if (ScenarioTrainAiController.start(level, activeRoute.searchCenter, consistId, null, nextGlobalIndex, activeRoute)) {
                return;
            }

            if (!driverState.running() && !ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }

            releaseToPending(level, consistId, activeRoute, nextGlobalIndex, gameTime);
            return;
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex);
        double authorityRemainingDistance = activeRoute.authorityLimitProgress - activeRoute.lastProgress;
        speedMs = Math.abs(train.getSpeed() * 20.0);
        if (activeRoute.authorityLimitProgress + 1.0e-6 < stopPlan.progress && ScenarioTrainAiDriving.hasReachedStop(authorityRemainingDistance, speedMs)) {
            releaseToPending(level, consistId, activeRoute, activeRoute.globalTargetIndex, gameTime);
            return;
        }

        if (hasReachedStop(level, consistId, activeRoute, stopPlan, speedMs)) {
            activeRoute.finalStopRecoveryActive = false;
            activeRoute.nextStopIndex++;
            if (stopPlan.isPlatform()) {
                beginPlatformDwell(level, consistId, train, activeRoute, stopPlan, gameTime);
            }

            ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
            return;
        }

        ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
    }

    private static boolean hasReachedStop(ServerLevel level, UUID consistId, ActiveRoute activeRoute, StopPlan stopPlan, double speedMs) {
        if (speedMs > ScenarioTrainAiRuntime.stationArrivalSpeedMs) {
            return false;
        }

        for (TrainEntity consistTrain : ScenarioTrainAiRuntime.trainsInConsist(level, consistId)) {
            double length = consistTrain.getDefinition().bodyLength();
            double frontProgress = progressNearStop(activeRoute, ScenarioTrainAiRuntime.bogieAnchor(level, consistTrain.getFrontBogieEntityId()), stopPlan, length);
            double rearProgress = progressNearStop(activeRoute, ScenarioTrainAiRuntime.bogieAnchor(level, consistTrain.getRearBogieEntityId()), stopPlan, length);
            if (Double.isNaN(frontProgress) || Double.isNaN(rearProgress)) {
                continue;
            }

            double minProgress = Math.min(frontProgress, rearProgress);
            double maxProgress = Math.max(frontProgress, rearProgress);
            double halfLength = length * 0.5;
            double overhang = Math.max(halfLength - Math.abs(consistTrain.getDefinition().resolvedFrontOffset()), halfLength - Math.abs(consistTrain.getDefinition().resolvedRearOffset()));
            if (maxProgress + overhang + 1.0e-6 >= stopPlan.markerStartProgress && minProgress - overhang <= stopPlan.markerEndProgress + 1.0e-6) {
                return true;
            }
        }

        return false;
    }

    private static double progressNearStop(ActiveRoute activeRoute, RailAnchor anchor, StopPlan stopPlan, double length) {
        if (anchor == null) { // seems to cause crash sometimes if not guarded?
            return Double.NaN;
        }

        ProgressResolution progress = ScenarioTrainAiDriving.resolveProgressInRange(activeRoute, anchor, stopPlan.markerStartProgress - length, stopPlan.markerEndProgress + length, 0, activeRoute.sections.size() - 1);
        return progress == null ? Double.NaN : progress.progress;
    }

    private static void beginPlatformDwell(ServerLevel level, UUID consistId, TrainEntity train, ActiveRoute activeRoute, StopPlan stopPlan, long gameTime) {
        ScenarioWorldController.arrive(level, consistId, train, activeRoute, stopPlan);
        activeRoute.dwellUntilTick = gameTime;
        PlatformMarker platformMarker = stopPlan.isPlatform() ? ScenarioTrainAiRuntime.platformMarkerById(level, stopPlan.markerId) : null;
        long delayTicks = ScenarioTrainAiRuntime.currentDelayTicks(level, activeRoute, gameTime);
        long dwellTicks = platformMarker != null
                ? ScenarioTrainScheduling.trimmedDwellTicks(platformMarker, delayTicks)
                : ScenarioTrainAiRuntime.dwellTicks(level, stopPlan);
        activeRoute.departAfterCloseTick = 0L;
        TrainDoorSide requiredDoorSide = platformMarker != null ? ScenarioTrainAiDriving.resolvePlatformDoorSide(level, train, platformMarker) : TrainDoorSide.NONE;
        activeRoute.requiredPlatformDoorsOpened = requiredDoorSide == TrainDoorSide.NONE || requiredDoorsOpen(train, requiredDoorSide);
        if (activeRoute.requiredPlatformDoorsOpened) {
            activeRoute.doorsOpenTick = gameTime;
            activeRoute.doorsCloseTick = gameTime + dwellTicks;
        } else {
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
        }
    }

    private static boolean tickDwell(ServerLevel level, UUID consistId, TrainEntity train, ActiveRoute activeRoute, long gameTime) {
        PlatformMarker platformMarker = ScenarioTrainAiRuntime.currentDwellMarker(level, activeRoute);
        if (platformMarker == null) {
            clearDwell(activeRoute);
            return false;
        }

        double speedMs = Math.abs(train.getSpeed() * 20.0);
        if (speedMs > 0.25) {
            StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex - 1);
            long plannedDepartureTick = activeRoute.doorsCloseTick > 0L
                    ? activeRoute.doorsCloseTick
                    : activeRoute.dwellUntilTick + ScenarioTrainScheduling.scheduledDwellTicks(platformMarker);
            ScenarioWorldController.leaveEarly(level, consistId, activeRoute, stopPlan, plannedDepartureTick - gameTime);
            clearDwell(activeRoute);
            return false;
        }

        TrainDoorSide requiredDoorSide = ScenarioTrainAiDriving.resolvePlatformDoorSide(level, train, platformMarker);
        if (requiredDoorSide == TrainDoorSide.NONE) {
            activeRoute.requiredPlatformDoorsOpened = true;
        } else if (requiredDoorsOpen(train, requiredDoorSide)) {
            activeRoute.requiredPlatformDoorsOpened = true;
        }

        if (!activeRoute.requiredPlatformDoorsOpened) {
            return true;
        }

        if (activeRoute.doorsCloseTick <= 0L) {
            long delayTicks = ScenarioTrainAiRuntime.currentDelayTicks(level, activeRoute, gameTime);
            long dwellTicks = ScenarioTrainScheduling.trimmedDwellTicks(platformMarker, delayTicks);
            activeRoute.doorsOpenTick = gameTime;
            activeRoute.doorsCloseTick = gameTime + dwellTicks;
        }

        if (gameTime < activeRoute.doorsCloseTick) {
            return true;
        }

        if (requiredDoorSide != TrainDoorSide.NONE && requiredDoorsAnyOpen(train, requiredDoorSide)) {
            return true;
        }

        clearDwell(activeRoute);
        return false;
    }

    private static void clearDwell(ActiveRoute activeRoute) {
        activeRoute.dwellUntilTick = 0L;
        activeRoute.doorsOpenTick = 0L;
        activeRoute.doorsCloseTick = 0L;
        activeRoute.departAfterCloseTick = 0L;
        activeRoute.requiredPlatformDoorsOpened = false;
    }

    private static boolean requiredDoorsOpen(TrainEntity train, TrainDoorSide requiredDoorSide) {
        return switch (requiredDoorSide) {
            case LEFT -> doorOpen(train, TrainDoorSide.LEFT);
            case RIGHT -> doorOpen(train, TrainDoorSide.RIGHT);
            case BOTH -> doorOpen(train, TrainDoorSide.LEFT) && doorOpen(train, TrainDoorSide.RIGHT);
            case NONE -> false;
        };
    }

    private static boolean requiredDoorsAnyOpen(TrainEntity train, TrainDoorSide requiredDoorSide) {
        return switch (requiredDoorSide) {
            case LEFT -> doorOpen(train, TrainDoorSide.LEFT);
            case RIGHT -> doorOpen(train, TrainDoorSide.RIGHT);
            case BOTH -> doorOpen(train, TrainDoorSide.LEFT) || doorOpen(train, TrainDoorSide.RIGHT);
            case NONE -> false;
        };
    }

    private static boolean doorOpen(TrainEntity train, TrainDoorSide doorSide) {
        return switch (doorSide) {
            case LEFT -> train.control().isDoorLeftTargetOpen() || train.control().getDoorLeftProgress() > 1.0e-3f;
            case RIGHT -> train.control().isDoorRightTargetOpen() || train.control().getDoorRightProgress() > 1.0e-3f;
            case BOTH -> doorOpen(train, TrainDoorSide.LEFT) || doorOpen(train, TrainDoorSide.RIGHT);
            case NONE -> false;
        };
    }

    private static void releaseToPending(ServerLevel level, UUID consistId, ActiveRoute activeRoute, int globalTargetIndex, long gameTime) {
        ScenarioTrainAiRuntime.routes(level).remove(consistId);
        ScenarioTrainInterlocking.releaseAuthority(level, consistId);
        ScenarioTrainDriverRegistry.DriverRuntime pendingRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        if (pendingRuntime == null || pendingRuntime.globalTargetIndex() != globalTargetIndex) {
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, globalTargetIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, gameTime), null);
        }
        ScenarioTrainAiController.dispatchWaiting(level);
    }
}
