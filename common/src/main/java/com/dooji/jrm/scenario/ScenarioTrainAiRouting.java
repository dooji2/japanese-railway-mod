package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioAssignedTrainTargets.AssignedTarget;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ScenarioTrainAiRouting {
    private ScenarioTrainAiRouting() {
    }

    static Map<UUID, ScenarioTrainInterlocking.AuthorityPlan> chooseAuthoritiesToGrant(ServerLevel level, List<UUID> consistIds, Map<UUID, String> currentLocationKeys, Map<UUID, List<ScenarioTrainInterlocking.AuthorityPlan>> authorityPlansByConsist) {
        if (level == null || consistIds == null || consistIds.isEmpty()) {
            return Map.of();
        }

        Map<String, UUID> occupiedByLocationKey = new HashMap<>();
        for (UUID consistId : consistIds) {
            String currentLocationKey = currentLocationKeys.get(consistId);
            if (currentLocationKey == null || currentLocationKey.isBlank()) {
                continue;
            }

            occupiedByLocationKey.putIfAbsent(currentLocationKey, consistId);
        }

        List<ScenarioTrainInterlocking.AuthorityPlan> grantedPlans = new ArrayList<>();
        Map<UUID, ScenarioTrainInterlocking.AuthorityPlan> grantedByConsist = new HashMap<>();
        boolean changed;
        do {
            changed = false;
            for (UUID consistId : consistIds) {
                if (grantedByConsist.containsKey(consistId)) {
                    continue;
                }

                List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = authorityPlansByConsist.get(consistId);
                if (authorityPlans == null || authorityPlans.isEmpty()) {
                    continue;
                }

                ScenarioTrainInterlocking.AuthorityPlan selectedPlan = null;
                for (ScenarioTrainInterlocking.AuthorityPlan authorityPlan : authorityPlans) {
                    if (!ScenarioTrainInterlocking.canGrantAuthority(level, authorityPlan, consistId, grantedPlans)) {
                        continue;
                    }

                    UUID occupiedConsistId = occupiedByLocationKey.get(authorityPlan.destinationKey());
                    if (occupiedConsistId != null && !occupiedConsistId.equals(consistId)) {
                        ScenarioTrainInterlocking.AuthorityPlan occupiedPlan = grantedByConsist.get(occupiedConsistId);
                        if (occupiedPlan == null || authorityPlan.destinationKey().equals(occupiedPlan.destinationKey())) {
                            continue;
                        }
                    }

                    selectedPlan = authorityPlan;
                    break;
                }

                if (selectedPlan == null) {
                    continue;
                }

                grantedPlans.add(selectedPlan);
                grantedByConsist.put(consistId, selectedPlan);
                changed = true;
            }
        } while (changed);

        return Map.copyOf(grantedByConsist);
    }

    static UUID findLeadTrainId(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return null;
        }

        TrainEntity leadTrain = TrainConsistManager.getLead(level, consistId);
        if (leadTrain != null) {
            return leadTrain.getUUID();
        }

        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof TrainEntity train && consistId.equals(TrainConsistManager.getConsistId(train))) {
                return train.getUUID();
            }
        }

        return null;
    }

    static ActiveRoute activeRoute(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return null;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).get(consistId);
        if (activeRoute == null) {
            return null;
        }

        if (isStaleActiveRoute(level, consistId, activeRoute)) {
            discardStaleActiveRoute(level, consistId);
            return null;
        }

        return activeRoute;
    }

    static void cleanupInactiveRoutes(ServerLevel level) {
        if (level == null) {
            return;
        }

        List<UUID> removedConsistIds = new ArrayList<>();
        for (Map.Entry<UUID, ActiveRoute> entry : ScenarioTrainAiRuntime.routes(level).entrySet()) {
            ActiveRoute activeRoute = entry.getValue();
            if (activeRoute == null) {
                ScenarioTrainInterlocking.releaseAuthority(level, entry.getKey());
                removedConsistIds.add(entry.getKey());
                continue;
            }

            Entity entity = level.getEntity(activeRoute.leadTrainId);
            if (!(entity instanceof TrainEntity train) || !ScenarioTrainDriverRegistry.get(level).state(entry.getKey()).scheduleActive()) {
                ScenarioTrainInterlocking.releaseAuthority(level, entry.getKey());
                removedConsistIds.add(entry.getKey());
                continue;
            }

            if (!entry.getKey().equals(TrainConsistManager.getConsistId(train))) {
                ScenarioTrainInterlocking.releaseAuthority(level, entry.getKey());
                removedConsistIds.add(entry.getKey());
            }
        }

        for (UUID removedConsistId : removedConsistIds) {
            ScenarioTrainAiRuntime.routes(level).remove(removedConsistId);
        }
    }

    static int normalizeTargetIndex(List<AssignedTarget> routeTargets, boolean loopRoute, int globalTargetIndex) {
        if (routeTargets == null || routeTargets.isEmpty()) {
            return -1;
        }

        if (globalTargetIndex < 0) {
            return loopRoute ? 0 : -1;
        }

        boolean wrappedToRouteStart = false;
        if (globalTargetIndex >= routeTargets.size()) {
            if (!loopRoute) {
                return -1;
            }

            globalTargetIndex = 0;
            wrappedToRouteStart = true;
        }

        for (int checkedTargets = 0; checkedTargets < routeTargets.size(); checkedTargets++) {
            AssignedTarget target = routeTargets.get(globalTargetIndex);
            boolean duplicatePrevious = globalTargetIndex > 0 && sameTarget(routeTargets.get(globalTargetIndex - 1), target);
            boolean duplicateWrappedEnd = wrappedToRouteStart && loopRoute && routeTargets.size() > 1 && sameTarget(routeTargets.get(routeTargets.size() - 1), target);
            if (!duplicatePrevious && !duplicateWrappedEnd) {
                return globalTargetIndex;
            }

            globalTargetIndex++;
            wrappedToRouteStart = false;
            if (globalTargetIndex >= routeTargets.size()) {
                if (!loopRoute) {
                    return -1;
                }

                globalTargetIndex = 0;
            }
        }

        return -1;
    }

    static int normalizeRequestedTargetIndex(List<AssignedTarget> routeTargets, boolean loopRoute, int globalTargetIndex) {
        if (routeTargets == null || routeTargets.isEmpty()) {
            return -1;
        }

        if (globalTargetIndex < 0) {
            return 0;
        }

        if (globalTargetIndex >= routeTargets.size()) {
            return loopRoute ? 0 : -1;
        }

        return globalTargetIndex;
    }

    static ScenarioTrainScheduling.ScheduleContext resolveScheduleContext(
            ServerLevel level,
            UUID consistId,
            List<AssignedTarget> routeTargets,
            int targetIndex,
            ScenarioTrainDriverRegistry.DriverRuntime runtime,
            ActiveRoute previousRoute,
            boolean loopRoute
    ) {
        if (level == null || consistId == null || routeTargets == null || targetIndex < 0 || targetIndex >= routeTargets.size()) {
            return ScenarioTrainScheduling.unscheduled();
        }

        AssignedTarget target = routeTargets.get(targetIndex);
        if (target == null) {
            return previousRoute != null ? carryScheduleContext(level, previousRoute) : carryScheduleContext(runtime);
        }

        if (!target.isPlatform() || !target.scheduledStart()) {
            return previousRoute != null ? carryScheduleContext(level, previousRoute) : carryScheduleContext(runtime);
        }

        List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries = ScenarioTrainRouteRegistry.get(level).taskEntries(consistId);
        if (target.taskEntryIndex() < 0 || target.taskEntryIndex() >= taskEntries.size()) {
            return previousRoute != null ? carryScheduleContext(level, previousRoute) : carryScheduleContext(runtime);
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = taskEntries.get(target.taskEntryIndex());
        if (taskEntry == null || !taskEntry.usesTimeField()) {
            return previousRoute != null ? carryScheduleContext(level, previousRoute) : carryScheduleContext(runtime);
        }

        long nowMillis = ScenarioWorldState.nowMillis(level);
        if (previousRoute != null) {
            if (loopRoute && targetIndex <= previousRoute.globalTargetIndex) {
                return new ScenarioTrainScheduling.ScheduleContext(
                        target.taskEntryIndex(),
                        nowMillis,
                        0L,
                        0L,
                        nowMillis,
                        taskEntry.scheduledMinutes(),
                        true
                );
            }

            if (previousRoute.relativeCycleScheduling && previousRoute.cycleAnchorTimeMillis > 0L) {
                long scheduledStartTimeMillis = ScenarioTrainScheduling.loopCycleScheduledStartTimeMillis(
                        previousRoute.cycleAnchorTimeMillis,
                        previousRoute.cycleAnchorScheduledMinutes,
                        taskEntry.scheduledMinutes()
                );
                return new ScenarioTrainScheduling.ScheduleContext(
                        target.taskEntryIndex(),
                        scheduledStartTimeMillis,
                        0L,
                        Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                        previousRoute.cycleAnchorTimeMillis,
                        previousRoute.cycleAnchorScheduledMinutes,
                        true
                );
            }

            if (previousRoute.scheduledTaskStartTimeMillis <= 0L) {
                long scheduledStartTimeMillis = ScenarioTrainScheduling.initialScheduledStartTimeMillis(taskEntry, nowMillis);
                return new ScenarioTrainScheduling.ScheduleContext(
                        target.taskEntryIndex(),
                        scheduledStartTimeMillis,
                        0L,
                        Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                        scheduledStartTimeMillis,
                        taskEntry.scheduledMinutes(),
                        false
                );
            }

            long previousDelayTicks = ScenarioTrainAiRuntime.currentDelayTicks(level, previousRoute, level.getGameTime());
            if (previousRoute.scheduledTaskEntryIndex == target.taskEntryIndex()) {
                return new ScenarioTrainScheduling.ScheduleContext(
                        target.taskEntryIndex(),
                        previousRoute.scheduledTaskStartTimeMillis,
                        nextPlannedElapsedBeforeTargetTicks(level, previousRoute),
                        previousDelayTicks,
                        previousRoute.cycleAnchorTimeMillis,
                        previousRoute.cycleAnchorScheduledMinutes,
                        false
                );
            }

            long scheduledStartTimeMillis = ScenarioTrainScheduling.nextScheduledStartTimeMillis(taskEntry, previousRoute.scheduledTaskStartTimeMillis);
            if (ScenarioTrainScheduling.isMajorDelay(previousDelayTicks)) {
                scheduledStartTimeMillis = Math.max(nowMillis, scheduledStartTimeMillis);
            }

            return new ScenarioTrainScheduling.ScheduleContext(
                    target.taskEntryIndex(),
                    scheduledStartTimeMillis,
                    0L,
                    Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                    previousRoute.cycleAnchorTimeMillis > 0L ? previousRoute.cycleAnchorTimeMillis : scheduledStartTimeMillis,
                    previousRoute.cycleAnchorTimeMillis > 0L ? previousRoute.cycleAnchorScheduledMinutes : taskEntry.scheduledMinutes(),
                    false
            );
        }

        if (runtime != null) {
            if (runtime.scheduledTaskStartTimeMillis() > 0L && runtime.scheduledTaskEntryIndex() == target.taskEntryIndex()) {
                return new ScenarioTrainScheduling.ScheduleContext(
                        runtime.scheduledTaskEntryIndex(),
                        runtime.scheduledTaskStartTimeMillis(),
                        runtime.plannedElapsedBeforeTargetTicks(),
                        runtime.delayTicks(),
                        runtime.cycleAnchorTimeMillis(),
                        runtime.cycleAnchorScheduledMinutes(),
                        runtime.relativeCycleScheduling()
                );
            }

            if (runtime.relativeCycleScheduling() && runtime.cycleAnchorTimeMillis() > 0L) {
                long scheduledStartTimeMillis = ScenarioTrainScheduling.loopCycleScheduledStartTimeMillis(
                        runtime.cycleAnchorTimeMillis(),
                        runtime.cycleAnchorScheduledMinutes(),
                        taskEntry.scheduledMinutes()
                );
                return new ScenarioTrainScheduling.ScheduleContext(
                        target.taskEntryIndex(),
                        scheduledStartTimeMillis,
                        0L,
                        Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                        runtime.cycleAnchorTimeMillis(),
                        runtime.cycleAnchorScheduledMinutes(),
                        true
                );
            }

            long scheduledStartTimeMillis = runtime.scheduledTaskStartTimeMillis() > 0L
                    ? ScenarioTrainScheduling.nextScheduledStartTimeMillis(taskEntry, runtime.scheduledTaskStartTimeMillis())
                    : ScenarioTrainScheduling.initialScheduledStartTimeMillis(taskEntry, nowMillis);
            if (ScenarioTrainScheduling.isMajorDelay(runtime.delayTicks())) {
                scheduledStartTimeMillis = Math.max(nowMillis, scheduledStartTimeMillis);
            }

            return new ScenarioTrainScheduling.ScheduleContext(
                    target.taskEntryIndex(),
                    scheduledStartTimeMillis,
                    0L,
                    Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                    runtime.cycleAnchorTimeMillis() > 0L ? runtime.cycleAnchorTimeMillis() : scheduledStartTimeMillis,
                    runtime.cycleAnchorTimeMillis() > 0L ? runtime.cycleAnchorScheduledMinutes() : taskEntry.scheduledMinutes(),
                    false
            );
        }

        long scheduledStartTimeMillis = ScenarioTrainScheduling.initialScheduledStartTimeMillis(taskEntry, nowMillis);
        return new ScenarioTrainScheduling.ScheduleContext(
                target.taskEntryIndex(),
                scheduledStartTimeMillis,
                0L,
                Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                scheduledStartTimeMillis,
                taskEntry.scheduledMinutes(),
                false
        );
    }

    static void updatePowerAndLights(TrainEntity train, ServerLevel level, ActiveRoute activeRoute) {
        TrainControlState control = train.control();
        TrainEntity pantographTrain = resolvePantographTrain(train);
        if (pantographTrain != null && !pantographTrain.control().isPantographRaised()) {
            pantographTrain.control().togglePantograph();
        }

        boolean lightsOn = shouldUseInteriorLights(train, level, activeRoute);
        if (control.areInteriorLightsOn() != lightsOn && control.isLinePowered()) {
            control.setInteriorLightsOn(lightsOn);
        }
    }

    static void handleSafetySystems(TrainEntity train) {
        if (train == null) {
            return;
        }

        TrainAtsState ats = train.ats();
        int atsState = ats.getAtsStateValue();
        if ((atsState == TrainEntity.atsStateWarning || atsState == TrainEntity.atsStatePWarning) && !ats.isAtsAcknowledgedFlag()) {
            ats.acknowledge();
            return;
        }

        if ((atsState == TrainEntity.atsStateEmergency || atsState == TrainEntity.atsStatePEmergency) && Math.abs(train.getSpeed() * 72.0) <= 0.2 && train.control().getThrottleNotch() <= 0) {
            ats.acknowledge();
        }
    }

    static String currentLocationKey(ServerLevel level, TrainEntity leadTrain) {
        if (level == null || leadTrain == null) {
            return null;
        }

        RailAnchor frontAnchor = ScenarioTrainAiRuntime.bogieAnchor(level, leadTrain.getFrontBogieEntityId());
        RailAnchor rearAnchor = ScenarioTrainAiRuntime.bogieAnchor(level, leadTrain.getRearBogieEntityId());
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            if (anchorWithinPath(frontAnchor, platformMarker.pathSections()) || anchorWithinPath(rearAnchor, platformMarker.pathSections())) {
                return "platform:" + platformMarker.markerId();
            }
        }

        for (ScenarioSidingMarkerRegistry.SidingMarker sidingMarker : ScenarioSidingMarkerRegistry.get(level).markers()) {
            if (anchorWithinPath(frontAnchor, sidingMarker.pathSections()) || anchorWithinPath(rearAnchor, sidingMarker.pathSections())) {
                return "siding:" + sidingMarker.markerId();
            }
        }

        return null;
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

    private static boolean isStaleActiveRoute(ServerLevel level, UUID consistId, ActiveRoute activeRoute) {
        if (level == null || consistId == null || activeRoute == null) {
            return true;
        }

        if (!ScenarioTrainDriverRegistry.get(level).state(consistId).running()) {
            return true;
        }

        Entity entity = level.getEntity(activeRoute.leadTrainId);
        if (!(entity instanceof TrainEntity train)) {
            return true;
        }

        return !consistId.equals(TrainConsistManager.getConsistId(train));
    }

    private static void discardStaleActiveRoute(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        if (ScenarioTrainAiRuntime.routes(level).remove(consistId) == null) {
            return;
        }

        ScenarioTrainInterlocking.releaseAuthority(level, consistId);
        ScenarioTrainAiRuntime.clearScriptState(level, consistId);
    }

    private static ScenarioTrainScheduling.ScheduleContext carryScheduleContext(ServerLevel level, ActiveRoute previousRoute) {
        if (previousRoute == null || previousRoute.scheduledTaskStartTimeMillis <= 0L) {
            return ScenarioTrainScheduling.unscheduled();
        }

        long plannedElapsedBeforeTargetTicks = completedScheduledRoute(previousRoute)
                ? nextPlannedElapsedBeforeTargetTicks(level, previousRoute)
                : previousRoute.plannedElapsedBeforeTargetTicks;
        return new ScenarioTrainScheduling.ScheduleContext(
                previousRoute.scheduledTaskEntryIndex,
                previousRoute.scheduledTaskStartTimeMillis,
                plannedElapsedBeforeTargetTicks,
                ScenarioTrainAiRuntime.currentDelayTicks(level, previousRoute, level.getGameTime()),
                previousRoute.cycleAnchorTimeMillis,
                previousRoute.cycleAnchorScheduledMinutes,
                previousRoute.relativeCycleScheduling
        );
    }

    private static ScenarioTrainScheduling.ScheduleContext carryScheduleContext(ScenarioTrainDriverRegistry.DriverRuntime runtime) {
        if (runtime == null || runtime.scheduledTaskStartTimeMillis() <= 0L) {
            return ScenarioTrainScheduling.unscheduled();
        }

        return new ScenarioTrainScheduling.ScheduleContext(
                runtime.scheduledTaskEntryIndex(),
                runtime.scheduledTaskStartTimeMillis(),
                runtime.plannedElapsedBeforeTargetTicks(),
                runtime.delayTicks(),
                runtime.cycleAnchorTimeMillis(),
                runtime.cycleAnchorScheduledMinutes(),
                runtime.relativeCycleScheduling()
        );
    }

    private static boolean completedScheduledRoute(ActiveRoute activeRoute) {
        if (activeRoute == null || activeRoute.stops.isEmpty()) {
            return false;
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.stops.size() - 1);
        return stopPlan != null && stopPlan.isPlatform();
    }

    private static long nextPlannedElapsedBeforeTargetTicks(ServerLevel level, ActiveRoute previousRoute) {
        if (level == null || previousRoute == null) {
            return 0L;
        }

        Entity leadEntity = level.getEntity(previousRoute.leadTrainId);
        if (!(leadEntity instanceof TrainEntity leadTrain)) {
            return previousRoute.plannedElapsedBeforeTargetTicks;
        }

        long plannedElapsedTicks = previousRoute.plannedElapsedBeforeTargetTicks
                + ScenarioTrainScheduling.fullLegRunTicks(previousRoute.totalLength, ScenarioTrainScheduling.scheduledCruiseKmh(leadTrain));
        PlatformMarker platformMarker = null;
        if (!previousRoute.stops.isEmpty()) {
            StopPlan stopPlan = previousRoute.stops.get(previousRoute.stops.size() - 1);
            if (stopPlan.isPlatform()) {
                platformMarker = ScenarioTrainAiRuntime.platformMarkerById(level, stopPlan.markerId);
            }
        }
        if (platformMarker != null) {
            plannedElapsedTicks += ScenarioTrainScheduling.scheduledDwellTicks(platformMarker);
        }

        return plannedElapsedTicks;
    }

    private static boolean sameTarget(AssignedTarget first, AssignedTarget second) {
        return first != null
                && second != null
                && first.kind() == second.kind()
                && first.markerId() == second.markerId();
    }

    private static boolean shouldUseInteriorLights(TrainEntity train, ServerLevel level, ActiveRoute activeRoute) {
        if (train == null || level == null || activeRoute == null) {
            return false;
        }

        if (level.isNight()) {
            activeRoute.tunnelCoveredTicks = 0;
            activeRoute.tunnelClearTicks = 0;
            return true;
        }

        BlockPos roofPos = BlockPos.containing(train.getX(), train.getY() + Math.max(1.0, train.getDefinition().bodyHeight()), train.getZ());
        boolean covered = !level.canSeeSky(roofPos);
        if (covered) {
            activeRoute.tunnelCoveredTicks = Math.min(20, activeRoute.tunnelCoveredTicks + 1);
            activeRoute.tunnelClearTicks = 0;
            return activeRoute.tunnelCoveredTicks >= 20 || train.control().areInteriorLightsOn();
        }

        activeRoute.tunnelCoveredTicks = 0;
        if (train.control().areInteriorLightsOn() && activeRoute.tunnelClearTicks < 80) {
            activeRoute.tunnelClearTicks++;
            return true;
        }

        activeRoute.tunnelClearTicks = 0;
        return false;
    }

    private static boolean anchorWithinPath(RailAnchor anchor, List<PathSection> pathSections) {
        if (anchor == null || pathSections == null || pathSections.isEmpty()) {
            return false;
        }

        for (PathSection pathSection : pathSections) {
            if (!RailGraph.sameSegment(anchor.railSegment(), pathSection.railSegment())) {
                continue;
            }

            double distanceAlong = anchorDistanceAlong(pathSection.railSegment(), anchor);
            double minDistance = Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) - 0.5;
            double maxDistance = Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) + 0.5;
            if (distanceAlong >= minDistance && distanceAlong <= maxDistance) {
                return true;
            }
        }

        return false;
    }

    private static double anchorDistanceAlong(RailSegment routeSegment, RailAnchor anchor) {
        if (routeSegment.startPos().equals(anchor.startPos()) && routeSegment.endPos().equals(anchor.endPos())) {
            return anchor.distanceAlong();
        }

        RailTrace railTrace = RailTrace.build(routeSegment, RailTrace.sampleCount(routeSegment));
        return railTrace.length() - anchor.distanceAlong();
    }
}
