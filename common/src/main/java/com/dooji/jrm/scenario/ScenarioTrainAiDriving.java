package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

final class ScenarioTrainAiDriving {
    private ScenarioTrainAiDriving() {
    }

    static void tick(TrainEntity train) {
        if (train == null || !(train.level() instanceof ServerLevel level)) {
            return;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (!ScenarioTrainDriverRegistry.get(level).state(consistId).enabled()) {
            ScenarioTrainAiController.stop(level, consistId, true);
            return;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).get(consistId);
        if (activeRoute == null || !train.getUUID().equals(activeRoute.leadTrainId)) {
            return;
        }

        long gameTime = level.getGameTime();
        if (!ScenarioTrainInterlocking.hasAuthority(level, consistId)) {
            train.setSpeed(0.0);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, dwellHoldNotch(train));
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            ScenarioTrainAiRuntime.routes(level).remove(consistId);
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, activeRoute.globalTargetIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, gameTime), null);
            ScenarioTrainAiController.dispatchWaiting(level);
            return;
        }
        RailAnchor anchor = activeRoute.currentAnchor(train);
        if (anchor == null) {
            return;
        }

        ScenarioTrainAiRouting.updatePowerAndLights(train, level, activeRoute);
        ScenarioTrainAiRouting.handleSafetySystems(train);

        activeRoute.searchCenter = ScenarioTrainAiRuntime.anchorPosition(anchor);
        double speedMs = Math.abs(train.getSpeed() * 20.0);
        activeRoute.lastProgress = resolveProgress(activeRoute, anchor, speedMs);
        activeRoute.commitProgress = Math.min(activeRoute.totalLength, Math.max(ScenarioTrainAiRuntime.routeCommitProgressM, ScenarioTrainAiRuntime.leadEndOffset(train, activeRoute.useRearAnchor)));
        double releaseProgress = Math.max(0.0, activeRoute.lastProgress - ScenarioTrainAiRuntime.consistLength(train));
        ScenarioTrainInterlocking.updateAuthorityProgress(level, consistId, activeRoute.leadTrainId, activeRoute.lastProgress, activeRoute.commitProgress, releaseProgress);

        if (activeRoute.dwellUntilTick > 0L) {
            if (tickDwell(level, train, activeRoute, gameTime)) {
                ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
                return;
            }
        }

        if (activeRoute.nextStopIndex >= activeRoute.stops.size()) {
            int nextGlobalIndex = activeRoute.globalTargetIndex + 1;
            if (ScenarioTrainAiController.start(level, activeRoute.searchCenter, consistId, null, nextGlobalIndex, activeRoute)) {
                return;
            }

            ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
            if (!driverState.running() && !ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }

            train.setSpeed(0.0);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, dwellHoldNotch(train));
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            ScenarioTrainAiRuntime.routes(level).remove(consistId);
            ScenarioTrainInterlocking.releaseAuthority(level, consistId);
            ScenarioTrainDriverRegistry.DriverRuntime pendingRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
            if (pendingRuntime == null || pendingRuntime.globalTargetIndex() != nextGlobalIndex) {
                ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, null, activeRoute.searchCenter, nextGlobalIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, gameTime), null);
            }
            ScenarioTrainAiController.dispatchWaiting(level);
            return;
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex);
        double authorityRemainingDistance = activeRoute.authorityLimitProgress - activeRoute.lastProgress;
        speedMs = Math.abs(train.getSpeed() * 20.0);

        if (activeRoute.authorityLimitProgress + 1.0e-6 < stopPlan.progress && hasReachedStop(authorityRemainingDistance, speedMs)) {
            train.setSpeed(0.0);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, dwellHoldNotch(train));
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            ScenarioTrainAiRuntime.routes(level).remove(consistId);
            ScenarioTrainInterlocking.releaseAuthority(level, consistId);
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, activeRoute.globalTargetIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, gameTime), null);
            ScenarioTrainAiController.dispatchWaiting(level);
            return;
        }

        double remainingDistance = Math.min(stopPlan.progress, activeRoute.authorityLimitProgress) - activeRoute.lastProgress;
        if (hasReachedStop(remainingDistance, speedMs)) {
            train.setSpeed(0.0);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, dwellHoldNotch(train));
            activeRoute.finalStopRecoveryActive = false;
            activeRoute.nextStopIndex++;
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            activeRoute.dwellUntilTick = gameTime;
            activeRoute.doorsOpenTick = gameTime + ScenarioTrainAiRuntime.platformDoorDelayTicks;
            long delayTicks = ScenarioTrainAiRuntime.currentDelayTicks(level, activeRoute, gameTime);
            PlatformMarker platformMarker = stopPlan.isPlatform() ? ScenarioTrainAiRuntime.platformMarkerById(level, stopPlan.markerId) : null;
            long dwellTicks = platformMarker != null
                    ? ScenarioTrainScheduling.trimmedDwellTicks(platformMarker, delayTicks)
                    : ScenarioTrainAiRuntime.dwellTicks(level, stopPlan);
            activeRoute.doorsCloseTick = activeRoute.doorsOpenTick + dwellTicks;
            activeRoute.departAfterCloseTick = 0L;
            ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
            return;
        }

        train.control().setDoorLeftTarget(false);
        train.control().setDoorRightTarget(false);
        applyDrivingCommand(train, remainingDistance, activeRoute, gameTime);
        ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, gameTime);
    }

    static TrainDoorSide resolvePlatformDoorSide(ServerLevel level, TrainEntity train, PlatformMarker platformMarker) {
        if (level == null || train == null || platformMarker == null) {
            return TrainDoorSide.NONE;
        }

        ScenarioPlatformDoorMarkerRegistry doorMarkerRegistry = ScenarioPlatformDoorMarkerRegistry.get(level);
        PlatformDoorMarker leftDoorMarker = doorMarkerRegistry.marker(platformMarker.markerId(), StopAreaSide.LEFT);
        PlatformDoorMarker rightDoorMarker = doorMarkerRegistry.marker(platformMarker.markerId(), StopAreaSide.RIGHT);
        if (leftDoorMarker != null && rightDoorMarker != null) {
            return TrainDoorSide.BOTH;
        }

        if (leftDoorMarker != null || rightDoorMarker != null) {
            PlatformDoorMarker doorMarker = leftDoorMarker != null ? leftDoorMarker : rightDoorMarker;
            return resolveDoorSideFromRailSide(train, doorMarker.point(), doorMarker.side());
        }

        boolean hasLeftStopArea = !platformMarker.leftStopAreaSections().isEmpty();
        boolean hasRightStopArea = !platformMarker.rightStopAreaSections().isEmpty();
        if (hasLeftStopArea && hasRightStopArea) {
            return TrainDoorSide.BOTH;
        }

        if (!hasLeftStopArea && !hasRightStopArea) {
            return TrainDoorSide.NONE;
        }

        StopAreaSide stopAreaSide = hasLeftStopArea ? StopAreaSide.LEFT : StopAreaSide.RIGHT;
        SegmentPoint stopAreaMidpoint = ScenarioRailPathing.midpoint(hasLeftStopArea ? platformMarker.leftStopAreaSections() : platformMarker.rightStopAreaSections());
        return resolveDoorSideFromRailSide(train, stopAreaMidpoint, stopAreaSide);
    }

    static double resolveProgress(ActiveRoute activeRoute, RailAnchor anchor, double speedMs) {
        double maxAdvance = Math.max(2.0, speedMs * 0.75 + 1.5);
        double minAllowedProgress = Math.max(0.0, activeRoute.lastProgress - 1.0);
        double maxAllowedProgress = activeRoute.lastProgress + maxAdvance;

        ProgressResolution localResolution = resolveProgressInRange(activeRoute, anchor, minAllowedProgress, maxAllowedProgress, Math.max(0, activeRoute.currentSectionIndex - 1), Math.min(activeRoute.sections.size() - 1, activeRoute.currentSectionIndex + 2));
        if (localResolution != null) {
            activeRoute.currentSectionIndex = localResolution.sectionIndex;
            return localResolution.progress;
        }

        double maxTargetProgress = activeRoute.nextStopIndex >= 0 && activeRoute.nextStopIndex < activeRoute.stops.size() ? activeRoute.stops.get(activeRoute.nextStopIndex).progress : activeRoute.totalLength;
        ProgressResolution globalResolution = resolveProgressInRange(activeRoute, anchor, minAllowedProgress, maxTargetProgress + 2.0, 0, activeRoute.sections.size() - 1);
        if (globalResolution != null) {
            activeRoute.currentSectionIndex = globalResolution.sectionIndex;
            return globalResolution.progress;
        }

        return activeRoute.lastProgress;
    }

    static ProgressResolution resolveProgressInRange(ActiveRoute activeRoute, RailAnchor anchor, double minAllowedProgress, double maxAllowedProgress, int minSectionIndex, int maxSectionIndex) {
        double bestProgress = activeRoute.lastProgress;
        int bestSectionIndex = activeRoute.currentSectionIndex;
        double bestScore = Double.MAX_VALUE;
        for (int sectionIndex = minSectionIndex; sectionIndex <= maxSectionIndex; sectionIndex++) {
            RouteSection section = activeRoute.sections.get(sectionIndex);
            if (!RailGraph.sameSegment(section.railSegment, anchor.railSegment())) {
                continue;
            }

            double anchorDistanceAlong = anchorDistanceAlong(section.railSegment, anchor);
            double minDistance = Math.min(section.startDistanceAlong, section.endDistanceAlong) - 0.6;
            double maxDistance = Math.max(section.startDistanceAlong, section.endDistanceAlong) + 0.6;
            if (anchorDistanceAlong < minDistance || anchorDistanceAlong > maxDistance) {
                continue;
            }

            double progress = section.routeStart + Math.abs(anchorDistanceAlong - section.startDistanceAlong);
            if (progress < minAllowedProgress || progress > maxAllowedProgress) {
                continue;
            }

            double score = Math.abs(progress - activeRoute.lastProgress) + Math.abs(sectionIndex - activeRoute.currentSectionIndex) * 0.2;
            if (score < bestScore) {
                bestScore = score;
                bestProgress = progress;
                bestSectionIndex = sectionIndex;
            }
        }

        if (bestScore == Double.MAX_VALUE) {
            return null;
        }

        return new ProgressResolution(bestProgress, bestSectionIndex);
    }

    private static double anchorDistanceAlong(RailSegment routeSegment, RailAnchor anchor) {
        if (routeSegment.startPos().equals(anchor.startPos()) && routeSegment.endPos().equals(anchor.endPos())) {
            return anchor.distanceAlong();
        }

        RailTrace railTrace = RailTrace.build(routeSegment, RailTrace.sampleCount(routeSegment));
        return railTrace.length() - anchor.distanceAlong();
    }

    private static void applyDrivingCommand(TrainEntity train, double remainingDistance, ActiveRoute activeRoute, long gameTime) {
        double speedMs = Math.abs(train.getSpeed() * 20.0);
        long delayTicks = (train.level() instanceof ServerLevel level) ? ScenarioTrainAiRuntime.currentDelayTicks(level, activeRoute, gameTime) : 0L;
        StopApproachPlan stopApproachPlan = buildStopApproachPlan(train, remainingDistance, activeRoute, speedMs, delayTicks);
        double targetSpeedMs = stopApproachPlan.targetSpeedMs();
        double speedError = targetSpeedMs - speedMs;
        int currentNotch = train.control().getThrottleNotch();
        int targetNotch;
        boolean approachPhase = remainingDistance <= Math.max(12.0, stopApproachPlan.serviceBrakeDistanceM() + 4.0);
        boolean lostCause = remainingDistance < -1.5 || (remainingDistance < 8.0 && speedMs > 3.0) || (speedMs > 8.0 && stopApproachPlan.requiredDecelMs2() > stopApproachPlan.emergencyDecelMs2() * 1.35);
        boolean shouldStartFinalStopRecovery = remainingDistance > ScenarioTrainAiRuntime.stopSnapDistance && remainingDistance <= 1.6 && speedMs <= 0.35;

        if (!approachPhase || remainingDistance <= ScenarioTrainAiRuntime.stopSnapDistance || remainingDistance > 2.0 || remainingDistance <= 0.0) {
            activeRoute.finalStopRecoveryActive = false;
        } else if (shouldStartFinalStopRecovery) {
            activeRoute.finalStopRecoveryActive = true;
        }

        if (lostCause) {
            activeRoute.finalStopRecoveryActive = false;
            targetNotch = train.getEmergencyBrakeNotch();
        } else if (speedMs > targetSpeedMs + 0.2 || stopApproachPlan.requiredDecelMs2() > stopApproachPlan.serviceDecelMs2() * 0.60 || (currentNotch < 0 && speedMs > targetSpeedMs - 0.15)) {
            activeRoute.finalStopRecoveryActive = false;
            targetNotch = -serviceBrakeTargetNotch(train, currentNotch, stopApproachPlan.requiredDecelMs2(), stopApproachPlan.serviceDecelMs2(), speedMs, targetSpeedMs);
        } else if (approachPhase) {
            if (activeRoute.finalStopRecoveryActive) {
                targetNotch = 1;
            } else if (remainingDistance > 2.0 && speedError > 0.35) {
                targetNotch = 1;
            } else {
                targetNotch = 0;
            }
        } else if (speedError > 1.0 || (currentNotch > 0 && speedError > 0.1)) {
            targetNotch = Math.min(2, train.getMaxNotchForSounds());
        } else if (speedError > 0.35) {
            targetNotch = 1;
        } else {
            targetNotch = 0;
        }

        applyTargetNotch(train, targetNotch, activeRoute, gameTime);
    }

    private static StopApproachPlan buildStopApproachPlan(TrainEntity train, double remainingDistance, ActiveRoute activeRoute, double speedMs, long delayTicks) {
        double serviceDecelMs2 = Math.max(0.0, train.getDefinition().serviceBrakeDecelKmhPerSec() / 3.6);
        double emergencyDecelMs2 = Math.max(serviceDecelMs2, Math.max(0.0, train.getDefinition().emergencyBrakeDecelKmhPerSec() / 3.6));
        double planningServiceDecelMs2 = Math.max(0.25, serviceDecelMs2 * 0.75);
        double stationServiceTargetMs = stationTargetSpeedMs(remainingDistance, planningServiceDecelMs2);
        double safetyTargetMs = safetyTargetSpeedMs(train, delayTicks);
        double signalServiceTargetMs = signalTargetSpeedMs(train, activeRoute, serviceDecelMs2);
        double targetSpeedMs = Math.min(stationServiceTargetMs, Math.min(safetyTargetMs, signalServiceTargetMs));
        double requiredDistance = Math.max(0.05, remainingDistance - ScenarioTrainAiRuntime.stopSnapDistance);
        double requiredDecelMs2 = speedMs <= 1.0e-4 ? 0.0 : (speedMs * speedMs) / (2.0 * requiredDistance);
        return new StopApproachPlan(Math.max(0.0, targetSpeedMs), serviceDecelMs2, emergencyDecelMs2, requiredDecelMs2, brakingDistance(speedMs, serviceDecelMs2));
    }

    private static double signalTargetSpeedMs(TrainEntity train, ActiveRoute activeRoute, double serviceDecelMs2) {
        if (train == null || activeRoute == null || train.level() == null) {
            return Double.POSITIVE_INFINITY;
        }

        RailAnchor signalAnchor = activeRoute.currentAnchor(train);
        if (signalAnchor == null) {
            return Double.POSITIVE_INFINITY;
        }

        boolean increasingRawDistance = signalDirectionForActiveRoute(activeRoute, signalAnchor, train);
        RailSignalRegistry.SignalPathDistance nextSignal = RailSignalRegistry.get(train.level()).findNextSignalPathDistance(train.level(), signalAnchor, increasingRawDistance);
        if (nextSignal == null) {
            return Double.POSITIVE_INFINITY;
        }

        double authorityRemainingDistance = activeRoute.authorityLimitProgress - activeRoute.lastProgress;
        if (nextSignal.distanceMeters() > authorityRemainingDistance + ScenarioTrainAiRuntime.signalControlMarginM) {
            return Double.POSITIVE_INFINITY;
        }

        SignalAspect signalAspect = RailSignalRegistry.get(train.level()).getAspect(train.level(), nextSignal.signPos());
        if (signalAspect == SignalAspect.GREEN) {
            return Double.POSITIVE_INFINITY;
        }

        double targetAtSignalMs = signalAspect == SignalAspect.RED ? 0.0 : ScenarioTrainAiRuntime.cautionSignalSpeedKmh / 3.6;
        double bufferedDistance = Math.max(0.0, nextSignal.distanceMeters() - ScenarioTrainAiRuntime.signalControlMarginM);
        return Math.sqrt(targetAtSignalMs * targetAtSignalMs + 2.0 * serviceDecelMs2 * bufferedDistance);
    }

    private static boolean signalDirectionForActiveRoute(ActiveRoute activeRoute, RailAnchor anchor, TrainEntity train) {
        if (activeRoute != null && anchor != null) {
            int minSectionIndex = Math.max(0, activeRoute.currentSectionIndex - 1);
            int maxSectionIndex = Math.min(activeRoute.sections.size() - 1, activeRoute.currentSectionIndex + 2);
            for (int sectionIndex = minSectionIndex; sectionIndex <= maxSectionIndex; sectionIndex++) {
                Boolean sectionDirection = signalDirectionForSection(activeRoute.sections.get(sectionIndex), anchor);
                if (sectionDirection != null) {
                    return sectionDirection;
                }
            }

            for (RouteSection section : activeRoute.sections) {
                Boolean sectionDirection = signalDirectionForSection(section, anchor);
                if (sectionDirection != null) {
                    return sectionDirection;
                }
            }
        }

        return train != null && train.control().getDriveSign() >= 0;
    }

    private static Boolean signalDirectionForSection(RouteSection section, RailAnchor anchor) {
        if (section == null || anchor == null || !RailGraph.sameSegment(section.railSegment, anchor.railSegment())) {
            return null;
        }

        boolean increasingRouteDistance = section.endDistanceAlong >= section.startDistanceAlong;
        if (section.railSegment.startPos().equals(anchor.startPos()) && section.railSegment.endPos().equals(anchor.endPos())) {
            return increasingRouteDistance;
        }

        if (section.railSegment.startPos().equals(anchor.endPos()) && section.railSegment.endPos().equals(anchor.startPos())) {
            return !increasingRouteDistance;
        }

        return increasingRouteDistance;
    }

    private static double stationTargetSpeedMs(double remainingDistance, double decelMs2) {
        double targetSpeedMs = brakingCurveSpeedMs(remainingDistance, 0.0, 0.0, decelMs2);
        targetSpeedMs = Math.min(targetSpeedMs, finalApproachTargetSpeedMs(remainingDistance));
        return targetSpeedMs;
    }

    private static double brakingCurveSpeedMs(double remainingDistance, double checkpointDistance, double checkpointSpeedMs, double decelMs2) {
        if (remainingDistance <= checkpointDistance) {
            return checkpointSpeedMs;
        }

        double distanceToCheckpoint = Math.max(0.0, remainingDistance - checkpointDistance);
        return Math.sqrt(Math.max(0.0, checkpointSpeedMs * checkpointSpeedMs + 2.0 * decelMs2 * distanceToCheckpoint));
    }

    private static int serviceBrakeTargetNotch(TrainEntity train, int currentNotch, double requiredDecelMs2, double serviceDecelMs2, double speedMs, double targetSpeedMs) {
        int maxBrakeNotch = Math.max(1, train.getMaxBrakeNotch());
        if (serviceDecelMs2 <= 1.0e-6) {
            return maxBrakeNotch;
        }

        double demandRatio = requiredDecelMs2 / serviceDecelMs2;
        if (speedMs > targetSpeedMs + 3.0) {
            demandRatio = Math.max(demandRatio, 0.7);
        } else if (speedMs > targetSpeedMs + 1.5) {
            demandRatio = Math.max(demandRatio, 0.45);
        } else if (speedMs > targetSpeedMs + 0.5) {
            demandRatio = Math.max(demandRatio, 0.2);
        }

        demandRatio = Math.max(0.15, Math.min(1.0, demandRatio));
        int desiredNotch = Math.max(1, (int) Math.ceil(demandRatio * maxBrakeNotch));
        if (requiredDecelMs2 < serviceDecelMs2 * 0.90 && speedMs <= targetSpeedMs + 2.5) {
            int comfortBrakeNotch = Math.max(1, (int) Math.ceil(maxBrakeNotch * 0.6));
            desiredNotch = Math.min(desiredNotch, comfortBrakeNotch);
        }

        int currentServiceNotch = currentNotch < 0 ? Math.min(maxBrakeNotch, Math.abs(currentNotch)) : 0;
        if (currentServiceNotch > 0 && Math.abs(desiredNotch - currentServiceNotch) <= 1 && speedMs <= targetSpeedMs + 1.5) {
            desiredNotch = currentServiceNotch;
        }

        return desiredNotch;
    }

    private static double finalApproachTargetSpeedMs(double remainingDistance) {
        if (remainingDistance <= 0.0) {
            return 0.0;
        }

        if (remainingDistance <= 1.0) {
            return 0.45;
        }

        if (remainingDistance <= 2.5) {
            return 0.9;
        }

        if (remainingDistance <= 5.0) {
            return 1.5;
        }

        if (remainingDistance <= 10.0) {
            return 2.6;
        }

        if (remainingDistance <= 18.0) {
            return 4.0;
        }

        if (remainingDistance <= 35.0) {
            return 8.33;
        }

        return Double.POSITIVE_INFINITY;
    }

    private static double safetyTargetSpeedMs(TrainEntity train, long delayTicks) {
        if (train == null) {
            return 0.0;
        }

        TrainAtsState ats = train.ats();
        if (train.safety().isEmergencyBrakeActive() || ats.getAtsStateValue() == TrainEntity.atsStateEmergency || ats.getAtsStateValue() == TrainEntity.atsStatePEmergency) {
            return 0.0;
        }

        boolean recovering = delayTicks > 0L;
        double targetKmh = ScenarioTrainScheduling.cruiseKmh(train, recovering);

        double servicePatternKmh = ats.getAtsPServicePatternSpeedKmh();
        if (ats.isAtsPPatternActiveFlag() && Double.isFinite(servicePatternKmh) && servicePatternKmh > 0.0) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, servicePatternKmh - 1.0));
        }

        double emergencyPatternKmh = ats.getAtsPEmergencyPatternSpeedKmh();
        if (ats.isAtsPPatternActiveFlag() && Double.isFinite(emergencyPatternKmh) && emergencyPatternKmh > 0.0) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, emergencyPatternKmh - 3.0));
        }

        if (ats.isAtsServiceBrakeActiveFlag() || ats.getAtsStateValue() == TrainEntity.atsStateWarning || ats.getAtsStateValue() == TrainEntity.atsStatePWarning || ats.getAtsStateValue() == TrainEntity.atsStatePService) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, Math.abs(train.getSpeed() * 72.0) - 2.0));
        }

        return Math.max(0.0, targetKmh) / 3.6;
    }

    private static double brakingDistance(double speedMs, double decelMs2) {
        if (decelMs2 <= 1.0e-6) {
            return Double.POSITIVE_INFINITY;
        }

        return (speedMs * speedMs) / (2.0 * decelMs2);
    }

    static boolean hasReachedStop(double remainingDistance, double speedMs) {
        return remainingDistance <= ScenarioTrainAiRuntime.stopSnapDistance && speedMs <= ScenarioTrainAiRuntime.stationArrivalSpeedMs;
    }

    private static int dwellHoldNotch(TrainEntity train) {
        return -Math.min(2, train.getMaxBrakeNotch());
    }

    private static boolean tickDwell(ServerLevel level, TrainEntity train, ActiveRoute activeRoute, long gameTime) {
        applyTargetNotch(train, dwellHoldNotch(train), activeRoute, gameTime);
        train.setSpeed(0.0);

        PlatformMarker platformMarker = ScenarioTrainAiRuntime.currentDwellMarker(level, activeRoute);
        if (platformMarker == null) {
            activeRoute.dwellUntilTick = 0L;
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
            activeRoute.departAfterCloseTick = 0L;
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            return false;
        }

        if (activeRoute.departAfterCloseTick > 0L) {
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            if (!doorsFullyClosed(train)) {
                return true;
            }

            if (gameTime < activeRoute.departAfterCloseTick) {
                return true;
            }

            activeRoute.dwellUntilTick = 0L;
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
            activeRoute.departAfterCloseTick = 0L;
            return false;
        }

        if (gameTime >= activeRoute.doorsCloseTick) {
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            if (doorsFullyClosed(train)) {
                activeRoute.departAfterCloseTick = gameTime + ScenarioTrainAiRuntime.platformDoorDelayTicks;
            }

            return true;
        }

        if (gameTime >= activeRoute.doorsOpenTick) {
            applyPlatformDoors(level, train, platformMarker);
            return true;
        }

        train.control().setDoorLeftTarget(false);
        train.control().setDoorRightTarget(false);
        return true;
    }

    private static boolean doorsFullyClosed(TrainEntity train) {
        TrainControlState control = train.control();
        return !control.isDoorLeftTargetOpen() && !control.isDoorRightTargetOpen() && control.getDoorLeftProgress() <= 1.0e-3f && control.getDoorRightProgress() <= 1.0e-3f;
    }

    private static void applyPlatformDoors(ServerLevel level, TrainEntity train, PlatformMarker platformMarker) {
        TrainDoorSide doorSide = resolvePlatformDoorSide(level, train, platformMarker);
        train.control().setDoorLeftTarget(doorSide == TrainDoorSide.LEFT || doorSide == TrainDoorSide.BOTH);
        train.control().setDoorRightTarget(doorSide == TrainDoorSide.RIGHT || doorSide == TrainDoorSide.BOTH);
    }

    private static TrainDoorSide resolveDoorSideFromRailSide(TrainEntity train, SegmentPoint segmentPoint, StopAreaSide stopAreaSide) {
        if (train == null || segmentPoint == null || segmentPoint.railSegment() == null || stopAreaSide == null) {
            return TrainDoorSide.NONE;
        }

        RailTrace railTrace = RailTrace.build(segmentPoint.railSegment(), RailTrace.sampleCount(segmentPoint.railSegment()));
        double clampedDistance = Math.clamp(segmentPoint.distanceAlong(), 0.0, railTrace.length());
        Vec3 platformTangent = railTrace.sampleAtDistance(clampedDistance).tangent();
        Vec3 horizontalPlatformTangent = new Vec3(platformTangent.x, 0.0, platformTangent.z);
        if (horizontalPlatformTangent.lengthSqr() < 1.0e-9) {
            return TrainDoorSide.NONE;
        }

        Vec3 trainDirection = train.getRailDirection();
        Vec3 horizontalTrainDirection = new Vec3(trainDirection.x, 0.0, trainDirection.z);
        if (horizontalTrainDirection.lengthSqr() < 1.0e-9) {
            return TrainDoorSide.NONE;
        }

        boolean sameDirection = horizontalTrainDirection.normalize().dot(horizontalPlatformTangent.normalize()) >= 0.0;
        return switch (stopAreaSide) {
            case LEFT -> sameDirection ? TrainDoorSide.RIGHT : TrainDoorSide.LEFT;
            case RIGHT -> sameDirection ? TrainDoorSide.LEFT : TrainDoorSide.RIGHT;
        };
    }

    private static void applyTargetNotch(TrainEntity train, int targetNotch, ActiveRoute activeRoute, long gameTime) {
        int clampedTarget = Math.max(train.getEmergencyBrakeNotch(), Math.min(train.getMaxNotchForSounds(), targetNotch));
        int currentNotch = train.control().getThrottleNotch();
        if (currentNotch == clampedTarget) {
            activeRoute.lastTargetNotch = clampedTarget;
            return;
        }

        if (activeRoute.lastTargetNotch == clampedTarget && gameTime < activeRoute.nextControlTick) {
            return;
        }

        train.control().addThrottleNotch(Integer.compare(clampedTarget, currentNotch));
        activeRoute.lastTargetNotch = clampedTarget;
        activeRoute.nextControlTick = gameTime + ScenarioTrainAiRuntime.controlStepTicks;
    }

    private record StopApproachPlan(double targetSpeedMs, double serviceDecelMs2, double emergencyDecelMs2, double requiredDecelMs2, double serviceBrakeDistanceM) {
    }
}
