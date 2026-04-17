package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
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
        return start(level, searchCenter, consistId, null, 0, null);
    }

    static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex) {
        return start(level, searchCenter, consistId, preferredRearAnchor, globalTargetIndex, null);
    }

    private static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex, ScenarioTrainDriverRegistry.DriverRuntime restoredRuntime) {
        if (level == null || searchCenter == null || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        if (!driverState.enabled()) {
            stop(level, consistId);
            return false;
        }

        List<PlatformMarker> routeMarkers = ScenarioTrainAiRuntime.enabledRouteMarkers(level, consistId);
        if (routeMarkers.isEmpty()) {
            stop(level, consistId);
            return false;
        }

        int normalizedTargetIndex = normalizeTargetIndex(routeMarkers, driverState.loopRoute(), globalTargetIndex);
        if (normalizedTargetIndex < 0) {
            stop(level, consistId);
            return false;
        }

        PlatformMarker targetMarker = routeMarkers.get(normalizedTargetIndex);
        PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, searchCenter, consistId, preferredRearAnchor, targetMarker);
        if (plannedRoute == null) {
            UUID leadTrainId = restoredRuntime != null ? restoredRuntime.leadTrainId() : findLeadTrainId(level, consistId);
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, preferredRearAnchor, searchCenter, normalizedTargetIndex, leadTrainId);
            return false;
        }

        List<ScenarioTrainInterlocking.AuthorityPlan> authorityPlans = ScenarioTrainInterlocking.buildAuthorityPlans(level, consistId, plannedRoute);
        if (authorityPlans.isEmpty()) {
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID());
            return false;
        }

        for (ScenarioTrainInterlocking.AuthorityPlan authorityPlan : authorityPlans) {
            if (!ScenarioTrainInterlocking.canGrantAuthority(level, authorityPlan, consistId)) {
                continue;
            }

            if (ScenarioTrainAiPlanning.activateRoute(level, consistId, restoredRuntime, normalizedTargetIndex, plannedRoute, authorityPlan)) {
                return true;
            }
        }

        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, normalizedTargetIndex, plannedRoute.leadTrain.getUUID());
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

        if (!start(level, driverRuntime.searchCenter(), consistId, driverRuntime.useRearAnchor(), driverRuntime.globalTargetIndex(), driverRuntime)) {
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

            List<PlatformMarker> routeMarkers = ScenarioTrainAiRuntime.enabledRouteMarkers(level, consistId);
            if (routeMarkers.isEmpty()) {
                stop(level, consistId);
                continue;
            }

            int normalizedTargetIndex = normalizeTargetIndex(routeMarkers, driverState.loopRoute(), driverRuntime.globalTargetIndex());
            if (normalizedTargetIndex < 0) {
                stop(level, consistId);
                continue;
            }

            PlannedRoute plannedRoute = ScenarioTrainAiPlanning.findBestRoute(level, driverRuntime.searchCenter(), consistId, driverRuntime.useRearAnchor(), routeMarkers.get(normalizedTargetIndex));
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
            ScenarioTrainAiPlanning.activateRoute(level, consistId, driverRuntimes.get(consistId), targetIndexes.get(consistId), plannedRoutes.get(consistId), entry.getValue());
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
        ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, activeRoute.useRearAnchor, activeRoute.searchCenter, activeRoute.globalTargetIndex, activeRoute.leadTrainId);
        dispatchWaiting(level);
    }

    public static boolean isRunning(Level level, UUID consistId) {
        return level != null && consistId != null && ScenarioTrainAiRuntime.routes(level).containsKey(consistId);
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
            if (!(entity instanceof TrainEntity train) || !ScenarioTrainDriverRegistry.get(level).state(entry.getKey()).enabled()) {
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

    private static int normalizeTargetIndex(List<PlatformMarker> routeMarkers, boolean loopRoute, int globalTargetIndex) {
        if (routeMarkers == null || routeMarkers.isEmpty()) {
            return -1;
        }

        boolean wrappedToRouteStart = false;
        if (globalTargetIndex >= routeMarkers.size()) {
            if (!loopRoute) {
                return -1;
            }

            globalTargetIndex = 0;
            wrappedToRouteStart = true;
        }

        for (int checkedMarkers = 0; checkedMarkers < routeMarkers.size(); checkedMarkers++) {
            PlatformMarker targetMarker = routeMarkers.get(globalTargetIndex);
            int targetMarkerId = targetMarker.markerId();
            boolean duplicatePrevious = globalTargetIndex > 0 && routeMarkers.get(globalTargetIndex - 1).markerId() == targetMarkerId;
            boolean duplicateWrappedEnd = wrappedToRouteStart && loopRoute && routeMarkers.size() > 1 && routeMarkers.get(routeMarkers.size() - 1).markerId() == targetMarkerId;
            if (!duplicatePrevious && !duplicateWrappedEnd) {
                return globalTargetIndex;
            }

            globalTargetIndex++;
            wrappedToRouteStart = false;
            if (globalTargetIndex >= routeMarkers.size()) {
                if (!loopRoute) {
                    return -1;
                }

                globalTargetIndex = 0;
            }
        }

        return -1;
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
