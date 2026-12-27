package com.dooji.jrm.api;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPidsArrivalsService;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class JRMApi {
    private static final Map<String, CompatibleModule> clientModules = new LinkedHashMap<>();
    private static final Map<String, CompatibleModule> serverModules = new LinkedHashMap<>();
    private static final Map<String, CompatibleModule> syncedServerModules = new LinkedHashMap<>();

    private JRMApi() {
    }

    static void addClientCompatibleModule(CompatibleModule module) {
        clientModules.put(module.modId(), module);
    }

    static void addServerCompatibleModule(CompatibleModule module) {
        serverModules.put(module.modId(), module);
    }

    static List<CompatibleModule> serverCompatibleModules() {
        return List.copyOf(serverModules.values());
    }

    static void setSyncedServerCompatibleModules(List<CompatibleModule> modules) {
        syncedServerModules.clear();

        for (CompatibleModule module : modules) {
            if (module == null || module.modId() == null || module.modId().isBlank()) {
                continue;
            }

            syncedServerModules.put(module.modId(), module);
        }
    }

    static List<CompatibleModule> compatibleModules() {
        if (syncedServerModules.isEmpty()) {
            return List.copyOf(clientModules.values());
        }

        Map<String, CompatibleModule> mergedModules = new LinkedHashMap<>(syncedServerModules);
        for (CompatibleModule module : clientModules.values()) {
            mergedModules.putIfAbsent(module.modId(), module);
        }

        return List.copyOf(mergedModules.values());
    }

    static String railKey(BlockPos startPos, BlockPos endPos) {
        if (startPos == null || endPos == null) {
            return "";
        }

        return Long.toUnsignedString(RailSegmentIndex.pairKey(startPos, endPos));
    }

    static List<Rail> serverRails(Level level) {
        return railsSnapshot(RailNetworkRegistry.get(level).allSegments());
    }

    static List<Rail> clientRails(Level level) {
        List<RailSegment> railSegments = RailClientSegmentCache.allSegments(level);
        return railsSnapshot(railSegments);
    }

    static List<Train> serverTrains(Level level) {
        return TrainSnapshotRegistry.get(level).trains();
    }

    static List<Train> clientTrains(Level level) {
        return TrainSnapshotRegistry.get(level).trains();
    }

    static Train train(TrainEntity train) {
        return TrainSnapshotRegistry.snapshot(train);
    }

    static Train serverTrain(Level level, UUID trainId) {
        if (level == null || trainId == null) {
            return null;
        }

        return TrainSnapshotRegistry.get(level).train(trainId);
    }

    static Train clientTrain(Level level, UUID trainId) {
        if (level == null || trainId == null) {
            return null;
        }

        return TrainSnapshotRegistry.get(level).train(trainId);
    }

    static List<Station> stations(Level level) {
        List<Station> stations = new ArrayList<>();
        for (ScenarioNetworkRegistry.StationDefinition station : ScenarioNetworkRegistry.get(level).stations()) {
            stations.add(new Station(
                    station.stationId(),
                    station.displayName(),
                    List.copyOf(station.platformMarkerIds()),
                    point(station.teleportPosition())
            ));
        }

        return List.copyOf(stations);
    }

    static List<Route> routes(Level level) {
        Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platformsById = platformsById(level);
        List<Route> routes = new ArrayList<>();
        for (ScenarioNetworkRegistry.RouteDefinition route : ScenarioNetworkRegistry.get(level).routes()) {
            List<ScenarioMarkerPaths.PathSection> sections = new ArrayList<>();
            ScenarioMarkerPaths.SegmentPoint previousPoint = null;

            for (Integer platformId : route.platformMarkerIds()) {
                ScenarioPlatformMarkerRegistry.PlatformMarker platform = platformsById.get(platformId);
                if (platform == null) {
                    continue;
                }

                ScenarioMarkerPaths.SegmentPoint point = ScenarioRailPathing.midpoint(platform.pathSections());
                if (point == null) {
                    point = platform.startPoint();
                }

                if (point == null) {
                    point = platform.endPoint();
                }

                if (point == null || point.railSegment() == null) {
                    continue;
                }

                if (previousPoint != null && previousPoint.railSegment() != null) {
                    sections.addAll(ScenarioRailPathing.buildPathSections(
                            level,
                            previousPoint.railSegment(),
                            previousPoint.distanceAlong(),
                            point.railSegment(),
                            point.distanceAlong()
                    ));
                }

                previousPoint = point;
            }

            routes.add(new Route(
                    route.routeId(),
                    route.displayName(),
                    List.copyOf(route.platformMarkerIds()),
                    paths(sections)
            ));
        }

        return List.copyOf(routes);
    }

    static List<Platform> platforms(Level level) {
        List<Platform> platforms = new ArrayList<>();
        for (ScenarioPlatformMarkerRegistry.PlatformMarker platform : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            platforms.add(new Platform(
                    platform.markerId(),
                    platform.displayName(),
                    platform.platformNumber(),
                    platform.dwellSeconds(),
                    platform.minDwellSeconds(),
                    platform.stopOffsetMeters(),
                    paths(platform.pathSections()),
                    paths(platform.leftStopAreaSections()),
                    paths(platform.rightStopAreaSections()),
                    railPoint(platform.startPoint()),
                    railPoint(platform.endPoint())
            ));
        }

        return List.copyOf(platforms);
    }

    static List<Siding> sidings(Level level) {
        List<Siding> sidings = new ArrayList<>();
        for (ScenarioSidingMarkerRegistry.SidingMarker siding : ScenarioSidingMarkerRegistry.get(level).markers()) {
            sidings.add(new Siding(
                    siding.markerId(),
                    siding.displayName(),
                    paths(siding.pathSections()),
                    railPoint(siding.startPoint()),
                    railPoint(siding.endPoint())
            ));
        }

        return List.copyOf(sidings);
    }

    static List<Service> services(Level level) {
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(level);
        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById = routesById(level);
        Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platformsById = platformsById(level);
        Map<Integer, ScenarioSidingMarkerRegistry.SidingMarker> sidingsById = sidingsById(level);

        Set<UUID> consistIds = new LinkedHashSet<>();
        consistIds.addAll(routeRegistry.consistIds());
        consistIds.addAll(driverRegistry.consistIds());

        List<Service> services = new ArrayList<>();
        for (UUID consistId : consistIds) {
            ScenarioTrainDriverRegistry.DriverState state = driverRegistry.state(consistId);
            ScenarioTrainDriverRegistry.DriverRuntime runtime = state.runtime();
            List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries = routeRegistry.taskEntries(consistId);
            List<Target> targets = targets(taskEntries, routesById, platformsById, sidingsById);
            int globalTargetIndex = runtime == null ? -1 : runtime.globalTargetIndex();
            Target target = globalTargetIndex >= 0 && globalTargetIndex < targets.size() ? targets.get(globalTargetIndex) : null;
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = target != null ? taskEntries.get(target.taskIndex()) : null;
            services.add(new Service(
                    consistId,
                    tasks(taskEntries),
                    targets,
                    state.enabled(),
                    state.manualScheduleActive(),
                    state.loopRoute(),
                    state.operationNumber(),
                    taskEntry == null ? ScenarioTrainRouteRegistry.defaultServiceType() : taskEntry.serviceType(),
                    taskEntry == null ? ScenarioTrainRouteRegistry.defaultServiceName() : taskEntry.serviceName(),
                    taskEntry == null ? ScenarioTrainRouteRegistry.defaultServiceBackgroundColor() : taskEntry.serviceBackgroundColor(),
                    taskEntry == null ? ScenarioTrainRouteRegistry.defaultServiceTextColor() : taskEntry.serviceTextColor(),
                    globalTargetIndex,
                    runtime != null && runtime.dwelling(),
                    runtime == null ? 0L : runtime.dwellTicksRemaining(),
                    runtime == null ? 0L : runtime.delayTicks()
            ));
        }

        return List.copyOf(services);
    }

    private static List<Rail> railsSnapshot(List<RailSegment> railSegments) {
        List<Rail> rails = new ArrayList<>(railSegments.size());
        for (RailSegment railSegment : railSegments) {
            rails.add(railSnapshot(railSegment));
        }

        return List.copyOf(rails);
    }

    private static List<Target> targets(
            List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries,
            Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById,
            Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platformsById,
            Map<Integer, ScenarioSidingMarkerRegistry.SidingMarker> sidingsById
    ) {
        if (taskEntries.isEmpty()) {
            return List.of();
        }

        List<Target> targets = new ArrayList<>();
        for (int taskIndex = 0; taskIndex < taskEntries.size(); taskIndex++) {
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = taskEntries.get(taskIndex);
            switch (taskEntry.type()) {
                case ROUTE -> addRouteTargets(targets, taskIndex, taskEntry, routesById, platformsById);
                case GO_TO_DEPOT, RETURN_TO_DEPOT -> addSidingTarget(targets, taskIndex, taskEntry, sidingsById);
            }
        }

        return List.copyOf(targets);
    }

    private static void addRouteTargets(
            List<Target> targets,
            int taskIndex,
            ScenarioTrainRouteRegistry.TaskEntry taskEntry,
            Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById,
            Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platformsById
    ) {
        ScenarioNetworkRegistry.RouteDefinition route = routesById.get(taskEntry.routeId());
        if (route == null) {
            return;
        }

        boolean scheduledStart = true;
        for (Integer platformId : route.platformMarkerIds()) {
            ScenarioPlatformMarkerRegistry.PlatformMarker platform = platformsById.get(platformId);
            if (platform == null) {
                continue;
            }

            targets.add(new Target(
                    "platform",
                    taskIndex,
                    scheduledStart,
                    taskEntry.scheduledMinutes(),
                    route.routeId(),
                    route.displayName(),
                    platform.markerId(),
                    platform.displayName(),
                    paths(platform.pathSections()),
                    railPoint(platform.startPoint()),
                    railPoint(platform.endPoint()),
                    platform.dwellSeconds(),
                    platform.stopOffsetMeters()
            ));

            scheduledStart = false;
        }
    }

    private static void addSidingTarget(
            List<Target> targets,
            int taskIndex,
            ScenarioTrainRouteRegistry.TaskEntry taskEntry,
            Map<Integer, ScenarioSidingMarkerRegistry.SidingMarker> sidingsById
    ) {
        ScenarioSidingMarkerRegistry.SidingMarker siding = sidingsById.get(taskEntry.sidingMarkerId());
        if (siding == null) {
            return;
        }

        targets.add(new Target(
                "siding",
                taskIndex,
                false,
                0,
                null,
                "",
                siding.markerId(),
                siding.displayName(),
                paths(siding.pathSections()),
                railPoint(siding.startPoint()),
                railPoint(siding.endPoint()),
                0,
                0.0
        ));
    }

    private static List<Task> tasks(List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries) {
        if (taskEntries.isEmpty()) {
            return List.of();
        }

        List<Task> tasks = new ArrayList<>(taskEntries.size());
        for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : taskEntries) {
            tasks.add(new Task(
                    taskEntry.type().name().toLowerCase(Locale.ROOT),
                    taskEntry.routeId(),
                    normalizeText(taskEntry.normalizedTimeText()),
                    taskEntry.sidingMarkerId(),
                    taskEntry.scheduledMinutes(),
                    taskEntry.serviceType(),
                    taskEntry.serviceName(),
                    taskEntry.serviceBackgroundColor(),
                    taskEntry.serviceTextColor()
            ));
        }

        return List.copyOf(tasks);
    }

    private static Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById(Level level) {
        Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routes = new HashMap<>();
        for (ScenarioNetworkRegistry.RouteDefinition route : ScenarioNetworkRegistry.get(level).routes()) {
            routes.put(route.routeId(), route);
        }

        return routes;
    }

    private static Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platformsById(Level level) {
        Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> platforms = new HashMap<>();
        for (ScenarioPlatformMarkerRegistry.PlatformMarker platform : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            platforms.put(platform.markerId(), platform);
        }

        return platforms;
    }

    private static Map<Integer, ScenarioSidingMarkerRegistry.SidingMarker> sidingsById(Level level) {
        Map<Integer, ScenarioSidingMarkerRegistry.SidingMarker> sidings = new HashMap<>();
        for (ScenarioSidingMarkerRegistry.SidingMarker siding : ScenarioSidingMarkerRegistry.get(level).markers()) {
            sidings.put(siding.markerId(), siding);
        }

        return sidings;
    }

    private static List<Path> paths(List<ScenarioMarkerPaths.PathSection> sections) {
        List<Path> paths = new ArrayList<>(sections.size());
        for (ScenarioMarkerPaths.PathSection section : sections) {
            RailSegment rail = section.railSegment();
            paths.add(new Path(
                    railKey(rail.startPos(), rail.endPos()),
                    rail.startPos(),
                    rail.endPos(),
                    section.startDistanceAlong(),
                    section.endDistanceAlong()
            ));
        }

        return List.copyOf(paths);
    }

    static List<Arrival> arrivals(List<ScenarioPidsArrivalsService.PlatformArrival> arrivals) {
        List<Arrival> results = new ArrayList<>(arrivals.size());
        for (ScenarioPidsArrivalsService.PlatformArrival arrival : arrivals) {
            results.add(new Arrival(
                    arrival.getConsistId(),
                    arrival.getLeadTrainId(),
                    arrival.getRouteId(),
                    arrival.getRouteName(),
                    arrival.getPlatformMarkerId(),
                    arrival.getPlatformName(),
                    arrival.getPlatformNumber(),
                    arrival.getPlatformStationName(),
                    arrival.getDestinationStationName(),
                    arrival.getEstimatedArrivalTicks(),
                    arrival.isLive(),
                    arrival.isBoarding(),
                    arrival.getStopsAway(),
                    arrival.getCurrentSpeed(),
                    arrival.getCruiseSpeed(),
                    arrival.getRemainingDistance(),
                    arrival.getDwellTicksRemaining(),
                    arrival.getScheduledArrivalTimeMillis(),
                    arrival.getServiceType(),
                    arrival.getServiceName(),
                    arrival.getServiceBackgroundColor(),
                    arrival.getServiceTextColor()
            ));
        }

        return List.copyOf(results);
    }

    private static RailPoint railPoint(ScenarioMarkerPaths.SegmentPoint point) {
        if (point == null || point.railSegment() == null) {
            return null;
        }

        RailSegment rail = point.railSegment();
        RailTrace trace = RailTrace.build(rail, RailTrace.sampleCount(rail));
        double distance = point.distanceAlong();
        double progress = trace.length() <= 1.0e-9 ? 0.0 : Math.clamp(distance / trace.length(), 0.0, 1.0);
        return new RailPoint(
                railKey(rail.startPos(), rail.endPos()),
                rail.startPos(),
                rail.endPos(),
                distance,
                progress,
                point(trace.pointAtDistance(distance))
        );
    }

    private static Rail railSnapshot(RailSegment rail) {
        RailTrace trace = RailTrace.build(rail, RailTrace.sampleCount(rail));
        List<Point> polyline = new ArrayList<>(trace.points().length);
        for (Vec3 point : trace.points()) {
            polyline.add(point(point));
        }

        return new Rail(
                railKey(rail.startPos(), rail.endPos()),
                rail.startPos(),
                rail.endPos(),
                List.copyOf(polyline),
                trace.length()
        );
    }

    private static Point point(Vec3 point) {
        return point == null ? null : new Point(point.x, point.y, point.z);
    }

    private static String normalizeText(String value) {
        return value == null ? "" : value;
    }
}
