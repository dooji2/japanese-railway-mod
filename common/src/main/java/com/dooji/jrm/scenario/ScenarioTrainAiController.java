package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainAiController {
    private static final double trainSearchRadius = 256.0;
    private static final long controlStepTicks = 10L;
    private static final long platformDoorDelayTicks = 20L;
    private static final double platformStopMargin = 1.0;
    private static final double stopSnapDistance = 0.35;
    private static final double stationArrivalSpeedMs = 0.18;
    private static final double junctionSwitchRadius = 12.0;
    private static final double junctionPassedMargin = 2.0;
    private static final double junctionResetRadius = 6.0;
    private static final double unlimitedCruiseSpeedKmh = 30.0;
    private static final double cautionSignalSpeedKmh = 25.0;
    private static final double signalControlMarginM = 2.0;

    private static final Map<ResourceKey<Level>, Map<UUID, ActiveRoute>> activeRoutesByDimension = new HashMap<>();

    private ScenarioTrainAiController() {
    }

    public static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId) {
        return start(level, searchCenter, consistId, null, 0);
    }

    private static boolean start(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, int globalTargetIndex) {
        if (level == null || searchCenter == null || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        if (!driverState.enabled()) {
            stop(level, consistId);
            return false;
        }

        List<PlatformMarker> routeMarkers = enabledRouteMarkers(level, consistId);
        if (routeMarkers.isEmpty()) {
            stop(level, consistId);
            return false;
        }

        boolean loopRoute = driverState.loopRoute();
        boolean wrappedToRouteStart = false;
        if (globalTargetIndex >= routeMarkers.size()) {
            if (loopRoute) {
                globalTargetIndex = 0;
                wrappedToRouteStart = true;
            } else {
                stop(level, consistId);
                return false;
            }
        }

        PlatformMarker targetMarker = routeMarkers.get(globalTargetIndex);
        int targetMarkerId = targetMarker.markerId();
        if ((globalTargetIndex > 0 && routeMarkers.get(globalTargetIndex - 1).markerId() == targetMarkerId) || (wrappedToRouteStart && loopRoute && routeMarkers.size() > 1 && routeMarkers.get(routeMarkers.size() - 1).markerId() == targetMarkerId)) {
            return start(level, searchCenter, consistId, preferredRearAnchor, globalTargetIndex + 1);
        }

        PlannedRoute bestRoute = null;
        double bestRouteScore = Double.POSITIVE_INFINITY;
        PlannedRoute preferredRoute = null;
        double preferredRouteScore = Double.POSITIVE_INFINITY;
        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, new AABB(searchCenter.x - trainSearchRadius, searchCenter.y - trainSearchRadius, searchCenter.z - trainSearchRadius, searchCenter.x + trainSearchRadius, searchCenter.y + trainSearchRadius, searchCenter.z + trainSearchRadius))) {
            if (!consistId.equals(TrainConsistManager.getConsistId(train))) {
                continue;
            }

            TrainConsist consist = TrainConsistManager.getConsist(train);
            boolean allowFrontAnchor = consist == null || consist.isCouplerAvailable(train, TrainCouplerEnd.FRONT);
            boolean allowRearAnchor = consist == null || consist.isCouplerAvailable(train, TrainCouplerEnd.REAR);

            RailAnchor frontAnchor = allowFrontAnchor ? bogieAnchor(level, train.getFrontBogieEntityId()) : null;
            if (frontAnchor != null) {
                PlannedRoute plannedRoute = buildRoute(train, false, frontAnchor, targetMarker, level);
                double routeScore = Double.POSITIVE_INFINITY;
                if (plannedRoute != null) {
                    routeScore = plannedRoute.totalLength;
                    int desiredDriveSign = routeDepartureDriveSign(plannedRoute);
                    int cabForwardDriveSign = plannedRoute.useRearAnchor ? -plannedRoute.leadTrain.getForwardSign() : plannedRoute.leadTrain.getForwardSign();
                    if (desiredDriveSign != 0 && desiredDriveSign != cabForwardDriveSign) {
                        routeScore += 1000000.0;
                    }
                }

                if (plannedRoute != null && preferredRearAnchor != null && !preferredRearAnchor.booleanValue() && routeScore < preferredRouteScore) {
                    preferredRoute = plannedRoute;
                    preferredRouteScore = routeScore;
                }

                if (plannedRoute != null && routeScore < bestRouteScore) {
                    bestRoute = plannedRoute;
                    bestRouteScore = routeScore;
                }
            }

            RailAnchor rearAnchor = allowRearAnchor ? bogieAnchor(level, train.getRearBogieEntityId()) : null;
            if (rearAnchor != null) {
                PlannedRoute plannedRoute = buildRoute(train, true, rearAnchor, targetMarker, level);
                double routeScore = Double.POSITIVE_INFINITY;
                if (plannedRoute != null) {
                    routeScore = plannedRoute.totalLength;
                    int desiredDriveSign = routeDepartureDriveSign(plannedRoute);
                    int cabForwardDriveSign = plannedRoute.useRearAnchor ? -plannedRoute.leadTrain.getForwardSign() : plannedRoute.leadTrain.getForwardSign();
                    if (desiredDriveSign != 0 && desiredDriveSign != cabForwardDriveSign) {
                        routeScore += 1000000.0;
                    }
                }

                if (plannedRoute != null && preferredRearAnchor != null && preferredRearAnchor.booleanValue() && routeScore < preferredRouteScore) {
                    preferredRoute = plannedRoute;
                    preferredRouteScore = routeScore;
                }

                if (plannedRoute != null && routeScore < bestRouteScore) {
                    bestRoute = plannedRoute;
                    bestRouteScore = routeScore;
                }
            }
        }

        if (preferredRoute != null) {
            bestRoute = preferredRoute;
        }

        if (bestRoute == null) {
            stop(level, consistId);
            return false;
        }

        if (TrainConsistManager.hasConsist(bestRoute.leadTrain)) {
            TrainConsistManager.setLead(bestRoute.leadTrain);
        }

        int desiredReverser = bestRoute.useRearAnchor ? -1 : 1;
        int desiredDriveSign = routeDepartureDriveSign(bestRoute);
        if (desiredDriveSign != 0) {
            int routeReverser = desiredDriveSign * bestRoute.leadTrain.getForwardSign();
            desiredReverser = routeReverser >= 0 ? 1 : -1;
        }

        if (!prepareConsistForStart(bestRoute.leadTrain, desiredReverser)) {
            stop(level, consistId);
            return false;
        }

        ActiveRoute activeRoute = new ActiveRoute(bestRoute);
        activeRoute.globalTargetIndex = globalTargetIndex;
        applyImmediateNotch(bestRoute.leadTrain, 0);
        ActiveRoute previousRoute = routes(level).put(consistId, activeRoute);
        clearActiveJunctionOverrides(level, previousRoute);
        saveRuntime(level, consistId, activeRoute, level.getGameTime());
        return true;
    }

    public static boolean resume(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        if (driverRuntime == null) {
            return false;
        }

        if (!start(level, driverRuntime.searchCenter(), consistId, driverRuntime.useRearAnchor(), driverRuntime.globalTargetIndex())) {
            return false;
        }

        ActiveRoute activeRoute = routes(level).get(consistId);
        if (activeRoute == null) {
            return false;
        }

        if (driverRuntime.dwellTicksRemaining() > 0L) {
            activeRoute.nextStopIndex = 1;
            activeRoute.dwellUntilTick = level.getGameTime();
            activeRoute.doorsOpenTick = level.getGameTime();
            activeRoute.doorsCloseTick = level.getGameTime() + driverRuntime.dwellTicksRemaining();
            activeRoute.departAfterCloseTick = 0L;
        } else {
            activeRoute.dwellUntilTick = 0L;
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
            activeRoute.departAfterCloseTick = 0L;
        }
        activeRoute.searchCenter = driverRuntime.searchCenter();
        saveRuntime(level, consistId, activeRoute, level.getGameTime());
        return true;
    }

    private static boolean prepareConsistForStart(TrainEntity leadTrain, int desiredReverser) {
        TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
        if (consist == null) {
            leadTrain.setDoorLeftTarget(false);
            leadTrain.setDoorRightTarget(false);
            applyImmediateNotch(leadTrain, 0);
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
            applyImmediateNotch(train, 0);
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

    public static void refresh(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ActiveRoute activeRoute = routes(level).get(consistId);
        if (activeRoute == null) {
            ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
            ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
            clearScriptState(level, consistId);
            if (driverState.runtime() != null) {
                ScriptSync.broadcastTrain(level);
            }
            return;
        }

        start(level, activeRoute.searchCenter, consistId, activeRoute.useRearAnchor, activeRoute.globalTargetIndex);
    }

    public static boolean isRunning(Level level, UUID consistId) {
        return level != null && consistId != null && routes(level).containsKey(consistId);
    }

    public static void stop(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return;
        }

        ActiveRoute activeRoute = routes(level).remove(consistId);
        if (activeRoute == null) {
            return;
        }

        clearActiveJunctionOverrides(serverLevel, activeRoute);

        TrainEntity leadTrain = null;
        Entity entity = serverLevel.getEntity(activeRoute.leadTrainId);
        if (entity instanceof TrainEntity train) {
            leadTrain = train;
        }

        if (leadTrain != null) {
            applyImmediateNotch(leadTrain, 0);
            leadTrain.setDoorLeftTarget(false);
            leadTrain.setDoorRightTarget(false);
            TrainEntity pantographTrain = resolvePantographTrain(leadTrain);
            if (pantographTrain != null && pantographTrain.isPantographRaised()) {
                pantographTrain.togglePantograph();
            }
        }

        ScenarioTrainDriverRegistry.get(level).clearRuntime(consistId);
        clearScriptState(serverLevel, consistId);
        ScriptSync.broadcastTrain(serverLevel);
    }

    public static void tick(TrainEntity train) {
        if (train == null || !(train.level() instanceof ServerLevel level)) {
            return;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (!ScenarioTrainDriverRegistry.get(level).state(consistId).enabled()) {
            stop(level, consistId);
            return;
        }

        ActiveRoute activeRoute = routes(level).get(consistId);
        if (activeRoute == null || !train.getUUID().equals(activeRoute.leadTrainId)) {
            return;
        }

        long gameTime = level.getGameTime();
        RailAnchor anchor = activeRoute.currentAnchor(train);
        if (anchor == null) {
            return;
        }

        updatePowerAndLights(train, level, activeRoute);
        handleSafetySystems(train);

        activeRoute.searchCenter = anchorPosition(anchor);
        double speedMs = Math.abs(train.getSpeed() * 20.0);
        activeRoute.lastProgress = resolveProgress(activeRoute, anchor, speedMs);
        updateJunctionOverrides(level, train, activeRoute);

        if (activeRoute.dwellUntilTick > 0L) {
            if (tickDwell(level, train, activeRoute, gameTime)) {
                saveRuntime(level, consistId, activeRoute, gameTime);
                return;
            }
        }

        if (activeRoute.nextStopIndex >= activeRoute.stops.size()) {
            int nextGlobalIndex = activeRoute.globalTargetIndex + 1;
            start(level, activeRoute.searchCenter, consistId, null, nextGlobalIndex);
            return;
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex);
        double remainingDistance = stopPlan.progress - activeRoute.lastProgress;
        speedMs = Math.abs(train.getSpeed() * 20.0);

        if (hasReachedStop(remainingDistance, speedMs)) {
            train.setSpeed(0.0);
            applyImmediateNotch(train, dwellHoldNotch(train));
            activeRoute.finalStopRecoveryActive = false;
            activeRoute.nextStopIndex++;
            train.setDoorLeftTarget(false);
            train.setDoorRightTarget(false);
            activeRoute.dwellUntilTick = gameTime;
            activeRoute.doorsOpenTick = gameTime + platformDoorDelayTicks;
            activeRoute.doorsCloseTick = activeRoute.doorsOpenTick + dwellTicks(markerById(level, stopPlan.markerId()));
            activeRoute.departAfterCloseTick = 0L;
            saveRuntime(level, consistId, activeRoute, gameTime);
            return;
        }

        train.setDoorLeftTarget(false);
        train.setDoorRightTarget(false);
        applyDrivingCommand(train, remainingDistance, activeRoute, gameTime);
        saveRuntime(level, consistId, activeRoute, gameTime);
    }

    static List<PlatformMarker> enabledRouteMarkers(ServerLevel level, UUID consistId) {
        List<ScenarioAssignedRouteStops.AssignedStop> assignedStops = ScenarioAssignedRouteStops.resolve(level, consistId);
        List<PlatformMarker> routeMarkers = new ArrayList<>();
        for (ScenarioAssignedRouteStops.AssignedStop assignedStop : assignedStops) {
            routeMarkers.add(assignedStop.platformMarker());
        }

        return routeMarkers;
    }

    private static int routeDepartureDriveSign(PlannedRoute plannedRoute) {
        if (plannedRoute == null || plannedRoute.leadTrain == null) {
            return 0;
        }

        TrainCouplerEnd operatingEnd = plannedRoute.useRearAnchor ? TrainCouplerEnd.REAR : TrainCouplerEnd.FRONT;
        if (plannedRoute.sections == null || plannedRoute.sections.isEmpty()) {
            return 0;
        }

        double lookaheadProgress = Math.min(plannedRoute.totalLength, Math.max(0.5, leadEndOffset(plannedRoute.leadTrain, plannedRoute.useRearAnchor) + 1.0));
        Vec3 lookaheadPoint = routePositionAtProgress(plannedRoute.sections, lookaheadProgress);
        if (lookaheadPoint == null) {
            return 0;
        }

        return plannedRoute.leadTrain.driveSignTowardPoint(operatingEnd, lookaheadPoint);
    }

    private static Vec3 routePositionAtProgress(List<RouteSection> sections, double routeProgress) {
        if (sections == null || sections.isEmpty()) {
            return null;
        }

        for (int sectionIndex = 0; sectionIndex < sections.size(); sectionIndex++) {
            RouteSection section = sections.get(sectionIndex);
            double sectionLength = Math.abs(section.endDistanceAlong() - section.startDistanceAlong());
            double sectionEnd = section.routeStart + sectionLength;
            if (routeProgress > sectionEnd && sectionIndex < sections.size() - 1) {
                continue;
            }

            double localProgress = Math.max(0.0, Math.min(sectionLength, routeProgress - section.routeStart));
            double sampleDistance = section.startDistanceAlong + Math.copySign(localProgress, section.endDistanceAlong() - section.startDistanceAlong());
            RailTrace railTrace = RailTrace.build(section.railSegment(), RailTrace.sampleCount(section.railSegment()));
            double clampedDistance = Math.max(0.0, Math.min(railTrace.length(), sampleDistance));
            return railTrace.sampleAtDistance(clampedDistance).position();
        }

        return null;
    }

    private static PlannedRoute buildRoute(TrainEntity leadTrain, boolean useRearAnchor, RailAnchor startAnchor, PlatformMarker targetMarker, Level level) {
        List<RouteSection> sections = new ArrayList<>();
        List<StopPlan> stops = new ArrayList<>();
        MarkerPathChoice markerPathChoice = chooseMarkerPath(level, startAnchor.railSegment(), startAnchor.distanceAlong(), targetMarker);
        if (markerPathChoice == null) {
            return null;
        }

        double stopDistanceAlongMarker = stopDistanceAlongMarker(markerPathChoice, leadTrain, useRearAnchor);
        double stopProgress = markerPathChoice.approachLength + stopDistanceAlongMarker;
        double totalLength = 0.0;

        for (PathSection pathSection : markerPathChoice.sections) {
            double nextLength = totalLength + Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            sections.add(new RouteSection(pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), totalLength));
            totalLength = nextLength;
        }

        stops.add(new StopPlan(targetMarker.markerId(), stopProgress));

        List<RouteSection> routeSections = List.copyOf(sections);
        return new PlannedRoute(leadTrain, useRearAnchor, routeSections, List.copyOf(stops), buildJunctionPlans(level, routeSections), totalLength, anchorPosition(startAnchor));
    }

    private static MarkerPathChoice chooseMarkerPath(Level level, RailSegment startSegment, double startDistance, PlatformMarker platformMarker) {
        List<MarkerPathChoice> pathChoices = buildMarkerPathChoices(level, startSegment, startDistance, platformMarker);
        if (pathChoices.isEmpty()) {
            return null;
        }

        MarkerPathChoice bestChoice = pathChoices.get(0);
        double bestScore = bestChoice.totalLength();
        for (int choiceIndex = 1; choiceIndex < pathChoices.size(); choiceIndex++) {
            MarkerPathChoice pathChoice = pathChoices.get(choiceIndex);
            double score = pathChoice.totalLength();
            if (score < bestScore) {
                bestScore = score;
                bestChoice = pathChoice;
            }
        }

        return bestChoice;
    }

    private static List<MarkerPathChoice> buildMarkerPathChoices(Level level, RailSegment startSegment, double startDistance, PlatformMarker platformMarker) {
        List<MarkerPathChoice> inMarkerChoices = buildInMarkerPathChoices(startSegment, startDistance, platformMarker);
        if (!inMarkerChoices.isEmpty()) {
            return inMarkerChoices;
        }

        List<PathSection> sectionsToStart = ScenarioRailPathing.buildPathSections(level, startSegment, startDistance, platformMarker.startPoint().railSegment(), platformMarker.startPoint().distanceAlong());
        if (sectionsToStart.isEmpty() && !RailGraph.sameSegment(startSegment, platformMarker.startPoint().railSegment())) {
            sectionsToStart = null;
        }

        List<PathSection> sectionsToEnd = ScenarioRailPathing.buildPathSections(level, startSegment, startDistance, platformMarker.endPoint().railSegment(), platformMarker.endPoint().distanceAlong());
        if (sectionsToEnd.isEmpty() && !RailGraph.sameSegment(startSegment, platformMarker.endPoint().railSegment())) {
            sectionsToEnd = null;
        }

        double markerLength = ScenarioRailPathing.sectionsLength(platformMarker.pathSections());
        List<MarkerPathChoice> pathChoices = new ArrayList<>(2);
        if (sectionsToStart != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToStart);
            sections.addAll(platformMarker.pathSections());
            pathChoices.add(new MarkerPathChoice(platformMarker.endPoint(), List.copyOf(sections), ScenarioRailPathing.sectionsLength(sectionsToStart), markerLength, ScenarioRailPathing.sectionsLength(sections), true));
        }

        if (sectionsToEnd != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToEnd);
            for (int sectionIndex = platformMarker.pathSections().size() - 1; sectionIndex >= 0; sectionIndex--) {
                PathSection pathSection = platformMarker.pathSections().get(sectionIndex);
                sections.add(new PathSection(pathSection.railSegment(), pathSection.endDistanceAlong(), pathSection.startDistanceAlong()));
            }

            pathChoices.add(new MarkerPathChoice(platformMarker.startPoint(), List.copyOf(sections), ScenarioRailPathing.sectionsLength(sectionsToEnd), markerLength, ScenarioRailPathing.sectionsLength(sections), false));
        }

        return pathChoices;
    }

    private static List<MarkerPathChoice> buildInMarkerPathChoices(RailSegment startSegment, double startDistance, PlatformMarker platformMarker) {
        List<PathSection> markerSections = platformMarker.pathSections();
        if (markerSections.isEmpty()) {
            return List.of();
        }

        int containingSectionIndex = -1;
        for (int sectionIndex = 0; sectionIndex < markerSections.size(); sectionIndex++) {
            PathSection section = markerSections.get(sectionIndex);
            if (!RailGraph.sameSegment(startSegment, section.railSegment())) {
                continue;
            }

            double minDistance = Math.min(section.startDistanceAlong(), section.endDistanceAlong()) - 1.0e-6;
            double maxDistance = Math.max(section.startDistanceAlong(), section.endDistanceAlong()) + 1.0e-6;
            if (startDistance >= minDistance && startDistance <= maxDistance) {
                containingSectionIndex = sectionIndex;
                break;
            }
        }

        if (containingSectionIndex < 0) {
            return List.of();
        }

        List<MarkerPathChoice> pathChoices = new ArrayList<>(2);

        List<PathSection> forwardSections = new ArrayList<>();
        PathSection containingSection = markerSections.get(containingSectionIndex);
        if (Math.abs(startDistance - containingSection.endDistanceAlong()) > 1.0e-6) {
            forwardSections.add(new PathSection(containingSection.railSegment(), startDistance, containingSection.endDistanceAlong()));
        }

        for (int sectionIndex = containingSectionIndex + 1; sectionIndex < markerSections.size(); sectionIndex++) {
            forwardSections.add(markerSections.get(sectionIndex));
        }

        double forwardLength = ScenarioRailPathing.sectionsLength(forwardSections);
        if (forwardLength > 1.0e-6) {
            pathChoices.add(new MarkerPathChoice(platformMarker.endPoint(), List.copyOf(forwardSections), 0.0, forwardLength, forwardLength, true));
        }

        List<PathSection> backwardSections = new ArrayList<>();
        if (Math.abs(startDistance - containingSection.startDistanceAlong()) > 1.0e-6) {
            backwardSections.add(new PathSection(containingSection.railSegment(), startDistance, containingSection.startDistanceAlong()));
        }

        for (int sectionIndex = containingSectionIndex - 1; sectionIndex >= 0; sectionIndex--) {
            PathSection pathSection = markerSections.get(sectionIndex);
            backwardSections.add(new PathSection(pathSection.railSegment(), pathSection.endDistanceAlong(), pathSection.startDistanceAlong()));
        }

        double backwardLength = ScenarioRailPathing.sectionsLength(backwardSections);
        if (backwardLength > 1.0e-6) {
            pathChoices.add(new MarkerPathChoice(platformMarker.startPoint(), List.copyOf(backwardSections), 0.0, backwardLength, backwardLength, false));
        }

        return pathChoices;
    }

    private static double stopDistanceAlongMarker(MarkerPathChoice markerPathChoice, TrainEntity leadTrain, boolean useRearAnchor) {
        double leadOffset = leadEndOffset(leadTrain, useRearAnchor);
        return Math.max(0.0, markerPathChoice.markerLength - leadOffset - platformStopMargin);
    }

    private static TrainBogieEntity bogieEntity(Level level, int bogieEntityId) {
        if (level == null || bogieEntityId == -1) {
            return null;
        }

        Entity entity = level.getEntity(bogieEntityId);
        if (entity instanceof TrainBogieEntity bogie) {
            return bogie;
        }

        return null;
    }

    public static RailAnchor bogieAnchor(Level level, int bogieEntityId) {
        TrainBogieEntity bogie = bogieEntity(level, bogieEntityId);
        return bogie != null ? bogie.getAnchor() : null;
    }

    private static double resolveProgress(ActiveRoute activeRoute, RailAnchor anchor, double speedMs) {
        double maxAdvance = Math.max(2.0, speedMs * 0.75 + 1.5);
        double minAllowedProgress = Math.max(0.0, activeRoute.lastProgress - 1.0);
        double maxAllowedProgress = activeRoute.lastProgress + maxAdvance;

        ProgressResolution localResolution = resolveProgressInRange(activeRoute, anchor, minAllowedProgress, maxAllowedProgress, Math.max(0, activeRoute.currentSectionIndex - 1), Math.min(activeRoute.sections.size() - 1, activeRoute.currentSectionIndex + 2));
        if (localResolution != null) {
            activeRoute.currentSectionIndex = localResolution.sectionIndex();
            return localResolution.progress();
        }

        double maxTargetProgress = activeRoute.nextStopIndex >= 0 && activeRoute.nextStopIndex < activeRoute.stops.size() ? activeRoute.stops.get(activeRoute.nextStopIndex).progress() : activeRoute.totalLength;
        ProgressResolution globalResolution = resolveProgressInRange(activeRoute, anchor, minAllowedProgress, maxTargetProgress + 2.0, 0, activeRoute.sections.size() - 1);
        if (globalResolution != null) {
            activeRoute.currentSectionIndex = globalResolution.sectionIndex();
            return globalResolution.progress();
        }

        return activeRoute.lastProgress;
    }

    private static void updateJunctionOverrides(ServerLevel level, TrainEntity train, ActiveRoute activeRoute) {
        if (activeRoute == null || activeRoute.junctions.isEmpty()) {
            return;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        double releaseProgress = activeRoute.lastProgress - consistLength(train) - junctionResetRadius;
        for (int junctionIndex = activeRoute.activeJunctions.size() - 1; junctionIndex >= 0; junctionIndex--) {
            ActiveJunction activeJunction = activeRoute.activeJunctions.get(junctionIndex);
            if (releaseProgress < activeJunction.progress) {
                continue;
            }

            railNetworkRegistry.clearJunctionOverride(level, activeJunction.nodePos);
            activeRoute.activeJunctions.remove(junctionIndex);
        }

        while (activeRoute.nextJunctionIndex < activeRoute.junctions.size()) {
            JunctionPlan junctionPlan = activeRoute.junctions.get(activeRoute.nextJunctionIndex);
            if (activeRoute.lastProgress > junctionPlan.progress + junctionPassedMargin) {
                activeRoute.nextJunctionIndex++;
                continue;
            }

            if (junctionPlan.progress - activeRoute.lastProgress > junctionSwitchRadius) {
                return;
            }

            if (hasActiveJunction(activeRoute, junctionPlan.nodePos)) {
                activeRoute.nextJunctionIndex++;
                continue;
            }

            RailNetworkRegistry.JunctionState junctionState = railNetworkRegistry.junctionState(level, junctionPlan.nodePos);
            if (junctionState == null) {
                activeRoute.nextJunctionIndex++;
                continue;
            }

            if (junctionState.divergingSelected() != junctionPlan.divergingSelected) {
                railNetworkRegistry.setJunctionOverride(level, junctionPlan.nodePos, junctionPlan.divergingSelected);
                activeRoute.activeJunctions.add(new ActiveJunction(junctionPlan.nodePos, junctionPlan.progress));
                activeRoute.nextJunctionIndex++;
                continue;
            }

            return;
        }
    }

    private static boolean hasActiveJunction(ActiveRoute activeRoute, BlockPos nodePos) {
        for (ActiveJunction activeJunction : activeRoute.activeJunctions) {
            if (activeJunction.nodePos.equals(nodePos)) {
                return true;
            }
        }

        return false;
    }

    private static void clearActiveJunctionOverrides(ServerLevel level, ActiveRoute activeRoute) {
        if (level == null || activeRoute == null || activeRoute.activeJunctions.isEmpty()) {
            return;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        for (ActiveJunction activeJunction : activeRoute.activeJunctions) {
            railNetworkRegistry.clearJunctionOverride(level, activeJunction.nodePos);
        }

        activeRoute.activeJunctions.clear();
    }

    private static double consistLength(TrainEntity train) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist != null) {
            return Math.max(train.getDefinition().bodyLength(), consist.totalLengthMeters());
        }

        return train.getDefinition().bodyLength();
    }

    private static List<JunctionPlan> buildJunctionPlans(Level level, List<RouteSection> sections) {
        if (sections.size() < 2) {
            return List.of();
        }

        List<JunctionPlan> junctions = new ArrayList<>();
        for (int sectionIndex = 0; sectionIndex + 1 < sections.size(); sectionIndex++) {
            RouteSection currentSection = sections.get(sectionIndex);
            RouteSection nextSection = sections.get(sectionIndex + 1);
            if (RailGraph.sameSegment(currentSection.railSegment, nextSection.railSegment)) {
                continue;
            }

            boolean movingTowardSegmentEnd = currentSection.endDistanceAlong >= currentSection.startDistanceAlong;
            BlockPos junctionPos = movingTowardSegmentEnd ? currentSection.railSegment.endPos() : currentSection.railSegment.startPos();
            if (junctionPos == null) {
                continue;
            }

            RailTrace railTrace = RailTrace.build(currentSection.railSegment, RailTrace.sampleCount(currentSection.railSegment));
            double currentLength = railTrace.length();
            Vec3 exitTangent = railTrace.sampleAtDistance(movingTowardSegmentEnd ? currentLength : 0.0).tangent();
            if (!movingTowardSegmentEnd) {
                exitTangent = exitTangent.scale(-1.0);
            }

            BlockPos junctionAnchor = RailGraph.junctionAnchor(level, junctionPos, exitTangent);
            Boolean divergingSelected = RailGraph.junctionSelectionForTransition(level, junctionPos, exitTangent, currentSection.railSegment, nextSection.railSegment);
            if (divergingSelected == null) {
                continue;
            }

            JunctionPlan junctionPlan = new JunctionPlan(junctionAnchor, nextSection.routeStart, divergingSelected.booleanValue());
            if (!junctions.isEmpty() && junctions.get(junctions.size() - 1).matches(junctionPlan)) {
                continue;
            }

            junctions.add(junctionPlan);
        }

        return List.copyOf(junctions);
    }

    private static ProgressResolution resolveProgressInRange(ActiveRoute activeRoute, RailAnchor anchor, double minAllowedProgress, double maxAllowedProgress, int minSectionIndex, int maxSectionIndex) {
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
        StopApproachPlan stopApproachPlan = buildStopApproachPlan(train, remainingDistance, activeRoute, speedMs);
        double targetSpeedMs = stopApproachPlan.targetSpeedMs();
        double speedError = targetSpeedMs - speedMs;
        int currentNotch = train.getThrottleNotch();
        int targetNotch;
        boolean approachPhase = remainingDistance <= Math.max(12.0, stopApproachPlan.serviceBrakeDistanceM() + 4.0);
        boolean lostCause = remainingDistance < -1.5 || (remainingDistance < 8.0 && speedMs > 3.0) || (speedMs > 8.0 && stopApproachPlan.requiredDecelMs2() > stopApproachPlan.emergencyDecelMs2() * 1.35);
        boolean shouldStartFinalStopRecovery = remainingDistance > stopSnapDistance && remainingDistance <= 1.6 && speedMs <= 0.35;

        if (!approachPhase || remainingDistance <= stopSnapDistance || remainingDistance > 2.0 || remainingDistance <= 0.0) {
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

    private static StopApproachPlan buildStopApproachPlan(TrainEntity train, double remainingDistance, ActiveRoute activeRoute, double speedMs) {
        double serviceDecelMs2 = Math.max(0.0, train.getDefinition().serviceBrakeDecelKmhPerSec() / 3.6);
        double emergencyDecelMs2 = Math.max(serviceDecelMs2, Math.max(0.0, train.getDefinition().emergencyBrakeDecelKmhPerSec() / 3.6));
        double planningServiceDecelMs2 = Math.max(0.25, serviceDecelMs2 * 0.75);
        double stationServiceTargetMs = stationTargetSpeedMs(remainingDistance, planningServiceDecelMs2);
        double safetyTargetMs = safetyTargetSpeedMs(train);
        double signalServiceTargetMs = signalTargetSpeedMs(train, serviceDecelMs2, activeRoute);
        double targetSpeedMs = Math.min(stationServiceTargetMs, Math.min(safetyTargetMs, signalServiceTargetMs));
        double requiredDistance = Math.max(0.05, remainingDistance - stopSnapDistance);
        double requiredDecelMs2 = speedMs <= 1.0e-4 ? 0.0 : (speedMs * speedMs) / (2.0 * requiredDistance);
        return new StopApproachPlan(Math.max(0.0, targetSpeedMs), serviceDecelMs2, emergencyDecelMs2, requiredDecelMs2, brakingDistance(speedMs, serviceDecelMs2));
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

    private static double safetyTargetSpeedMs(TrainEntity train) {
        if (train == null) {
            return 0.0;
        }

        if (train.isAtsEmergencyActiveFlag() || train.getAtsStateValue() == TrainEntity.atsStateEmergency || train.getAtsStateValue() == TrainEntity.atsStatePEmergency) {
            return 0.0;
        }

        int currentLimitKmh = train.getCurrentSpeedLimit();
        double targetKmh = currentLimitKmh > 0 ? Math.max(0.0, currentLimitKmh - 1.5) : unlimitedCruiseSpeedKmh;
        targetKmh = Math.min(targetKmh, train.getDefinition().maxSpeedKmh());

        double servicePatternKmh = train.getAtsPServicePatternSpeedKmh();
        if (train.isAtsPPatternActiveFlag() && Double.isFinite(servicePatternKmh) && servicePatternKmh > 0.0) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, servicePatternKmh - 1.0));
        }

        double emergencyPatternKmh = train.getAtsPEmergencyPatternSpeedKmh();
        if (train.isAtsPPatternActiveFlag() && Double.isFinite(emergencyPatternKmh) && emergencyPatternKmh > 0.0) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, emergencyPatternKmh - 3.0));
        }

        if (train.isAtsServiceBrakeActiveFlag() || train.getAtsStateValue() == TrainEntity.atsStateWarning || train.getAtsStateValue() == TrainEntity.atsStatePWarning || train.getAtsStateValue() == TrainEntity.atsStatePService) {
            targetKmh = Math.min(targetKmh, Math.max(0.0, Math.abs(train.getSpeed() * 72.0) - 2.0));
        }

        return Math.max(0.0, targetKmh) / 3.6;
    }

    private static double signalTargetSpeedMs(TrainEntity train, double serviceDecelMs2, ActiveRoute activeRoute) {
        if (train == null || train.level() == null || activeRoute == null) {
            return Double.POSITIVE_INFINITY;
        }

        boolean junctionsChanged = false;
        if (train.level() instanceof ServerLevel serverLevel) {
            junctionsChanged = reservePlannedRouteJunctions(serverLevel, activeRoute);
        }

        TrainBogieEntity front = bogieEntity(train.level(), train.getFrontBogieEntityId());
        if (front == null) {
            return Double.POSITIVE_INFINITY;
        }

        RailAnchor frontAnchor = front.getAnchor();
        if (frontAnchor == null) {
            return Double.POSITIVE_INFINITY;
        }

        boolean increasingRawDistance = signalDirectionMatchesAts(train, frontAnchor);
        RailSegment railSegment = frontAnchor.railSegment();
        BlockPos segmentStart = railSegment.startPos();
        BlockPos segmentEnd = railSegment.endPos();
        double distanceAlong = frontAnchor.distanceAlong();
        boolean segmentMatches = activeRoute.signalSegmentStart != null && activeRoute.signalSegmentEnd != null && segmentStart.equals(activeRoute.signalSegmentStart) && segmentEnd.equals(activeRoute.signalSegmentEnd);
        boolean directionMatches = activeRoute.signalDirection == increasingRawDistance;
        boolean distanceMatches = Double.isFinite(activeRoute.signalDistanceAlong) && Math.abs(distanceAlong - activeRoute.signalDistanceAlong) < 1.0;

        RailSignalRegistry.SignalPathDistance nextSignal;
        if (!junctionsChanged && segmentMatches && directionMatches && distanceMatches) {
            if (activeRoute.nextSignalPos == null) {
                return Double.POSITIVE_INFINITY;
            }

            double distanceDelta = Math.abs(distanceAlong - activeRoute.signalDistanceAlong);
            activeRoute.nextSignalDistanceM = Math.max(0.0, activeRoute.nextSignalDistanceM - distanceDelta);
            activeRoute.signalDistanceAlong = distanceAlong;
            if (activeRoute.nextSignalDistanceM <= 0.0) {
                nextSignal = RailSignalRegistry.get(train.level()).findNextSignalPathDistance(train.level(), frontAnchor, increasingRawDistance);
                if (nextSignal == null) {
                    activeRoute.nextSignalPos = null;
                    activeRoute.nextSignalDistanceM = Double.POSITIVE_INFINITY;
                    return Double.POSITIVE_INFINITY;
                }

                activeRoute.nextSignalPos = nextSignal.signPos();
                activeRoute.nextSignalDistanceM = nextSignal.distanceMeters();
            } else {
                nextSignal = new RailSignalRegistry.SignalPathDistance(activeRoute.nextSignalPos, activeRoute.nextSignalDistanceM);
            }
        } else {
            nextSignal = RailSignalRegistry.get(train.level()).findNextSignalPathDistance(train.level(), frontAnchor, increasingRawDistance);
            activeRoute.signalSegmentStart = segmentStart;
            activeRoute.signalSegmentEnd = segmentEnd;
            activeRoute.signalDirection = increasingRawDistance;
            activeRoute.signalDistanceAlong = distanceAlong;
            if (nextSignal == null) {
                activeRoute.nextSignalPos = null;
                activeRoute.nextSignalDistanceM = Double.POSITIVE_INFINITY;
                return Double.POSITIVE_INFINITY;
            }

            activeRoute.nextSignalPos = nextSignal.signPos();
            activeRoute.nextSignalDistanceM = nextSignal.distanceMeters();
        }

        SignalAspect nextSignalAspect = RailSignalRegistry.get(train.level()).getAspect(train.level(), nextSignal.signPos());
        if (nextSignalAspect == SignalAspect.GREEN) {
            return Double.POSITIVE_INFINITY;
        }

        double targetAtSignalMs;
        if (nextSignalAspect == SignalAspect.RED) {
            targetAtSignalMs = 0.0;
        } else if (nextSignalAspect == SignalAspect.YELLOW) {
            targetAtSignalMs = cautionSignalSpeedKmh / 3.6;
        } else {
            return Double.POSITIVE_INFINITY;
        }

        double bufferedDistance = Math.max(0.0, nextSignal.distanceMeters() - signalControlMarginM);
        return Math.sqrt(targetAtSignalMs * targetAtSignalMs + 2.0 * serviceDecelMs2 * bufferedDistance);
    }

    private static boolean reservePlannedRouteJunctions(ServerLevel level, ActiveRoute activeRoute) {
        if (level == null || activeRoute == null || activeRoute.junctions.isEmpty()) {
            return false;
        }

        boolean changed = false;
        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        for (int junctionIndex = activeRoute.nextJunctionIndex; junctionIndex < activeRoute.junctions.size(); junctionIndex++) {
            JunctionPlan junctionPlan = activeRoute.junctions.get(junctionIndex);
            if (junctionPlan.progress < activeRoute.lastProgress - junctionResetRadius) {
                continue;
            }

            if (hasActiveJunction(activeRoute, junctionPlan.nodePos)) {
                continue;
            }

            railNetworkRegistry.setJunctionOverride(level, junctionPlan.nodePos, junctionPlan.divergingSelected);
            activeRoute.activeJunctions.add(new ActiveJunction(junctionPlan.nodePos, junctionPlan.progress));
            changed = true;
        }

        return changed;
    }

    private static boolean signalDirectionMatchesAts(TrainEntity train, RailAnchor railAnchor) {
        RailSegment railSegment = railAnchor.railSegment();
        double rawDistance = railAnchor.distanceAlong();
        boolean increasingRawDistance = train.getDriveSign() >= 0;
        boolean sameSegmentAsPrevious = train.isAtsPrevValid() && railSegment.startPos().equals(train.getAtsPrevSegment().startPos()) && railSegment.endPos().equals(train.getAtsPrevSegment().endPos());
        if (sameSegmentAsPrevious && Math.abs(rawDistance - train.getAtsPrevRawDistance()) > 1.0e-4) {
            increasingRawDistance = rawDistance >= train.getAtsPrevRawDistance();
        }

        return increasingRawDistance;
    }

    private static double brakingDistance(double speedMs, double decelMs2) {
        if (decelMs2 <= 1.0e-6) {
            return Double.POSITIVE_INFINITY;
        }

        return (speedMs * speedMs) / (2.0 * decelMs2);
    }

    private static boolean hasReachedStop(double remainingDistance, double speedMs) {
        return remainingDistance <= stopSnapDistance && speedMs <= stationArrivalSpeedMs;
    }

    private static int dwellHoldNotch(TrainEntity train) {
        return -Math.min(2, train.getMaxBrakeNotch());
    }

    private static boolean tickDwell(ServerLevel level, TrainEntity train, ActiveRoute activeRoute, long gameTime) {
        applyTargetNotch(train, dwellHoldNotch(train), activeRoute, gameTime);
        train.setSpeed(0.0);

        PlatformMarker platformMarker = currentDwellMarker(level, activeRoute);
        if (platformMarker == null) {
            activeRoute.dwellUntilTick = 0L;
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
            activeRoute.departAfterCloseTick = 0L;
            train.setDoorLeftTarget(false);
            train.setDoorRightTarget(false);
            return false;
        }

        if (activeRoute.departAfterCloseTick > 0L) {
            train.setDoorLeftTarget(false);
            train.setDoorRightTarget(false);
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
            train.setDoorLeftTarget(false);
            train.setDoorRightTarget(false);
            if (doorsFullyClosed(train)) {
                activeRoute.departAfterCloseTick = gameTime + platformDoorDelayTicks;
            }

            return true;
        }

        if (gameTime >= activeRoute.doorsOpenTick) {
            applyPlatformDoors(level, train, platformMarker);
            return true;
        }

        train.setDoorLeftTarget(false);
        train.setDoorRightTarget(false);
        return true;
    }

    private static void handleSafetySystems(TrainEntity train) {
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

    private static void updatePowerAndLights(TrainEntity train, ServerLevel level, ActiveRoute activeRoute) {
        TrainEntity pantographTrain = resolvePantographTrain(train);
        if (pantographTrain != null && !pantographTrain.isPantographRaised()) {
            pantographTrain.togglePantograph();
        }

        boolean lightsOn = shouldUseInteriorLights(train, level, activeRoute);
        if (train.areInteriorLightsOn() != lightsOn && train.isLinePowered()) {
            train.setInteriorLightsOn(lightsOn);
        }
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

    private static boolean doorsFullyClosed(TrainEntity train) {
        return !train.isDoorLeftTargetOpen() && !train.isDoorRightTargetOpen() && train.getDoorLeftProgress() <= 1.0e-3f && train.getDoorRightProgress() <= 1.0e-3f;
    }

    static PlatformMarker markerById(ServerLevel level, int markerId) {
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            if (platformMarker.markerId() == markerId) {
                return platformMarker;
            }
        }

        return null;
    }

    private static PlatformMarker currentDwellMarker(ServerLevel level, ActiveRoute activeRoute) {
        if (activeRoute == null || activeRoute.dwellUntilTick <= 0L || activeRoute.nextStopIndex <= 0 || activeRoute.nextStopIndex > activeRoute.stops.size()) {
            return null;
        }

        return markerById(level, activeRoute.stops.get(activeRoute.nextStopIndex - 1).markerId());
    }

    private static long dwellTicks(PlatformMarker platformMarker) {
        int dwellSeconds = platformMarker != null ? platformMarker.dwellSeconds() : ScenarioPlatformMarkerRegistry.defaultDwellSeconds();
        return Math.max(0, dwellSeconds) * 20L;
    }

    private static void applyPlatformDoors(ServerLevel level, TrainEntity train, PlatformMarker platformMarker) {
        TrainDoorSide doorSide = resolvePlatformDoorSide(level, train, platformMarker);
        train.setDoorLeftTarget(doorSide == TrainDoorSide.LEFT || doorSide == TrainDoorSide.BOTH);
        train.setDoorRightTarget(doorSide == TrainDoorSide.RIGHT || doorSide == TrainDoorSide.BOTH);
    }

    private static TrainDoorSide resolvePlatformDoorSide(ServerLevel level, TrainEntity train, PlatformMarker platformMarker) {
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
        int currentNotch = train.getThrottleNotch();
        if (currentNotch == clampedTarget) {
            activeRoute.lastTargetNotch = clampedTarget;
            return;
        }

        if (activeRoute.lastTargetNotch == clampedTarget && gameTime < activeRoute.nextControlTick) {
            return;
        }

        train.addThrottleNotch(Integer.compare(clampedTarget, currentNotch));
        activeRoute.lastTargetNotch = clampedTarget;
        activeRoute.nextControlTick = gameTime + controlStepTicks;
    }

    private static void applyImmediateNotch(TrainEntity train, int targetNotch) {
        int clampedTarget = Math.max(train.getEmergencyBrakeNotch(), Math.min(train.getMaxNotchForSounds(), targetNotch));
        int delta = clampedTarget - train.getThrottleNotch();
        if (delta != 0) {
            train.addThrottleNotch(delta);
        }
    }

    private static Vec3 anchorPosition(RailAnchor anchor) {
        RailTrace railTrace = RailTrace.build(anchor.railSegment(), RailTrace.sampleCount(anchor.railSegment()));
        return RailGeometry.sampleAtProgress(anchor.railSegment(), railTrace.progressAtDistance(anchor.distanceAlong()));
    }

    static RouteProgressSnapshot routeProgress(ServerLevel level, UUID consistId) {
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
            return new RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, platformMarkerId, 0.0, true, dwellTicksRemaining(activeRoute, gameTime));
        }

        if (activeRoute.nextStopIndex < 0 || activeRoute.nextStopIndex >= activeRoute.stops.size()) {
            return new RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, -1, Double.POSITIVE_INFINITY, false, 0L);
        }

        StopPlan stopPlan = activeRoute.stops.get(activeRoute.nextStopIndex);
        double remainingDistance = stopPlan.progress - activeRoute.lastProgress;
        return new RouteProgressSnapshot(activeRoute.leadTrainId, activeRoute.globalTargetIndex, stopPlan.markerId(), remainingDistance, false, 0L);
    }

    private static void saveRuntime(ServerLevel level, UUID consistId, ActiveRoute activeRoute, long gameTime) {
        if (level == null || consistId == null || activeRoute == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverRuntime previousRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        long dwellTicksRemaining = dwellTicksRemaining(activeRoute, gameTime);
        RouteProgressSnapshot routeProgress = routeProgress(level, consistId);
        boolean dwelling = routeProgress != null && routeProgress.dwelling();
        String platformDoorSide = "none";
        if (routeProgress != null && routeProgress.platformMarkerId() > 0) {
            PlatformMarker platformMarker = markerById(level, routeProgress.platformMarkerId());
            Entity leadEntity = level.getEntity(activeRoute.leadTrainId);
            if (leadEntity instanceof TrainEntity leadTrain) {
                platformDoorSide = resolvePlatformDoorSide(level, leadTrain, platformMarker).name().toLowerCase();
            }
        }
        
        double remainingDistance = routeProgress != null ? routeProgress.remainingDistance() : Double.POSITIVE_INFINITY;
        int occupiedPassengerSeatCount = occupiedPassengerSeatCount(level, activeRoute.leadTrainId);
        applyScriptState(level, consistId, remainingDistance, dwellTicksRemaining);

        ScenarioTrainDriverRegistry.DriverRuntime nextRuntime = new ScenarioTrainDriverRegistry.DriverRuntime(
                activeRoute.leadTrainId,
                activeRoute.useRearAnchor,
                activeRoute.searchCenter,
                activeRoute.globalTargetIndex,
                dwellTicksRemaining,
                dwelling,
                platformDoorSide,
                remainingDistance,
                occupiedPassengerSeatCount
        );
        ScenarioTrainDriverRegistry.get(level).setRuntime(consistId, nextRuntime);
        if (scriptRuntimeChanged(previousRuntime, nextRuntime)) {
            ScriptSync.broadcastTrain(level);
        }
    }

    static void clearScriptState(ServerLevel level, UUID consistId) {
        applyScriptState(level, consistId, Double.POSITIVE_INFINITY, 0L);
    }

    private static void applyScriptState(ServerLevel level, UUID consistId, double remainingDistance, long dwellTicksRemaining) {
        for (TrainEntity train : trainsInConsist(level, consistId)) {
            train.setScenarioRemainingDistance(remainingDistance);
            train.setScenarioDwellTicksRemaining((int) Math.max(0L, Math.min(Integer.MAX_VALUE, dwellTicksRemaining)));
        }
    }

    private static List<TrainEntity> trainsInConsist(ServerLevel level, UUID consistId) {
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

    private static boolean scriptRuntimeChanged(ScenarioTrainDriverRegistry.DriverRuntime previousRuntime, ScenarioTrainDriverRegistry.DriverRuntime nextRuntime) {
        if (previousRuntime == null || nextRuntime == null) {
            return previousRuntime != nextRuntime;
        }

        return previousRuntime.globalTargetIndex() != nextRuntime.globalTargetIndex()
                || previousRuntime.dwelling() != nextRuntime.dwelling()
                || previousRuntime.occupiedPassengerSeatCount() != nextRuntime.occupiedPassengerSeatCount()
                || !previousRuntime.platformDoorSide().equals(nextRuntime.platformDoorSide());
    }

    private static int occupiedPassengerSeatCount(ServerLevel level, UUID leadTrainId) {
        if (level == null || leadTrainId == null) {
            return 0;
        }

        Entity leadEntity = level.getEntity(leadTrainId);
        if (!(leadEntity instanceof TrainEntity leadTrain)) {
            return 0;
        }

        TrainConsist consist = TrainConsistManager.getConsist(leadTrain);
        if (consist == null) {
            return occupiedPassengerSeatCount(leadTrain);
        }

        int occupiedPassengerSeatCount = 0;
        for (TrainConsist.CarState car : consist.cars()) {
            occupiedPassengerSeatCount += occupiedPassengerSeatCount(car.train());
        }

        return occupiedPassengerSeatCount;
    }

    private static int occupiedPassengerSeatCount(TrainEntity train) {
        if (train == null || train.level() == null) {
            return 0;
        }

        double searchRange = Math.max(8.0, train.getDefinition().bodyLength() * 0.75);
        AABB aabb = train.getBoundingBox().inflate(searchRange);
        int occupiedPassengerSeatCount = 0;
        for (TrainSeatEntity seatEntity : train.level().getEntitiesOfClass(TrainSeatEntity.class, aabb)) {
            TrainEntity owner = seatEntity.getTrain();
            if (owner == null || !owner.getUUID().equals(train.getUUID())) {
                continue;
            }

            if (seatEntity.getSeatType().isDriver()) {
                continue;
            }

            if (!seatEntity.getPassengers().isEmpty()) {
                occupiedPassengerSeatCount++;
            }
        }

        return occupiedPassengerSeatCount;
    }

    private static long dwellTicksRemaining(ActiveRoute activeRoute, long gameTime) {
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

    private static double leadEndOffset(TrainEntity leadTrain, boolean useRearAnchor) {
        double halfBodyLength = leadTrain.getDefinition().bodyLength() * 0.5;
        double bogieOffsetFromCenter = useRearAnchor ? Math.abs(leadTrain.getDefinition().resolvedRearOffset()) : Math.abs(leadTrain.getDefinition().resolvedFrontOffset());
        return Math.max(0.0, halfBodyLength - bogieOffsetFromCenter);
    }

    private static Map<UUID, ActiveRoute> routes(Level level) {
        return activeRoutesByDimension.computeIfAbsent(level.dimension(), key -> new HashMap<>());
    }

    private static final class ActiveRoute {
        private final UUID leadTrainId;
        private final boolean useRearAnchor;
        private final List<RouteSection> sections;
        private final List<StopPlan> stops;
        private final List<JunctionPlan> junctions;
        private final double totalLength;
        private final List<ActiveJunction> activeJunctions;
        private int globalTargetIndex;
        private Vec3 searchCenter;
        private int nextStopIndex;
        private int currentSectionIndex;
        private int nextJunctionIndex;
        private long dwellUntilTick;
        private long doorsOpenTick;
        private long doorsCloseTick;
        private long departAfterCloseTick;
        private double lastProgress;
        private int lastTargetNotch;
        private long nextControlTick;
        private BlockPos signalSegmentStart;
        private BlockPos signalSegmentEnd;
        private boolean signalDirection;
        private double signalDistanceAlong;
        private BlockPos nextSignalPos;
        private double nextSignalDistanceM;
        private int tunnelCoveredTicks;
        private int tunnelClearTicks;
        private boolean finalStopRecoveryActive;

        private ActiveRoute(PlannedRoute plannedRoute) {
            leadTrainId = plannedRoute.leadTrain.getUUID();
            useRearAnchor = plannedRoute.useRearAnchor;
            sections = plannedRoute.sections;
            stops = plannedRoute.stops;
            junctions = plannedRoute.junctions;
            totalLength = plannedRoute.totalLength;
            activeJunctions = new ArrayList<>();
            searchCenter = plannedRoute.searchCenter;
            nextStopIndex = 0;
            currentSectionIndex = 0;
            nextJunctionIndex = 0;
            dwellUntilTick = 0L;
            doorsOpenTick = 0L;
            doorsCloseTick = 0L;
            departAfterCloseTick = 0L;
            lastProgress = 0.0;
            lastTargetNotch = 0;
            nextControlTick = 0L;
            signalSegmentStart = null;
            signalSegmentEnd = null;
            signalDirection = true;
            signalDistanceAlong = Double.NaN;
            nextSignalPos = null;
            nextSignalDistanceM = Double.POSITIVE_INFINITY;
            tunnelCoveredTicks = 0;
            tunnelClearTicks = 0;
            finalStopRecoveryActive = false;
        }

        private RailAnchor currentAnchor(TrainEntity train) {
            return useRearAnchor ? bogieAnchor(train.level(), train.getRearBogieEntityId()) : bogieAnchor(train.level(), train.getFrontBogieEntityId());
        }
    }

    private record PlannedRoute(TrainEntity leadTrain, boolean useRearAnchor, List<RouteSection> sections, List<StopPlan> stops, List<JunctionPlan> junctions, double totalLength, Vec3 searchCenter) {}
    private record MarkerPathChoice(SegmentPoint endPoint, List<PathSection> sections, double approachLength, double markerLength, double totalLength, boolean traversesForward) {}
    private record StopPlan(int markerId, double progress) {}
    static record RouteProgressSnapshot(UUID leadTrainId, int globalTargetIndex, int platformMarkerId, double remainingDistance, boolean dwelling, long dwellTicksRemaining) {}
    private record StopApproachPlan(double targetSpeedMs, double serviceDecelMs2, double emergencyDecelMs2, double requiredDecelMs2, double serviceBrakeDistanceM) {}
    private record RouteSection(RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double routeStart) {}
    private record JunctionPlan(BlockPos nodePos, double progress, boolean divergingSelected) {
        private boolean matches(JunctionPlan junctionPlan) {
            return nodePos.equals(junctionPlan.nodePos) && Math.abs(progress - junctionPlan.progress) <= 1.0e-6 && divergingSelected == junctionPlan.divergingSelected;
        }
    }
    private record ActiveJunction(BlockPos nodePos, double progress) {}
    private record ProgressResolution(double progress, int sectionIndex) {}
}
