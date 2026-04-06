package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.rail.RailGraph;

import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioPidsManager {
    private static final Map<ResourceKey<Level>, Map<UUID, TimetableState>> timetablesByDimension = new HashMap<>();
    private static final int scheduleDelayMinutes = 0;

    private ScenarioPidsManager() {
    }

    public static List<PlatformArrival> getPlatformArrivals(ServerLevel level, int platformMarkerId) {
        if (level == null || platformMarkerId <= 0) {
            return List.of();
        }

        PlatformMarker platformMarker = ScenarioTrainAiController.markerById(level, platformMarkerId);
        if (platformMarker == null) {
            return List.of();
        }

        Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId = stationsByPlatformMarkerId(level);
        String platformStationName = stationName(stationsByPlatformMarkerId, platformMarkerId, platformMarker.displayName());
        List<PlatformArrival> arrivals = new ArrayList<>();
        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        for (UUID consistId : ScenarioTrainRouteRegistry.get(level).consistIds()) {
            List<ScenarioAssignedRouteStops.AssignedStop> assignedStops = ScenarioAssignedRouteStops.resolve(level, consistId);
            if (assignedStops.isEmpty()) {
                continue;
            }

            ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
            if (!driverState.running() || !ScenarioTrainAiController.isRunning(level, consistId)) {
                continue;
            }

            ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
            int currentGlobalTargetIndex = Math.max(0, driverRuntime.globalTargetIndex());

            if (currentGlobalTargetIndex >= assignedStops.size()) {
                continue;
            }

            int arrivalStopIndex = nextArrivalStopIndex(assignedStops, currentGlobalTargetIndex, platformMarkerId);
            if (arrivalStopIndex < 0) {
                continue;
            }

            ScenarioAssignedRouteStops.AssignedStop arrivalStop = assignedStops.get(arrivalStopIndex);
            ScenarioAssignedRouteStops.AssignedStop destinationStop = routeDestinationStop(assignedStops, arrivalStopIndex);
            String destinationStationName = stationName(stationsByPlatformMarkerId, destinationStop.platformMarkerId(), destinationStop.platformMarker().displayName());
            ScenarioTrainAiController.RouteProgressSnapshot routeProgress = ScenarioTrainAiController.routeProgress(level, consistId);
            UUID leadTrainId = routeProgress != null ? routeProgress.leadTrainId() : (driverRuntime != null ? driverRuntime.leadTrainId() : null);
            TrainEntity leadTrain = leadTrain(level, leadTrainId);
            double currentSpeed = currentSpeed(leadTrain);
            double cruiseSpeed = cruiseSpeed(leadTrain);
            long estimatedArrivalTicks = estimatedArrivalTicks(level, assignedStops, currentGlobalTargetIndex, arrivalStopIndex, routeProgress, leadTrain);
            TimetableState timetable = timetableState(level, consistId, assignedStops, currentGlobalTargetIndex, routeProgress, leadTrain);
            long scheduledArrivalTimeMillis = timetable.arrivalTimeMillis(arrivalStopIndex);
            boolean live = routeProgress != null && routeProgress.platformMarkerId() == platformMarkerId;
            boolean boarding = live && routeProgress.dwelling();
            double remainingDistance = live ? routeProgress.remainingDistance() : Double.POSITIVE_INFINITY;
            long dwellTicksRemaining = live ? routeProgress.dwellTicksRemaining() : 0L;

            arrivals.add(new PlatformArrival(
                    consistId,
                    leadTrainId,
                    arrivalStop.routeId(),
                    arrivalStop.routeDisplayName(),
                    platformMarkerId,
                    platformMarker.displayName(),
                    platformMarker.platformNumber(),
                    platformStationName,
                    destinationStationName,
                    estimatedArrivalTicks,
                    live,
                    boarding,
                    Math.max(0, arrivalStopIndex - currentGlobalTargetIndex),
                    currentSpeed,
                    cruiseSpeed,
                    remainingDistance,
                    dwellTicksRemaining,
                    scheduledArrivalTimeMillis,
                    driverState.serviceType(),
                    driverState.serviceName(),
                    driverState.serviceBackgroundColor(),
                    driverState.serviceTextColor()
            ));
        }

        arrivals.sort(Comparator
                .comparing((PlatformArrival arrival) -> !arrival.isBoarding())
                .thenComparingLong(PlatformArrival::arrivalOrderTicks)
                .thenComparingInt(PlatformArrival::getStopsAway)
                .thenComparing(PlatformArrival::getDestinationStationName)
                .thenComparing(PlatformArrival::getRouteName));
        return List.copyOf(arrivals);
    }

    public static List<PlatformArrival> getStationArrivals(ServerLevel level, UUID stationId) {
        if (level == null || stationId == null) {
            return List.of();
        }

        for (ScenarioNetworkRegistry.StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            if (!station.stationId().equals(stationId)) {
                continue;
            }

            List<PlatformArrival> arrivals = new ArrayList<>();
            for (Integer platformMarkerId : station.platformMarkerIds()) {
                arrivals.addAll(getPlatformArrivals(level, platformMarkerId));
            }

            arrivals.sort(Comparator
                    .comparing((PlatformArrival arrival) -> !arrival.isBoarding())
                    .thenComparingLong(PlatformArrival::arrivalOrderTicks)
                    .thenComparingInt(PlatformArrival::getPlatformMarkerId)
                    .thenComparing(PlatformArrival::getDestinationStationName));
            return List.copyOf(arrivals);
        }

        return List.of();
    }

    private static int nextArrivalStopIndex(List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int currentGlobalTargetIndex, int platformMarkerId) {
        for (int stopIndex = currentGlobalTargetIndex; stopIndex < assignedStops.size(); stopIndex++) {
            if (assignedStops.get(stopIndex).platformMarkerId() == platformMarkerId) {
                return stopIndex;
            }
        }

        return -1;
    }

    private static TimetableState timetableState(ServerLevel level, UUID consistId, List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int currentGlobalTargetIndex, ScenarioTrainAiController.RouteProgressSnapshot routeProgress, TrainEntity leadTrain) {
        Map<UUID, TimetableState> timetables = timetablesByDimension.computeIfAbsent(level.dimension(), key -> new HashMap<>());
        String routeKey = routeKey(assignedStops);
        TimetableState timetable = timetables.get(consistId);
        if (timetable == null || !timetable.routeKey().equals(routeKey) || currentGlobalTargetIndex < timetable.startStopIndex()) {
            timetable = generateTimetableState(level, routeKey, assignedStops, currentGlobalTargetIndex, routeProgress, leadTrain);
            timetables.put(consistId, timetable);
            return timetable;
        }

        return timetable;
    }

    private static TimetableState generateTimetableState(ServerLevel level, String routeKey, List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int currentGlobalTargetIndex, ScenarioTrainAiController.RouteProgressSnapshot routeProgress, TrainEntity leadTrain) {
        List<Long> arrivalTimesByStopIndex = new ArrayList<>(assignedStops.size());
        for (int stopIndex = 0; stopIndex < assignedStops.size(); stopIndex++) {
            arrivalTimesByStopIndex.add(-1L);
        }

        long startTimeMillis = System.currentTimeMillis() + scheduleDelayMinutes * 60_000L;
        for (int stopIndex = currentGlobalTargetIndex; stopIndex < assignedStops.size(); stopIndex++) {
            long estimatedArrivalTicks = estimatedArrivalTicks(level, assignedStops, currentGlobalTargetIndex, stopIndex, routeProgress, leadTrain);
            if (estimatedArrivalTicks < 0L) {
                continue;
            }

            arrivalTimesByStopIndex.set(stopIndex, roundedArrivalTimeMillis(startTimeMillis, estimatedArrivalTicks));
        }

        return new TimetableState(routeKey, currentGlobalTargetIndex, List.copyOf(arrivalTimesByStopIndex));
    }

    private static long roundedArrivalTimeMillis(long startTimeMillis, long estimatedArrivalTicks) {
        long arrivalTimeMillis = startTimeMillis + Math.max(0L, estimatedArrivalTicks) * 50L;
        long minuteMillis = 60_000L;
        return ((arrivalTimeMillis + minuteMillis - 1L) / minuteMillis) * minuteMillis;
    }

    private static String routeKey(List<ScenarioAssignedRouteStops.AssignedStop> assignedStops) {
        StringBuilder builder = new StringBuilder();
        for (ScenarioAssignedRouteStops.AssignedStop assignedStop : assignedStops) {
            builder.append(assignedStop.routeId()).append(':').append(assignedStop.platformMarkerId()).append(';');
        }

        return builder.toString();
    }

    private static ScenarioAssignedRouteStops.AssignedStop routeDestinationStop(List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int stopIndex) {
        if (assignedStops == null || assignedStops.isEmpty()) {
            return null;
        }

        int resolvedStopIndex = Math.max(0, Math.min(stopIndex, assignedStops.size() - 1));
        ScenarioAssignedRouteStops.AssignedStop destinationStop = assignedStops.get(resolvedStopIndex);
        UUID routeId = destinationStop.routeId();
        for (int routeStopIndex = resolvedStopIndex + 1; routeStopIndex < assignedStops.size(); routeStopIndex++) {
            ScenarioAssignedRouteStops.AssignedStop routeStop = assignedStops.get(routeStopIndex);
            if (!routeStop.routeId().equals(routeId)) {
                break;
            }

            destinationStop = routeStop;
        }

        return destinationStop;
    }

    private static long estimatedArrivalTicks(ServerLevel level, List<ScenarioAssignedRouteStops.AssignedStop> assignedStops, int currentGlobalTargetIndex, int arrivalStopIndex, ScenarioTrainAiController.RouteProgressSnapshot routeProgress, TrainEntity leadTrain) {
        if (level == null || assignedStops == null || assignedStops.isEmpty()) {
            return -1L;
        }

        if (currentGlobalTargetIndex < 0 || currentGlobalTargetIndex >= assignedStops.size() || arrivalStopIndex < currentGlobalTargetIndex || arrivalStopIndex >= assignedStops.size()) {
            return -1L;
        }

        double cruiseSpeed = cruiseSpeed(leadTrain);
        long totalTicks = 0L;
        int activePlatformMarkerId = routeProgress != null ? routeProgress.platformMarkerId() : -1;

        if (routeProgress != null && routeProgress.dwelling()) {
            totalTicks += routeProgress.dwellTicksRemaining();
            if (currentGlobalTargetIndex == arrivalStopIndex && activePlatformMarkerId == assignedStops.get(arrivalStopIndex).platformMarkerId()) {
                return totalTicks;
            }
        }

        for (int stopIndex = currentGlobalTargetIndex; stopIndex <= arrivalStopIndex; stopIndex++) {
            ScenarioAssignedRouteStops.AssignedStop assignedStop = assignedStops.get(stopIndex);
            boolean activeStop = routeProgress != null && activePlatformMarkerId == assignedStop.platformMarkerId();
            if (stopIndex == currentGlobalTargetIndex && activeStop && !routeProgress.dwelling()) {
                long legTicks = runTicks(routeProgress.remainingDistance(), cruiseSpeed, true);
                if (legTicks < 0L) {
                    return -1L;
                }

                totalTicks += legTicks;
            } else if (stopIndex > currentGlobalTargetIndex) {
                ScenarioAssignedRouteStops.AssignedStop previousStop = assignedStops.get(stopIndex - 1);
                long legTicks = runTicks(distanceBetweenStops(level, previousStop.platformMarker(), assignedStop.platformMarker()), cruiseSpeed, false);
                if (legTicks < 0L) {
                    return -1L;
                }

                totalTicks += legTicks;
            }

            if (stopIndex < arrivalStopIndex) {
                totalTicks += dwellTicks(assignedStop.platformMarker());
            }
        }

        return totalTicks;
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

    private static long dwellTicks(PlatformMarker platformMarker) {
        int dwellSeconds = platformMarker != null ? platformMarker.dwellSeconds() : ScenarioPlatformMarkerRegistry.defaultDwellSeconds();
        return Math.max(0, dwellSeconds) * 20L;
    }

    private static double currentSpeed(TrainEntity train) {
        if (train == null) {
            return 0.0;
        }

        return Math.abs(train.getSpeed());
    }

    private static double cruiseSpeed(TrainEntity train) {
        if (train == null) {
            return 30.0;
        }

        double maxSpeed = train.getDefinition().maxSpeedKmh();
        int currentSpeedLimit = train.getCurrentSpeedLimit();
        double limitedSpeed = currentSpeedLimit > 0 ? currentSpeedLimit : maxSpeed;
        return Math.max(12.0, Math.min(maxSpeed, limitedSpeed) * 0.72);
    }

    private static long runTicks(double distanceMeters, double cruiseSpeed, boolean activeStop) {
        if (!Double.isFinite(distanceMeters)) {
            return -1L;
        }

        double resolvedDistanceMeters = Math.max(0.0, distanceMeters);
        double resolvedCruiseSpeed = Math.max(1.0, cruiseSpeed);
        double motionTicks = resolvedDistanceMeters * 72.0 / resolvedCruiseSpeed;
        long stopPenaltyTicks = activeStop ? 160L : 320L;
        return (long) Math.ceil(motionTicks + stopPenaltyTicks);
    }

    private static double distanceBetweenStops(ServerLevel level, PlatformMarker firstStop, PlatformMarker secondStop) {
        if (level == null || firstStop == null || secondStop == null) {
            return Double.POSITIVE_INFINITY;
        }

        double directMarkerDistance = markerLength(firstStop) + markerLength(secondStop);
        double bestDistance = Double.POSITIVE_INFINITY;
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.startPoint(), secondStop.startPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.startPoint(), secondStop.endPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.endPoint(), secondStop.startPoint(), directMarkerDistance));
        bestDistance = Math.min(bestDistance, pathDistance(level, firstStop.endPoint(), secondStop.endPoint(), directMarkerDistance));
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

    private static Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId(ServerLevel level) {
        Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId = new HashMap<>();
        for (ScenarioNetworkRegistry.StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            for (Integer platformMarkerId : station.platformMarkerIds()) {
                stationsByPlatformMarkerId.put(platformMarkerId, station);
            }
        }

        return stationsByPlatformMarkerId;
    }

    private static String stationName(Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId, int platformMarkerId, String fallbackName) {
        ScenarioNetworkRegistry.StationDefinition station = stationsByPlatformMarkerId.get(platformMarkerId);
        return station != null ? station.displayName() : (fallbackName == null ? "" : fallbackName);
    }

    private record TimetableState(String routeKey, int startStopIndex, List<Long> arrivalTimesByStopIndex) {
        private long arrivalTimeMillis(int stopIndex) {
            if (stopIndex < 0 || stopIndex >= arrivalTimesByStopIndex.size()) {
                return -1L;
            }

            return arrivalTimesByStopIndex.get(stopIndex);
        }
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
        private final long estimatedArrivalTicks;
        private final boolean live;
        private final boolean boarding;
        private final int stopsAway;
        private final double currentSpeed;
        private final double cruiseSpeed;
        private final double remainingDistance;
        private final long dwellTicksRemaining;
        private final long scheduledArrivalTimeMillis;
        private final String serviceType;
        private final String serviceName;
        private final int serviceBackgroundColor;
        private final int serviceTextColor;

        private PlatformArrival(UUID consistId, UUID leadTrainId, UUID routeId, String routeName, int platformMarkerId, String platformName, String platformNumber, String platformStationName, String destinationStationName, long estimatedArrivalTicks, boolean live, boolean boarding, int stopsAway, double currentSpeed, double cruiseSpeed, double remainingDistance, long dwellTicksRemaining, long scheduledArrivalTimeMillis, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
            this.consistId = consistId;
            this.leadTrainId = leadTrainId;
            this.routeId = routeId;
            this.routeName = routeName == null ? "" : routeName;
            this.platformMarkerId = platformMarkerId;
            this.platformName = platformName == null ? "" : platformName;
            this.platformNumber = platformNumber == null ? "" : platformNumber;
            this.platformStationName = platformStationName == null ? "" : platformStationName;
            this.destinationStationName = destinationStationName == null ? "" : destinationStationName;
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
