package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.scenario.ScenarioAssignedTrainTargets.AssignedTarget;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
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
            stop(level, consistId, true);
            return false;
        }

        List<AssignedTarget> routeTargets = ScenarioTrainAiRuntime.enabledRouteTargets(level, consistId);
        if (routeTargets.isEmpty()) {
            if (driverState.manualScheduleActive()) {
                ScenarioTrainDriverRegistry.get(level).setManualScheduleActive(consistId, false);
            }
            stop(level, consistId, true);
            return false;
        }

        int requestedTargetIndex = ScenarioTrainAiRouting.normalizeRequestedTargetIndex(routeTargets, driverState.loopRoute(), globalTargetIndex);
        int normalizedTargetIndex = ScenarioTrainAiRouting.normalizeTargetIndex(routeTargets, driverState.loopRoute(), requestedTargetIndex);
        if (normalizedTargetIndex < 0) {
            if (driverState.manualScheduleActive()) {
                ScenarioTrainDriverRegistry.get(level).setManualScheduleActive(consistId, false);
            }
            stop(level, consistId, true);
            return false;
        }

        ScenarioTrainDriverRegistry.DriverRuntime persistedRuntime = restoredRuntime != null ? restoredRuntime : driverState.runtime();
        AssignedTarget target = routeTargets.get(normalizedTargetIndex);
        ScenarioTrainScheduling.ScheduleContext scheduleContext = ScenarioTrainAiRouting.resolveScheduleContext(level, consistId, routeTargets, normalizedTargetIndex, persistedRuntime, previousRoute, driverState.loopRoute());
        PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, searchCenter, consistId, preferredRearAnchor, target);
        if (plannedRoute == null) {
            UUID leadTrainId = previousRoute != null ? previousRoute.leadTrainId : (restoredRuntime != null ? restoredRuntime.leadTrainId() : ScenarioTrainAiRouting.findLeadTrainId(level, consistId));
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, preferredRearAnchor, searchCenter, normalizedTargetIndex, leadTrainId, scheduleContext, null);
            return false;
        }

        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, plannedRoute);
        if (target.scheduledStart() && ScenarioWorldState.nowMillis(level) < scheduleContext.scheduledTaskStartTimeMillis()) {
            return false;
        }

        List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = ScenarioTrainInterlocking.buildAuthorityPlans(level, consistId, plannedRoute);
        if (authorityPlans.isEmpty()) {
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, null);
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

        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, null);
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

        ScenarioTrainAiRouting.cleanupInactiveRoutes(level);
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
                stop(level, consistId, true);
                continue;
            }

            int requestedTargetIndex = ScenarioTrainAiRouting.normalizeRequestedTargetIndex(routeTargets, driverState.loopRoute(), driverRuntime.globalTargetIndex());
            int normalizedTargetIndex = ScenarioTrainAiRouting.normalizeTargetIndex(routeTargets, driverState.loopRoute(), requestedTargetIndex);
            if (normalizedTargetIndex < 0) {
                stop(level, consistId, true);
                continue;
            }

            AssignedTarget target = routeTargets.get(normalizedTargetIndex);
            ScenarioTrainScheduling.ScheduleContext scheduleContext = ScenarioTrainAiRouting.resolveScheduleContext(level, consistId, routeTargets, normalizedTargetIndex, driverRuntime, null, driverState.loopRoute());
            if (driverRuntime.scheduledTargetArrivalTimeMillis() > 0L && target != null && target.isPlatform() && target.scheduledStart() && scheduleContext.scheduledTaskStartTimeMillis() > 0L && ScenarioWorldState.nowMillis(level) < scheduleContext.scheduledTaskStartTimeMillis()) {
                ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, driverRuntime.useRearAnchor(), searchCenter, normalizedTargetIndex, driverRuntime.leadTrainId(), scheduleContext, null);
                continue;
            }

            PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, searchCenter, consistId, driverRuntime.useRearAnchor(), target);
            if (plannedRoute == null) {
                continue;
            }

            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, plannedRoute);
            if (target.scheduledStart() && ScenarioWorldState.nowMillis(level) < scheduleContext.scheduledTaskStartTimeMillis()) {
                continue;
            }

            List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = ScenarioTrainInterlocking.buildAuthorityPlans(level, consistId, plannedRoute);
            if (authorityPlans.isEmpty()) {
                continue;
            }

            driverRuntimes.put(consistId, driverRegistry.state(consistId).runtime());
            targetIndexes.put(consistId, normalizedTargetIndex);
            plannedRoutes.put(consistId, plannedRoute);
            currentLocationKeys.put(consistId, ScenarioTrainAiRouting.currentLocationKey(level, plannedRoute.leadTrain));
            authorityPlansByConsist.put(consistId, authorityPlans);
        }

        for (Map.Entry<UUID, ScenarioTrainInterlocking.AuthorityPlan> entry : ScenarioTrainAiRouting.chooseAuthoritiesToGrant(level, waitingConsistIds, currentLocationKeys, authorityPlansByConsist).entrySet()) {
            UUID consistId = entry.getKey();
            ScenarioTrainAiPlanning.activateRoute(
                    level,
                    consistId,
                    driverRuntimes.get(consistId),
                    targetIndexes.get(consistId),
                    plannedRoutes.get(consistId),
                    entry.getValue(),
                    ScenarioTrainAiRouting.resolveScheduleContext(level, consistId, ScenarioTrainAiRuntime.enabledRouteTargets(level, consistId), targetIndexes.get(consistId), driverRuntimes.get(consistId), null, driverRegistry.state(consistId).loopRoute()),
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
        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, activeRoute.globalTargetIndex, activeRoute.leadTrainId, ScenarioTrainAiRuntime.scheduleContext(level, activeRoute, level.getGameTime()), null);
        dispatchWaiting(level);
    }

    public static boolean isRunning(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return false;
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return ScenarioTrainAiRuntime.routes(level).containsKey(consistId);
        }

        return ScenarioTrainAiRouting.activeRoute(serverLevel, consistId) != null;
    }

    public static void clearAllState() {
        ScenarioTrainAiRuntime.clear();
        ScenarioTrainInterlocking.clear();
        ScenarioPidsArrivalsService.clear();
    }

    static void stop(Level level, UUID consistId, boolean clearRuntime) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return;
        }

        ActiveRoute activeRoute = ScenarioTrainAiRuntime.routes(level).remove(consistId);
        if (activeRoute == null) {
            ScenarioTrainInterlocking.releaseAuthority(serverLevel, consistId);
            ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
            if (clearRuntime) {
                ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
            }
            ScenarioTrainAiRuntime.clearScriptState(serverLevel, consistId);
            if (clearRuntime && driverState.runtime() != null) {
                ScriptSync.broadcastTrain(serverLevel);
            }
            return;
        }

        ScenarioTrainInterlocking.releaseAuthority(serverLevel, consistId);

        Entity entity = serverLevel.getEntity(activeRoute.leadTrainId);
        if (entity instanceof TrainEntity leadTrain) {
            ScenarioTrainAiRuntime.applyImmediateNotch(leadTrain, 0);
            leadTrain.control().setDoorLeftTarget(false);
            leadTrain.control().setDoorRightTarget(false);
            TrainEntity pantographTrain = ScenarioTrainAiRouting.resolvePantographTrain(leadTrain);
            if (pantographTrain != null && pantographTrain.control().isPantographRaised()) {
                pantographTrain.control().togglePantograph();
            }
        }

        if (clearRuntime) {
            ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
        }
        ScenarioTrainAiRuntime.clearScriptState(serverLevel, consistId);
        ScriptSync.broadcastTrain(serverLevel);
        if (clearRuntime) {
            dispatchWaiting(serverLevel);
        }
    }

    static boolean prepareConsistForStart(TrainEntity leadTrain, int desiredReverser) {
        TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
        if (consist == null) {
            leadTrain.control().setDoorLeftTarget(false);
            leadTrain.control().setDoorRightTarget(false);
            ScenarioTrainAiRuntime.applyImmediateNotch(leadTrain, 0);
            if (leadTrain.control().getReverser() != 0 && !leadTrain.control().setReverser(0)) {
                return false;
            }

            if (leadTrain.control().getReverser() != desiredReverser && !leadTrain.control().setReverser(desiredReverser)) {
                return false;
            }

            return true;
        }

        boolean singleCarConsist = consist.cars().size() <= 1;
        for (TrainConsist.CarState car : consist.cars()) {
            TrainEntity train = car.train();
            train.control().setDoorLeftTarget(false);
            train.control().setDoorRightTarget(false);
            ScenarioTrainAiRuntime.applyImmediateNotch(train, 0);
        }

        for (TrainConsist.CarState car : consist.cars()) {
            TrainEntity train = car.train();
            if (train.getUUID().equals(leadTrain.getUUID())) {
                continue;
            }

            if (train.control().getReverser() != 0 && !train.control().setReverser(0)) {
                return false;
            }
        }

        if (!singleCarConsist && leadTrain.control().getReverser() != 0 && leadTrain.control().getReverser() != desiredReverser && !leadTrain.control().setReverser(0)) {
            return false;
        }

        if (leadTrain.control().getReverser() != desiredReverser && !leadTrain.control().setReverser(desiredReverser)) {
            return false;
        }

        return true;
    }

    public static void tick(TrainEntity train) {
        ScenarioTrainAiDriving.tick(train);
    }

    static RouteProgressSnapshot routeProgress(ServerLevel level, UUID consistId) {
        return ScenarioTrainAiRuntime.routeProgress(level, consistId);
    }

    static record RouteProgressSnapshot(UUID leadTrainId, int globalTargetIndex, int platformMarkerId, double remainingDistance, boolean dwelling, long dwellTicksRemaining) {
    }
}
