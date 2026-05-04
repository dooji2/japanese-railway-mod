package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ScriptSync;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainAiController {
    private ScenarioTrainAiController() {
    }

    public static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId) {
        return start(level, searchCenter, consistId, null, 0, null, null);
    }

    static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex) {
        return start(level, searchCenter, consistId, preferredRearAnchor, globalTargetIndex, null, null);
    }

    static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex, ActiveRoute previousRoute) {
        return start(level, searchCenter, consistId, preferredRearAnchor, globalTargetIndex, null, previousRoute);
    }

    private static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex, ScenarioTrainDriverRegistry.DriverRuntime restoredRuntime, ActiveRoute previousRoute) {
        if (level == null || searchCenter == null || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        if (!driverState.scheduleActive()) {
            if (driverState.manualScheduleActive()) {
                ScenarioTrainDriverRegistry.get(level).setManualScheduleActive(consistId, false);
            }
            stop(level, consistId);
            return false;
        }

        List<AssignedTarget> routeTargets = ScenarioTrainAiRuntime.enabledRouteTargets(level, consistId);
        if (routeTargets.isEmpty()) {
            if (driverState.manualScheduleActive()) {
                ScenarioTrainDriverRegistry.get(level).setManualScheduleActive(consistId, false);
            }
            stop(level, consistId);
            return false;
        }

        int requestedTargetIndex = normalizeRequestedTargetIndex(routeTargets, driverState.loopRoute(), globalTargetIndex);
        int normalizedTargetIndex = normalizeTargetIndex(routeTargets, driverState.loopRoute(), requestedTargetIndex);
        if (normalizedTargetIndex < 0) {
            if (driverState.manualScheduleActive()) {
                ScenarioTrainDriverRegistry.get(level).setManualScheduleActive(consistId, false);
            }
            stop(level, consistId);
            return false;
        }

        ScenarioTrainDriverRegistry.DriverRuntime persistedRuntime = restoredRuntime != null ? restoredRuntime : driverState.runtime();
        AssignedTarget target = routeTargets.get(normalizedTargetIndex);
        ScenarioTrainScheduleLogic.ScheduleContext scheduleContext = resolveScheduleContext(level, consistId, routeTargets, normalizedTargetIndex, persistedRuntime, previousRoute, driverState.loopRoute());
        if (target != null && target.isPlatform() && target.scheduledStart() && scheduleContext.scheduledTaskStartTimeMillis() > 0L && System.currentTimeMillis() < scheduleContext.scheduledTaskStartTimeMillis()) {
            UUID leadTrainId = previousRoute != null ? previousRoute.leadTrainId : (restoredRuntime != null ? restoredRuntime.leadTrainId() : findLeadTrainId(level, consistId));
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, preferredRearAnchor, searchCenter, normalizedTargetIndex, leadTrainId, scheduleContext);
            return false;
        }

        PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, searchCenter, consistId, preferredRearAnchor, target);
        if (plannedRoute == null) {
            UUID leadTrainId = previousRoute != null ? previousRoute.leadTrainId : (restoredRuntime != null ? restoredRuntime.leadTrainId() : findLeadTrainId(level, consistId));
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, preferredRearAnchor, searchCenter, normalizedTargetIndex, leadTrainId, scheduleContext);
            return false;
        }

        List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = ScenarioTrainInterlocking.buildAuthorityPlans(level, consistId, plannedRoute);
        if (authorityPlans.isEmpty()) {
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext);
            return false;
        }

        for (ScenarioTrainInterlocking.AuthorityPlan authorityPlan : authorityPlans) {
            if (!ScenarioTrainInterlocking.canGrantAuthority(level, authorityPlan, consistId)) {
                continue;
            }

            if (ScenarioTrainAiPlanning.activateRoute(level, consistId, restoredRuntime, normalizedTargetIndex, plannedRoute, authorityPlan, scheduleContext, driverState.enabled())) {
                return true;
            }
        }

        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext);
        return false;
    }

    public static boolean resume(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        if (driverRuntime == null) {
            return false;
        }

        Vec3 searchCenter = ScenarioTrainAiRuntime.resolveSearchCenter(level, consistId, driverRuntime.leadTrainId(), driverRuntime.searchCenter());
        if (searchCenter == null) {
            return false;
        }

        if (!start(level, searchCenter, consistId, driverRuntime.useRearAnchor(), driverRuntime.globalTargetIndex(), driverRuntime, null)) {
            return false;
        }

        return isRunning(level, consistId);
    }

    public static void dispatchWaiting(ServerLevel level) {
        if (level == null) {
            return;
        }

        cleanupInactiveRoutes(level);
        ScenarioTrainInterlocking.cleanup(level);

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        List<UUID> waitingConsistIds = new ArrayList<>();
        for (UUID consistId : driverRegistry.consistIds()) {
            if (ScenarioTrainAiRuntime.routes(level).containsKey(consistId)) {
                continue;
            }

            ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
            if (!driverState.running()) {
                continue;
            }

            waitingConsistIds.add(consistId);
        }

        waitingConsistIds.sort((first, second) -> {
            ScenarioTrainDriverRegistry.DriverRuntime firstRuntime = driverRegistry.state(first).runtime();
            ScenarioTrainDriverRegistry.DriverRuntime secondRuntime = driverRegistry.state(second).runtime();
            int firstIndex = firstRuntime != null ? firstRuntime.globalTargetIndex() : Integer.MAX_VALUE;
            int secondIndex = secondRuntime != null ? secondRuntime.globalTargetIndex() : Integer.MAX_VALUE;
            int comparison = Integer.compare(firstIndex, secondIndex);
            return comparison != 0 ? comparison : first.toString().compareTo(second.toString());
        });

        Map<UUID, ScenarioTrainDriverRegistry.DriverRuntime> driverRuntimes = new HashMap<>();
        Map<UUID, Integer> targetIndexes = new HashMap<>();
        Map<UUID, PlannedRoute> plannedRoutes = new HashMap<>();
        Map<UUID, String> currentLocationKeys = new HashMap<>();
        Map<UUID, List<ScenarioTrainInterlocking.AuthorityPlan>> authorityPlansByConsist = new HashMap<>();
        for (UUID consistId : waitingConsistIds) {
            ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
            ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
            if (driverRuntime == null) {
                continue;
            }

            Vec3 searchCenter = ScenarioTrainAiRuntime.resolveSearchCenter(level, consistId, driverRuntime.leadTrainId(), driverRuntime.searchCenter());
            if (searchCenter == null) {
                continue;
            }

            List<AssignedTarget> routeTargets = ScenarioTrainAiRuntime.enabledRouteTargets(level, consistId);
            if (routeTargets.isEmpty()) {
                stop(level, consistId);
                continue;
            }

            int requestedTargetIndex = normalizeRequestedTargetIndex(routeTargets, driverState.loopRoute(), driverRuntime.globalTargetIndex());
            int normalizedTargetIndex = normalizeTargetIndex(routeTargets, driverState.loopRoute(), requestedTargetIndex);
            if (normalizedTargetIndex < 0) {
                stop(level, consistId);
                continue;
            }

            AssignedTarget target = routeTargets.get(normalizedTargetIndex);
            ScenarioTrainScheduleLogic.ScheduleContext scheduleContext = resolveScheduleContext(level, consistId, routeTargets, normalizedTargetIndex, driverRuntime, null, driverState.loopRoute());
            if (target != null && target.isPlatform() && target.scheduledStart() && scheduleContext.scheduledTaskStartTimeMillis() > 0L && System.currentTimeMillis() < scheduleContext.scheduledTaskStartTimeMillis()) {
                ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, driverRuntime.useRearAnchor(), searchCenter, normalizedTargetIndex, driverRuntime.leadTrainId(), scheduleContext);
                continue;
            }

            PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, searchCenter, consistId, driverRuntime.useRearAnchor(), target);
            if (plannedRoute == null) {
                continue;
            }

            List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = ScenarioTrainInterlocking.buildAuthorityPlans(level, consistId, plannedRoute);
            if (authorityPlans.isEmpty()) {
                continue;
            }

            driverRuntimes.put(consistId, driverRuntime);
            targetIndexes.put(consistId, normalizedTargetIndex);
            plannedRoutes.put(consistId, plannedRoute);
            currentLocationKeys.put(consistId, currentLocationKey(level, plannedRoute.leadTrain));
            authorityPlansByConsist.put(consistId, authorityPlans);
        }

        for (Map.Entry<UUID, ScenarioTrainInterlocking.AuthorityPlan> entry : chooseAuthoritiesToGrant(level, waitingConsistIds, currentLocationKeys, authorityPlansByConsist).entrySet()) {
            UUID consistId = entry.getKey();
            ScenarioTrainAiPlanning.activateRoute(
                    level,
                    consistId,
                    driverRuntimes.get(consistId),
                    targetIndexes.get(consistId),
                    plannedRoutes.get(consistId),
                    entry.getValue(),
                    resolveScheduleContext(level, consistId, ScenarioTrainAiRuntime.enabledRouteTargets(level, consistId), targetIndexes.get(consistId), driverRuntimes.get(consistId), null, driverRegistry.state(consistId).loopRoute()),
                    driverRegistry.state(consistId).enabled()
            );
        }
    }

    public static void refresh(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).get(consistId);
        if (activeRoute == null) {
            dispatchWaiting(level);
            return;
        }

        if (activeRoute.committed() || ScenarioTrainInterlocking.isCommitted(level, consistId)) {
            return;
        }

        ScenarioTrainAiRuntime.routes(level).remove(consistId);
        ScenarioTrainInterlocking.releaseAuthority(level, consistId);
        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, activeRoute.globalTargetIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, level.getGameTime()));
        dispatchWaiting(level);
    }

    public static boolean isRunning(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return false;
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return ScenarioTrainAiRuntime.routes(level).containsKey(consistId);
        }

        return activeRoute(serverLevel, consistId) != null;
    }

    public static void clearAllState() {
        ScenarioTrainAiRuntime.clear();
        ScenarioTrainInterlocking.clear();
    }

    public static void stop(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).remove(consistId);
        if (activeRoute == null) {
            ScenarioTrainInterlocking.releaseAuthority(serverLevel, consistId);
            ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
            ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
            ScenarioTrainAiRuntime.clearScriptState(serverLevel, consistId);
            if (driverState.runtime() != null) {
                ScriptSync.broadcastTrain(serverLevel);
            }
            return;
        }

        ScenarioTrainInterlocking.releaseAuthority(serverLevel, consistId);

        Entity entity = serverLevel.getEntity(activeRoute.leadTrainId);
        if (entity instanceof TrainEntity leadTrain) {
            ScenarioTrainAiRuntime.applyImmediateNotch(leadTrain, 0);
            leadTrain.setDoorLeftTarget(false);
            leadTrain.setDoorRightTarget(false);
            TrainEntity pantographTrain = resolvePantographTrain(leadTrain);
            if (pantographTrain != null && pantographTrain.isPantographRaised()) {
                pantographTrain.togglePantograph();
            }
        }

        ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
        ScenarioTrainAiRuntime.clearScriptState(serverLevel, consistId);
        ScriptSync.broadcastTrain(serverLevel);
        dispatchWaiting(serverLevel);
    }

    static boolean prepareConsistForStart(TrainEntity leadTrain, int desiredReverser) {
        TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
        if (consist == null) {
            leadTrain.setDoorLeftTarget(false);
            leadTrain.setDoorRightTarget(false);
            ScenarioTrainAiRuntime.applyImmediateNotch(leadTrain, 0);
            if (leadTrain.getReverser() != 0 && !leadTrain.setReverser(0)) {
                return false;
            }

            if (leadTrain.getReverser() != desiredReverser && !leadTrain.setReverser(desiredReverser)) {
                return false;
            }

            return true;
        }

        boolean singleCarConsist = consist.cars().size() <= 1;
        for (TrainConsist.CarState car : consist.cars()) {
            TrainEntity train = car.train();
            train.setDoorLeftTarget(false);
            train.setDoorRightTarget(false);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, 0);
        }

        for (TrainConsist.CarState car : consist.cars()) {
            TrainEntity train = car.train();
            if (train.getUUID().equals(leadTrain.getUUID())) {
                continue;
            }

            if (train.getReverser() != 0 && !train.setReverser(0)) {
                return false;
            }
        }

        if (!singleCarConsist && leadTrain.getReverser() != 0 && leadTrain.getReverser() != desiredReverser && !leadTrain.setReverser(0)) {
            return false;
        }

        if (leadTrain.getReverser() != desiredReverser && !leadTrain.setReverser(desiredReverser)) {
            return false;
        }

        return true;
    }

    static void updatePowerAndLights(TrainEntity train, ServerLevel level, ActiveRoute activeRoute) {
        TrainEntity pantographTrain = resolvePantographTrain(train);
        if (pantographTrain != null && !pantographTrain.isPantographRaised()) {
            pantographTrain.togglePantograph();
        }

        boolean lightsOn = shouldUseInteriorLights(train, level, activeRoute);
        if (train.areInteriorLightsOn() != lightsOn && train.isLinePowered()) {
            train.setInteriorLightsOn(lightsOn);
        }
    }

    static void handleSafetySystems(TrainEntity train) {
        if (train == null) {
            return;
        }

        int atsState = train.getAtsStateValue();
        if ((atsState == TrainEntity.atsStateWarning || atsState == TrainEntity.atsStatePWarning) && !train.isAtsAcknowledgedFlag()) {
            train.acknowledgeAts();
            return;
        }

        if ((atsState == TrainEntity.atsStateEmergency || atsState == TrainEntity.atsStatePEmergency) && Math.abs(train.getSpeed() * 72.0) <= 0.2 && train.getThrottleNotch() <= 0) {
            train.acknowledgeAts();
        }
    }

    public static void tick(TrainEntity train) {
        ScenarioTrainAiDriving.tick(train);
    }

    static RouteProgressSnapshot routeProgress(ServerLevel level, UUID consistId) {
        return ScenarioTrainAiRuntime.routeProgress(level, consistId);
    }

    private static Map<UUID, ScenarioTrainInterlocking.AuthorityPlan> chooseAuthoritiesToGrant(ServerLevel level, List<UUID> consistIds, Map<UUID, String> currentLocationKeys, Map<UUID, List<ScenarioTrainInterlocking.AuthorityPlan>> authorityPlansByConsist) {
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

    private static UUID findLeadTrainId(ServerLevel level, UUID consistId) {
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

    private static ActiveRoute activeRoute(ServerLevel level, UUID consistId) {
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

    private static void cleanupInactiveRoutes(ServerLevel level) {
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

    private static int normalizeTargetIndex(List<AssignedTarget> routeTargets, boolean loopRoute, int globalTargetIndex) {
        if (routeTargets == null || routeTargets.isEmpty()) {
            return -1;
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

    private static int normalizeRequestedTargetIndex(List<AssignedTarget> routeTargets, boolean loopRoute, int globalTargetIndex) {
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

    private static ScenarioTrainScheduleLogic.ScheduleContext resolveScheduleContext(
            ServerLevel level,
            UUID consistId,
            List<AssignedTarget> routeTargets,
            int targetIndex,
            ScenarioTrainDriverRegistry.DriverRuntime runtime,
            ActiveRoute previousRoute,
            boolean loopRoute
    ) {
        if (level == null || consistId == null || routeTargets == null || targetIndex < 0 || targetIndex >= routeTargets.size()) {
            return ScenarioTrainScheduleLogic.unscheduled();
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

        long nowMillis = System.currentTimeMillis();
        if (previousRoute != null) {
            if (loopRoute && targetIndex <= previousRoute.globalTargetIndex) {
                return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                long scheduledStartTimeMillis = ScenarioTrainScheduleLogic.loopCycleScheduledStartTimeMillis(
                        previousRoute.cycleAnchorTimeMillis,
                        previousRoute.cycleAnchorScheduledMinutes,
                        taskEntry.scheduledMinutes()
                );
                return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                long scheduledStartTimeMillis = ScenarioTrainScheduleLogic.initialScheduledStartTimeMillis(taskEntry, nowMillis);
                return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                return new ScenarioTrainScheduleLogic.ScheduleContext(
                        target.taskEntryIndex(),
                        previousRoute.scheduledTaskStartTimeMillis,
                        nextPlannedElapsedBeforeTargetTicks(level, previousRoute),
                        previousDelayTicks,
                        previousRoute.cycleAnchorTimeMillis,
                        previousRoute.cycleAnchorScheduledMinutes,
                        false
                );
            }

            long scheduledStartTimeMillis = ScenarioTrainScheduleLogic.nextScheduledStartTimeMillis(taskEntry, previousRoute.scheduledTaskStartTimeMillis);
            if (ScenarioTrainScheduleLogic.isMajorDelay(previousDelayTicks)) {
                scheduledStartTimeMillis = Math.max(nowMillis, scheduledStartTimeMillis);
            }

            return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                long scheduledStartTimeMillis = ScenarioTrainScheduleLogic.loopCycleScheduledStartTimeMillis(
                        runtime.cycleAnchorTimeMillis(),
                        runtime.cycleAnchorScheduledMinutes(),
                        taskEntry.scheduledMinutes()
                );
                return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                    ? ScenarioTrainScheduleLogic.nextScheduledStartTimeMillis(taskEntry, runtime.scheduledTaskStartTimeMillis())
                    : ScenarioTrainScheduleLogic.initialScheduledStartTimeMillis(taskEntry, nowMillis);
            if (ScenarioTrainScheduleLogic.isMajorDelay(runtime.delayTicks())) {
                scheduledStartTimeMillis = Math.max(nowMillis, scheduledStartTimeMillis);
            }

            return new ScenarioTrainScheduleLogic.ScheduleContext(
                    target.taskEntryIndex(),
                    scheduledStartTimeMillis,
                    0L,
                    Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                    runtime.cycleAnchorTimeMillis() > 0L ? runtime.cycleAnchorTimeMillis() : scheduledStartTimeMillis,
                    runtime.cycleAnchorTimeMillis() > 0L ? runtime.cycleAnchorScheduledMinutes() : taskEntry.scheduledMinutes(),
                    false
            );
        }

        long scheduledStartTimeMillis = ScenarioTrainScheduleLogic.initialScheduledStartTimeMillis(taskEntry, nowMillis);
        return new ScenarioTrainScheduleLogic.ScheduleContext(
                target.taskEntryIndex(),
                scheduledStartTimeMillis,
                0L,
                Math.max(0L, (nowMillis - scheduledStartTimeMillis) / 50L),
                scheduledStartTimeMillis,
                taskEntry.scheduledMinutes(),
                false
        );
    }

    private static ScenarioTrainScheduleLogic.ScheduleContext carryScheduleContext(ServerLevel level, ActiveRoute previousRoute) {
        if (previousRoute == null || previousRoute.scheduledTaskStartTimeMillis <= 0L) {
            return ScenarioTrainScheduleLogic.unscheduled();
        }

        long plannedElapsedBeforeTargetTicks = completedScheduledRoute(previousRoute)
                ? nextPlannedElapsedBeforeTargetTicks(level, previousRoute)
                : previousRoute.plannedElapsedBeforeTargetTicks;
        return new ScenarioTrainScheduleLogic.ScheduleContext(
                previousRoute.scheduledTaskEntryIndex,
                previousRoute.scheduledTaskStartTimeMillis,
                plannedElapsedBeforeTargetTicks,
                ScenarioTrainAiRuntime.currentDelayTicks(level, previousRoute, level.getGameTime()),
                previousRoute.cycleAnchorTimeMillis,
                previousRoute.cycleAnchorScheduledMinutes,
                previousRoute.relativeCycleScheduling
        );
    }

    private static ScenarioTrainScheduleLogic.ScheduleContext carryScheduleContext(ScenarioTrainDriverRegistry.DriverRuntime runtime) {
        if (runtime == null || runtime.scheduledTaskStartTimeMillis() <= 0L) {
            return ScenarioTrainScheduleLogic.unscheduled();
        }

        return new ScenarioTrainScheduleLogic.ScheduleContext(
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
                + ScenarioTrainScheduleLogic.fullLegRunTicks(previousRoute.totalLength, ScenarioTrainScheduleLogic.scheduledCruiseKmh(leadTrain));
        PlatformMarker platformMarker = null;
        if (!previousRoute.stops.isEmpty()) {
            StopPlan stopPlan = previousRoute.stops.get(previousRoute.stops.size() - 1);
            if (stopPlan.isPlatform()) {
                platformMarker = ScenarioTrainAiRuntime.platformMarkerById(level, stopPlan.markerId);
            }
        }
        if (platformMarker != null) {
            plannedElapsedTicks += ScenarioTrainScheduleLogic.scheduledDwellTicks(platformMarker);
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
            return activeRoute.tunnelCoveredTicks >= 20 || train.areInteriorLightsOn();
        }

        activeRoute.tunnelCoveredTicks = 0;
        if (train.areInteriorLightsOn() && activeRoute.tunnelClearTicks < 80) {
            activeRoute.tunnelClearTicks++;
            return true;
        }

        activeRoute.tunnelClearTicks = 0;
        return false;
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

    private static TrainEntity resolvePantographTrain(TrainEntity train) {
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
            if (car.trainDefinition().hasPantograph()) {
                return car.train();
            }
        }

        return null;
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
    static record RouteProgressSnapshot(UUID leadTrainId, int globalTargetIndex, int platformMarkerId, double remainingDistance, boolean dwelling, long dwellTicksRemaining) {
    }
}
