package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.scenario.ScenarioAssignedTrainTargets.AssignedTarget;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.LineDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.RouteDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ScenarioPidsArrivalsService {
    public static final long snapshotIntervalTicks = 20L;
    private static final Map<ResourceKey<Level>, ArrivalsSnapshot> arrivalsSnapshotByDimension = new HashMap<>();
    private static final Map<ResourceKey<Level>, Map<PlatformPairKey, Double>> distanceByPlatformPairByDimension = new HashMap<>();
    private static final Map<ResourceKey<Level>, Long> distanceRevisionByDimension = new HashMap<>();

    private ScenarioPidsArrivalsService() {
    }

    static void clear() {
        arrivalsSnapshotByDimension.clear();
        distanceByPlatformPairByDimension.clear();
        distanceRevisionByDimension.clear();
    }

    public static List<PlatformArrival> getPlatformArrivals(ServerLevel level, int platformMarkerId) {
        if (level == null || platformMarkerId <= 0) {
            return List.of();
        }

        return arrivalsSnapshot(level).platformArrivals(platformMarkerId);
    }

    public static List<PlatformArrival> getStationArrivals(ServerLevel level, UUID stationId) {
        if (level == null || stationId == null) {
            return List.of();
        }

        for (StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            if (!station.stationId().equals(stationId)) {
                continue;
            }

            List<PlatformArrival> arrivals = new ArrayList<>();
            for (Integer platformMarkerId : station.platformMarkerIds()) {
                arrivals.addAll(getPlatformArrivals(level, platformMarkerId));
            }

            arrivals.sort(arrivalComparator());
            return List.copyOf(arrivals);
        }

        return List.of();
    }

    public static ArrivalsSnapshot arrivalsSnapshot(ServerLevel level) {
        long snapshotTick = level.getGameTime() / snapshotIntervalTicks;
        long platformRevision = ScenarioPlatformMarkerRegistry.get(level).revision();
        ArrivalsSnapshot snapshot = arrivalsSnapshotByDimension.get(level.dimension());
        if (snapshot != null && snapshot.snapshotTick() == snapshotTick && snapshot.platformRevision() == platformRevision) {
            return snapshot;
        }

        ArrivalsSnapshot rebuiltSnapshot = buildArrivalsSnapshot(level, snapshotTick, platformRevision);
        arrivalsSnapshotByDimension.put(level.dimension(), rebuiltSnapshot);
        return rebuiltSnapshot;
    }

    private static ArrivalsSnapshot buildArrivalsSnapshot(ServerLevel level, long snapshotTick, long platformRevision) {
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(level);
        Map<Integer, PlatformMarker> markersById = markersById(level);
        Map<Integer, StationDefinition> stationsByPlatformMarkerId = networkRegistry.stationsByPlatformMarkerId();
        List<LineDefinition> lines = networkRegistry.lines();
        Map<UUID, List<Integer>> platformMarkerIdsByRouteId = new HashMap<>();
        Map<UUID, LineDefinition> destinationLinesByRouteId = new HashMap<>();
        for (RouteDefinition route : networkRegistry.routes()) {
            List<Integer> platformMarkerIds = route.platformMarkerIds().stream().filter(markersById::containsKey).toList();
            platformMarkerIdsByRouteId.put(route.routeId(), platformMarkerIds);
            destinationLinesByRouteId.put(route.routeId(), resolveDestinationLine(lines, platformMarkerIds));
        }

        Map<Integer, List<PlatformArrival>> arrivalsByPlatformMarkerId = new HashMap<>();
        Map<UUID, List<ScenarioAssignedRouteStops.AssignedStop>> assignedStopsByConsistId = new HashMap<>();
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(level);
        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        long scheduleBaseTimeMillis = ScenarioWorldState.nowMillis(level);

        for (UUID consistId : routeRegistry.consistIds()) {
            ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
            if (!driverState.running()) {
                continue;
            }

            List<ScenarioAssignedRouteStops.AssignedStop> assignedStops = assignedStopsByConsistId.computeIfAbsent(consistId, key -> ScenarioAssignedRouteStops.resolve(level, key));
            if (assignedStops.isEmpty()) {
                continue;
            }

            ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
            if (driverRuntime == null) {
                continue;
            }

            ScenarioTrainAiController.RouteProgressSnapshot routeProgress = ScenarioTrainAiController.routeProgress(level, consistId);
            UUID leadTrainId = routeProgress != null ? routeProgress.leadTrainId() : driverRuntime.leadTrainId();
            TrainEntity leadTrain = leadTrain(level, leadTrainId);
            int platformTargetIndex = normalizePlatformTargetIndex(level, consistId, driverRuntime.globalTargetIndex());
            List<StopVisitPreview> upcomingVisits = upcomingVisits(assignedStops, platformTargetIndex, driverState.loopRoute());
            if (upcomingVisits.isEmpty()) {
                continue;
            }

            addConsistArrivals(
                    level,
                    consistId,
                    assignedStops,
                    upcomingVisits,
                    routeProgress,
                    leadTrain,
                    stationsByPlatformMarkerId,
                    destinationLinesByRouteId,
                    markersById,
                    driverState,
                    scheduleBaseTimeMillis,
                    arrivalsByPlatformMarkerId
            );
        }

        Map<Integer, List<PlatformArrival>> snapshotArrivalsByPlatformMarkerId = new HashMap<>();
        for (Map.Entry<Integer, List<PlatformArrival>> entry : arrivalsByPlatformMarkerId.entrySet()) {
            List<PlatformArrival> platformArrivals = entry.getValue();
            platformArrivals.sort(arrivalComparator());
            snapshotArrivalsByPlatformMarkerId.put(entry.getKey(), List.copyOf(platformArrivals));
        }

        return new ArrivalsSnapshot(snapshotTick, platformRevision, Map.copyOf(markersById), Map.copyOf(snapshotArrivalsByPlatformMarkerId), Map.copyOf(stationsByPlatformMarkerId), List.copyOf(platformMarkerIdsByRouteId.values()), lines);
    }

    private static int normalizePlatformTargetIndex(ServerLevel level, UUID consistId, int globalTargetIndex) {
        if (level == null || consistId == null || globalTargetIndex <= 0) {
            return Math.max(0, globalTargetIndex);
        }

        List<AssignedTarget> assignedTargets = ScenarioAssignedTrainTargets.resolve(level, consistId);
        if (assignedTargets.isEmpty()) {
            return Math.max(0, globalTargetIndex);
        }

        int platformTargetIndex = 0;
        int limit = Math.min(globalTargetIndex, assignedTargets.size());
        for (int targetIndex = 0; targetIndex < limit; targetIndex++) {
            if (assignedTargets.get(targetIndex).isPlatform()) {
                platformTargetIndex++;
            }
        }

        return platformTargetIndex;
    }

    private static void addConsistArrivals(
            ServerLevel level,
            UUID consistId,
            List<ScenarioAssignedRouteStops.AssignedStop> assignedStops,
            List<StopVisitPreview> upcomingVisits,
            ScenarioTrainAiController.RouteProgressSnapshot routeProgress,
            TrainEntity leadTrain,
            Map<Integer, StationDefinition> stationsByPlatformMarkerId,
            Map<UUID, LineDefinition> destinationLinesByRouteId,
            Map<Integer, PlatformMarker> markersById,
            ScenarioTrainDriverRegistry.DriverState driverState,
            long scheduleBaseTimeMillis,
            Map<Integer, List<PlatformArrival>> arrivalsByPlatformMarkerId
    ) {
        if (upcomingVisits.isEmpty()) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
        double currentSpeed = currentSpeed(leadTrain);
        long projectedDelayTicks = Math.max(0L, driverRuntime != null ? driverRuntime.delayTicks() : 0L);
        long runningArrivalTicks = 0L;
        List<AssignedTarget> targets = ScenarioAssignedTrainTargets.resolve(level, consistId);
        boolean platformTarget = driverRuntime != null && driverRuntime.globalTargetIndex() < targets.size() && targets.get(driverRuntime.globalTargetIndex()).isPlatform();
        long scheduledArrivalTimeMillis = platformTarget ? driverRuntime.scheduledTargetArrivalTimeMillis() : -1L;
        Map<Integer, Long> scheduledStartTimeMillisByTaskEntryIndex = new HashMap<>();
        long latestScheduledTaskStartTimeMillis = driverRuntime != null ? driverRuntime.scheduledTaskStartTimeMillis() : -1L;
        long loopCycleAnchorTimeMillis = driverRuntime != null ? driverRuntime.cycleAnchorTimeMillis() : -1L;
        int loopCycleAnchorScheduledMinutes = driverRuntime != null ? driverRuntime.cycleAnchorScheduledMinutes() : 0;
        boolean relativeCycleScheduling = driverRuntime != null && driverRuntime.relativeCycleScheduling();
        if (driverRuntime != null && driverRuntime.scheduledTaskEntryIndex() >= 0 && driverRuntime.scheduledTaskStartTimeMillis() > 0L) {
            scheduledStartTimeMillisByTaskEntryIndex.put(driverRuntime.scheduledTaskEntryIndex(), driverRuntime.scheduledTaskStartTimeMillis());
        }
        int activePlatformMarkerId = routeProgress != null ? routeProgress.platformMarkerId() : -1;
        boolean currentStopIsLive = routeProgress != null && !routeProgress.dwelling() && activePlatformMarkerId == upcomingVisits.get(0).assignedStop().platformMarkerId();
        boolean currentStopIsBoarding = routeProgress != null && routeProgress.dwelling() && activePlatformMarkerId == upcomingVisits.get(0).assignedStop().platformMarkerId();
        int previousTaskEntryIndex = -1;
        PlatformArrival previousArrival = null;

        for (int visitIndex = 0; visitIndex < upcomingVisits.size(); visitIndex++) {
            StopVisitPreview visit = upcomingVisits.get(visitIndex);
            ScenarioAssignedRouteStops.AssignedStop assignedStop = visit.assignedStop();
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = assignedStop.taskEntry();
            int platformMarkerId = assignedStop.platformMarkerId();
            PlatformMarker platformMarker = markersById.get(platformMarkerId);
            if (platformMarker == null) {
                previousArrival = null;
                continue;
            }

            if (visitIndex > 0 && visit.stopIndex() < upcomingVisits.get(visitIndex - 1).stopIndex()) {
                relativeCycleScheduling = true;
                loopCycleAnchorTimeMillis = scheduledArrivalTimeMillis > 0L ? scheduledArrivalTimeMillis + ScenarioTrainScheduling.scheduledDwellTicks(upcomingVisits.get(visitIndex - 1).assignedStop().platformMarker()) * 50L : -1L;
                loopCycleAnchorScheduledMinutes = taskEntry.scheduledMinutes();
                scheduledStartTimeMillisByTaskEntryIndex.clear();
                latestScheduledTaskStartTimeMillis = loopCycleAnchorTimeMillis;
            }

            long taskScheduledStartTimeMillis = scheduledStartTimeMillisByTaskEntryIndex.getOrDefault(assignedStop.taskEntryIndex(), -1L);
            if (taskScheduledStartTimeMillis <= 0L) {
                taskScheduledStartTimeMillis = relativeCycleScheduling && loopCycleAnchorTimeMillis > 0L
                        ? ScenarioTrainScheduling.loopCycleScheduledStartTimeMillis(loopCycleAnchorTimeMillis, loopCycleAnchorScheduledMinutes, taskEntry.scheduledMinutes())
                        : latestScheduledTaskStartTimeMillis > 0L
                                ? ScenarioTrainScheduling.nextScheduledStartTimeMillis(level, taskEntry.scheduledMinutes(), latestScheduledTaskStartTimeMillis)
                                : ScenarioTrainScheduling.initialScheduledStartTimeMillis(level, taskEntry.scheduledMinutes(), scheduleBaseTimeMillis);
                scheduledStartTimeMillisByTaskEntryIndex.put(assignedStop.taskEntryIndex(), taskScheduledStartTimeMillis);
            }
            latestScheduledTaskStartTimeMillis = Math.max(latestScheduledTaskStartTimeMillis, taskScheduledStartTimeMillis);

            if (visitIndex > 0 && previousTaskEntryIndex != assignedStop.taskEntryIndex() && runningArrivalTicks >= 0L) {
                long projectedCurrentTimeMillis = scheduleBaseTimeMillis + runningArrivalTicks * 50L;
                if (taskScheduledStartTimeMillis > projectedCurrentTimeMillis) {
                    runningArrivalTicks += (long) Math.ceil((taskScheduledStartTimeMillis - projectedCurrentTimeMillis) / 50.0);
                    projectedDelayTicks = 0L;
                }
            }

            if (visitIndex > 0) {
                PlatformMarker previousMarker = upcomingVisits.get(visitIndex - 1).assignedStop().platformMarker();
                long scheduledLegTicks = legTicks(level, previousMarker, platformMarker, ScenarioTrainScheduling.scheduledCruiseKmh(leadTrain));
                long departureTimeMillis = scheduledArrivalTimeMillis > 0L ? scheduledArrivalTimeMillis + ScenarioTrainScheduling.scheduledDwellTicks(previousMarker) * 50L : -1L;
                if (previousTaskEntryIndex != assignedStop.taskEntryIndex() && departureTimeMillis > 0L) {
                    departureTimeMillis = Math.max(departureTimeMillis, taskScheduledStartTimeMillis);
                }

                if (previousArrival != null) {
                    previousArrival.scheduledDepartureTimeMillis = departureTimeMillis;
                }

                scheduledArrivalTimeMillis = departureTimeMillis > 0L && scheduledLegTicks >= 0L ? departureTimeMillis + scheduledLegTicks * 50L : -1L;
            }

            double projectedCruiseSpeed = cruiseSpeed(leadTrain, projectedDelayTicks);

            if (visitIndex == 0) {
                if (currentStopIsBoarding) {
                    runningArrivalTicks = 0L;
                } else if (currentStopIsLive) {
                    long arrivalTicks = ScenarioTrainScheduling.remainingLegRunTicks(routeProgress.remainingDistance(), projectedCruiseSpeed);
                    if (arrivalTicks < 0L) {
                        break;
                    }

                    runningArrivalTicks = arrivalTicks;
                    long scheduledArrivalTicks = ScenarioTrainScheduling.remainingLegRunTicks(routeProgress.remainingDistance(), ScenarioTrainScheduling.scheduledCruiseKmh(leadTrain));
                    projectedDelayTicks = Math.max(0L, projectedDelayTicks + Math.max(0L, arrivalTicks) - Math.max(0L, scheduledArrivalTicks));
                } else {
                    runningArrivalTicks = -1L;
                }
            } else {
                ScenarioAssignedRouteStops.AssignedStop previousStop = upcomingVisits.get(visitIndex - 1).assignedStop();
                long legTicks = legTicks(level, previousStop.platformMarker(), assignedStop.platformMarker(), projectedCruiseSpeed);
                if (legTicks < 0L) {
                    break;
                }

                runningArrivalTicks = runningArrivalTicks >= 0L ? runningArrivalTicks + legTicks : -1L;
                long scheduledLegTicks = legTicks(level, previousStop.platformMarker(), assignedStop.platformMarker(), ScenarioTrainScheduling.scheduledCruiseKmh(leadTrain));
                projectedDelayTicks = Math.max(0L, projectedDelayTicks + Math.max(0L, legTicks) - Math.max(0L, scheduledLegTicks));
            }

            ScenarioAssignedRouteStops.AssignedStop destinationStop = routeDestinationStop(assignedStops, visit.stopIndex());
            StationDefinition destinationStation = destinationStop != null ? stationsByPlatformMarkerId.get(destinationStop.platformMarkerId()) : null;
            String platformStationName = stationName(stationsByPlatformMarkerId.get(platformMarkerId), platformMarker.displayName());
            String destinationStationName = destinationStop != null
                    ? stationName(destinationStation, destinationStop.platformMarker().displayName())
                    : "";
            LineDefinition destinationLine = destinationStation != null ? destinationLinesByRouteId.get(taskEntry.routeId()) : null;
            boolean live = visitIndex == 0 && (currentStopIsLive || currentStopIsBoarding);
            boolean boarding = visitIndex == 0 && currentStopIsBoarding;
            double remainingDistance = live && routeProgress != null ? routeProgress.remainingDistance() : Double.POSITIVE_INFINITY;
            long dwellTicksRemaining = boarding && routeProgress != null ? routeProgress.dwellTicksRemaining() : 0L;

            PlatformArrival arrival = new PlatformArrival(
                    consistId,
                    leadTrain != null ? leadTrain.getUUID() : null,
                    taskEntry.routeId(),
                    assignedStop.routeDisplayName(),
                    platformMarkerId,
                    platformMarker.displayName(),
                    platformMarker.platformNumber(),
                    platformStationName,
                    destinationStationName,
                    destinationLine != null ? destinationLine.code() : "",
                    destinationLine != null ? destinationLine.stationNumbers().getOrDefault(destinationStation.stationId(), "") : "",
                    destinationLine != null ? destinationLine.color() : 0,
                    runningArrivalTicks,
                    live,
                    boarding,
                    visit.stopsAway(),
                    currentSpeed,
                    projectedCruiseSpeed,
                    remainingDistance,
                    dwellTicksRemaining,
                    scheduledArrivalTimeMillis,
                    taskEntry.serviceType(),
                    taskEntry.serviceName(),
                    taskEntry.serviceBackgroundColor(),
                    taskEntry.serviceTextColor()
            );

            if (driverState.loopRoute() && visitIndex == upcomingVisits.size() - 1 && scheduledArrivalTimeMillis > 0L) {
                arrival.scheduledDepartureTimeMillis = scheduledArrivalTimeMillis + ScenarioTrainScheduling.scheduledDwellTicks(platformMarker) * 50L;
            }

            arrivalsByPlatformMarkerId.computeIfAbsent(platformMarkerId, key -> new ArrayList<>()).add(arrival);

            previousArrival = arrival;
            previousTaskEntryIndex = assignedStop.taskEntryIndex();
            if (visitIndex >= upcomingVisits.size() - 1 || runningArrivalTicks < 0L) {
                continue;
            }

            if (boarding && routeProgress != null) {
                runningArrivalTicks += routeProgress.dwellTicksRemaining();
                projectedDelayTicks = Math.max(0L, projectedDelayTicks + routeProgress.dwellTicksRemaining() - ScenarioTrainScheduling.scheduledDwellTicks(platformMarker));
            } else {
                long projectedDwellTicks = ScenarioTrainScheduling.trimmedDwellTicks(platformMarker, projectedDelayTicks);
                runningArrivalTicks += projectedDwellTicks;
                projectedDelayTicks = Math.max(0L, projectedDelayTicks + projectedDwellTicks - ScenarioTrainScheduling.scheduledDwellTicks(platformMarker));
            }

        }
    }

    private static List<StopVisitPreview> upcomingVisits(List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int currentStopIndex, boolean loopRoute) {
        if (assignedStops == null || assignedStops.isEmpty() || (!loopRoute && currentStopIndex >= assignedStops.size())) {
            return List.of();
        }

        int startStopIndex = Math.max(0, Math.min(currentStopIndex, assignedStops.size() - 1));
        List<StopVisitPreview> visits = new ArrayList<>(assignedStops.size());
        int stopsAway = 0;

        for (int stopIndex = startStopIndex; stopIndex < assignedStops.size(); stopIndex++) {
            visits.add(new StopVisitPreview(stopIndex, assignedStops.get(stopIndex), stopsAway));
            stopsAway++;
        }

        if (loopRoute && assignedStops.size() > 1) {
            for (int stopIndex = 0; stopIndex < startStopIndex; stopIndex++) {
                visits.add(new StopVisitPreview(stopIndex, assignedStops.get(stopIndex), stopsAway));
                stopsAway++;
            }
        }

        return List.copyOf(visits);
    }

    static long legTicks(ServerLevel level, PlatformMarker previousStop, PlatformMarker nextStop, double cruiseSpeed) {
        if (previousStop == null || nextStop == null) {
            return -1L;
        }

        if (previousStop.markerId() == nextStop.markerId()) {
            return 0L;
        }

        return ScenarioTrainScheduling.fullLegRunTicks(distanceBetweenStops(level, previousStop, nextStop), cruiseSpeed);
    }

    private static Comparator<PlatformArrival> arrivalComparator() {
        return Comparator
                .comparing((PlatformArrival arrival) -> !arrival.isBoarding())
                .thenComparingLong(PlatformArrival::arrivalOrderTicks)
                .thenComparingInt(PlatformArrival::getStopsAway)
                .thenComparing(PlatformArrival::getDestinationStationName)
                .thenComparing(PlatformArrival::getRouteName);
    }

    private static ScenarioAssignedRouteStops.AssignedStop routeDestinationStop(List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int stopIndex) {
        if (assignedStops == null || assignedStops.isEmpty()) {
            return null;
        }

        int resolvedStopIndex = Math.max(0, Math.min(stopIndex, assignedStops.size() - 1));
        ScenarioAssignedRouteStops.AssignedStop destinationStop = assignedStops.get(resolvedStopIndex);
        UUID routeId = destinationStop.taskEntry().routeId();
        for (int routeStopIndex = resolvedStopIndex + 1; routeStopIndex < assignedStops.size(); routeStopIndex++) {
            ScenarioAssignedRouteStops.AssignedStop routeStop = assignedStops.get(routeStopIndex);
            if (!routeStop.taskEntry().routeId().equals(routeId)) {
                break;
            }

            destinationStop = routeStop;
        }

        return destinationStop;
    }

    private static TrainEntity leadTrain(ServerLevel level, UUID leadTrainId) {
        if (level == null || leadTrainId == null) {
            return null;
        }

        Entity entity = level.getEntity(leadTrainId);
        if (entity instanceof TrainEntity train) {
            return train;
        }

        return null;
    }

    private static double currentSpeed(TrainEntity train) {
        if (train == null) {
            return 0.0;
        }

        return Math.abs(train.getSpeed());
    }

    private static double cruiseSpeed(TrainEntity train, long delayTicks) {
        return ScenarioTrainScheduling.cruiseKmh(train, delayTicks > 0L);
    }

    private static double distanceBetweenStops(ServerLevel level, PlatformMarker firstStop, PlatformMarker secondStop) {
        if (level == null || firstStop == null || secondStop == null) {
            return Double.POSITIVE_INFINITY;
        }

        ResourceKey<Level> dimension = level.dimension();
        long platformRevision = ScenarioPlatformMarkerRegistry.get(level).revision();
        if (distanceRevisionByDimension.getOrDefault(dimension, -1L) != platformRevision) {
            distanceByPlatformPairByDimension.remove(dimension);
            distanceRevisionByDimension.put(dimension, platformRevision);
        }

        PlatformPairKey pairKey = new PlatformPairKey(firstStop.markerId(), secondStop.markerId());
        Map<PlatformPairKey, Double> distanceByPlatformPair = distanceByPlatformPairByDimension.computeIfAbsent(dimension, key -> new HashMap<>());
        Double cachedDistance = distanceByPlatformPair.get(pairKey);
        if (cachedDistance != null) {
            return cachedDistance;
        }

        double directMarkerDistance = markerLength(firstStop) + markerLength(secondStop);
        double bestDistance = Double.POSITIVE_INFINITY;
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.startPoint(), secondStop.startPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.startPoint(), secondStop.endPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.endPoint(), secondStop.startPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.endPoint(), secondStop.endPoint(), directMarkerDistance));
        distanceByPlatformPair.put(pairKey, bestDistance);
        distanceByPlatformPair.put(new PlatformPairKey(secondStop.markerId(), firstStop.markerId()), bestDistance);
        return bestDistance;
    }

    private static double pathDistance(ServerLevel level, SegmentPoint firstPoint, SegmentPoint secondPoint, double markerDistance) {
        List<PathSection> pathSections = ScenarioRailPathing.buildPathSections(level, firstPoint.railSegment(), firstPoint.distanceAlong(), secondPoint.railSegment(), secondPoint.distanceAlong());
        if (pathSections.isEmpty() && !RailGraph.sameSegment(firstPoint.railSegment(), secondPoint.railSegment())) {
            return Double.POSITIVE_INFINITY;
        }

        return ScenarioRailPathing.sectionsLength(pathSections) + markerDistance;
    }

    private static double markerLength(PlatformMarker platformMarker) {
        return platformMarker != null ? ScenarioRailPathing.sectionsLength(platformMarker.pathSections()) : 0.0;
    }

    private static Map<Integer, PlatformMarker> markersById(ServerLevel level) {
        Map<Integer, PlatformMarker> markersById = new HashMap<>();
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            markersById.put(platformMarker.markerId(), platformMarker);
        }

        return markersById;
    }

    private static String stationName(StationDefinition station, String fallbackName) {
        return station != null ? station.displayName() : (fallbackName == null ? "" : fallbackName);
    }

    private static LineDefinition resolveDestinationLine(List<LineDefinition> lines, List<Integer> platformMarkerIds) {
        List<LineDefinition> candidates = new ArrayList<>(lines);
        for (int stopIndex = platformMarkerIds.size() - 1; stopIndex >= 0; stopIndex--) {
            int platformMarkerId = platformMarkerIds.get(stopIndex);
            candidates.removeIf(line -> !line.platformMarkerIds().contains(platformMarkerId));
            if (candidates.size() <= 1) {
                return candidates.isEmpty() ? null : candidates.getFirst();
            }
        }

        return null;
    }

    private record StopVisitPreview(int stopIndex, ScenarioAssignedRouteStops.AssignedStop assignedStop, int stopsAway) {
    }

    public record ArrivalsSnapshot(long snapshotTick, long platformRevision, Map<Integer, PlatformMarker> markersById, Map<Integer, List<PlatformArrival>> arrivalsByPlatformMarkerId, Map<Integer, StationDefinition> stationsByPlatformMarkerId, List<List<Integer>> routePlatformMarkerIds, List<LineDefinition> lines) {
        public List<PlatformArrival> platformArrivals(int platformMarkerId) {
            List<PlatformArrival> arrivals = arrivalsByPlatformMarkerId.get(platformMarkerId);
            return arrivals != null ? arrivals : List.of();
        }

        public LineDefinition resolvePlatformLine(List<Integer> platformMarkerIds) {
            LineDefinition platformLine = null;
            for (LineDefinition line : lines) {
                int matchingPlatformCount = 0;
                for (Integer platformMarkerId : platformMarkerIds) {
                    if (line.platformMarkerIds().contains(platformMarkerId)) {
                        matchingPlatformCount++;
                    }
                }

                if (matchingPlatformCount == 0) {
                    continue;
                }

                if (platformLine != null || matchingPlatformCount != platformMarkerIds.size()) {
                    return null;
                }

                platformLine = line;
            }

            return platformLine;
        }

        public List<String> resolveDirectionStationNames(List<Integer> departurePlatformMarkerIds, LineDefinition line) {
            List<StationDefinition> departureStations = departurePlatformMarkerIds.stream().map(stationsByPlatformMarkerId::get).toList();
            Set<Integer> remainingPlatformMarkerIds = new HashSet<>(departurePlatformMarkerIds);
            List<List<StationDefinition>> stationsByDeparture = new ArrayList<>();
            for (List<Integer> platformMarkerIds : routePlatformMarkerIds) {
                for (int stopIndex = 0; stopIndex < platformMarkerIds.size() - 1; stopIndex++) {
                    int departurePlatformMarkerId = platformMarkerIds.get(stopIndex);
                    if (!departurePlatformMarkerIds.contains(departurePlatformMarkerId)) {
                        continue;
                    }

                    remainingPlatformMarkerIds.remove(departurePlatformMarkerId);
                    List<StationDefinition> upcomingStations = platformMarkerIds.subList(stopIndex + 1, platformMarkerIds.size()).stream()
                            .filter(platformMarkerId -> line == null || line.platformMarkerIds().contains(platformMarkerId))
                            .map(stationsByPlatformMarkerId::get)
                            .filter(station -> station != null && station.major() && !departureStations.contains(station))
                            .distinct()
                            .toList();
                    if (upcomingStations.isEmpty()) {
                        return List.of();
                    }

                    stationsByDeparture.add(upcomingStations);
                }
            }

            if (stationsByDeparture.isEmpty() || !remainingPlatformMarkerIds.isEmpty()) {
                return List.of();
            }

            List<StationDefinition> commonStations = new ArrayList<>(stationsByDeparture.getFirst());
            for (int departureIndex = 1; departureIndex < stationsByDeparture.size(); departureIndex++) {
                commonStations.retainAll(stationsByDeparture.get(departureIndex));
            }

            for (int departureIndex = 1; departureIndex < stationsByDeparture.size(); departureIndex++) {
                if (!stationsByDeparture.get(departureIndex).stream().filter(commonStations::contains).toList().equals(commonStations)) {
                    return List.of();
                }
            }

            return commonStations.stream().map(StationDefinition::displayName).distinct().toList();
        }
    }

    private record PlatformPairKey(int firstPlatformMarkerId, int secondPlatformMarkerId) {
    }

    public static final class PlatformArrival {
        private final UUID consistId;
        private final UUID leadTrainId;
        private final UUID routeId;
        private final String routeName;
        private final int platformMarkerId;
        private final String platformName;
        private final String platformNumber;
        private final String platformStationName;
        private final String destinationStationName;
        private final String destinationLineCode;
        private final String destinationStationNumber;
        private final int destinationLineColor;
        private final long estimatedArrivalTicks;
        private final boolean live;
        private final boolean boarding;
        private final int stopsAway;
        private final double currentSpeed;
        private final double cruiseSpeed;
        private final double remainingDistance;
        private final long dwellTicksRemaining;
        private final long scheduledArrivalTimeMillis;
        private long scheduledDepartureTimeMillis = -1L;
        private final String serviceType;
        private final String serviceName;
        private final int serviceBackgroundColor;
        private final int serviceTextColor;

        private PlatformArrival(UUID consistId, UUID leadTrainId, UUID routeId, String routeName, int platformMarkerId, String platformName, String platformNumber, String platformStationName, String destinationStationName, String destinationLineCode, String destinationStationNumber, int destinationLineColor, long estimatedArrivalTicks, boolean live, boolean boarding, int stopsAway, double currentSpeed, double cruiseSpeed, double remainingDistance, long dwellTicksRemaining, long scheduledArrivalTimeMillis, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
            this.consistId = consistId;
            this.leadTrainId = leadTrainId;
            this.routeId = routeId;
            this.routeName = routeName == null ? "" : routeName;
            this.platformMarkerId = platformMarkerId;
            this.platformName = platformName == null ? "" : platformName;
            this.platformNumber = platformNumber == null ? "" : platformNumber;
            this.platformStationName = platformStationName == null ? "" : platformStationName;
            this.destinationStationName = destinationStationName == null ? "" : destinationStationName;
            this.destinationLineCode = destinationLineCode;
            this.destinationStationNumber = destinationStationNumber;
            this.destinationLineColor = destinationLineColor;
            this.estimatedArrivalTicks = estimatedArrivalTicks;
            this.live = live;
            this.boarding = boarding;
            this.stopsAway = stopsAway;
            this.currentSpeed = currentSpeed;
            this.cruiseSpeed = cruiseSpeed;
            this.remainingDistance = remainingDistance;
            this.dwellTicksRemaining = dwellTicksRemaining;
            this.scheduledArrivalTimeMillis = scheduledArrivalTimeMillis;
            this.serviceType = serviceType == null ? "" : serviceType;
            this.serviceName = serviceName == null ? "" : serviceName;
            this.serviceBackgroundColor = serviceBackgroundColor & 0xFFFFFF;
            this.serviceTextColor = serviceTextColor & 0xFFFFFF;
        }

        public UUID getConsistId() {
            return consistId;
        }

        public UUID getLeadTrainId() {
            return leadTrainId;
        }

        public UUID getRouteId() {
            return routeId;
        }

        public String getRouteName() {
            return routeName;
        }

        public int getPlatformMarkerId() {
            return platformMarkerId;
        }

        public String getPlatformName() {
            return platformName;
        }

        public String getPlatformNumber() {
            return platformNumber;
        }

        public String getPlatformStationName() {
            return platformStationName;
        }

        public String getDestinationStationName() {
            return destinationStationName;
        }

        public String getDestinationLineCode() {
            return destinationLineCode;
        }

        public String getDestinationStationNumber() {
            return destinationStationNumber;
        }

        public int getDestinationLineColor() {
            return destinationLineColor;
        }

        public long getEstimatedArrivalTicks() {
            return estimatedArrivalTicks;
        }

        public boolean isLive() {
            return live;
        }

        public boolean isBoarding() {
            return boarding;
        }

        public int getStopsAway() {
            return stopsAway;
        }

        public double getCurrentSpeed() {
            return currentSpeed;
        }

        public double getCruiseSpeed() {
            return cruiseSpeed;
        }

        public double getRemainingDistance() {
            return remainingDistance;
        }

        public long getDwellTicksRemaining() {
            return dwellTicksRemaining;
        }

        public long getScheduledArrivalTimeMillis() {
            return scheduledArrivalTimeMillis;
        }

        public long getScheduledDepartureTimeMillis() {
            return scheduledDepartureTimeMillis;
        }

        public String getServiceType() {
            return serviceType;
        }

        public String getServiceName() {
            return serviceName;
        }

        public int getServiceBackgroundColor() {
            return serviceBackgroundColor;
        }

        public int getServiceTextColor() {
            return serviceTextColor;
        }

        public boolean isScheduled() {
            return !live;
        }

        long arrivalOrderTicks() {
            return estimatedArrivalTicks >= 0L ? estimatedArrivalTicks : Long.MAX_VALUE;
        }
    }
}
