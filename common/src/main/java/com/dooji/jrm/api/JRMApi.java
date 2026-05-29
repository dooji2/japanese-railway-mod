package com.dooji.jrm.api;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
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

public final class JRMApi {
    private static final Map<String, CompatibleModule> compatibleModulesById = new LinkedHashMap<>();

    private JRMApi() {
    }

    public static void registerCompatibleModule(String modId, String name, String description, String iconPath) {
        if (modId == null) {
            return;
        }

        String normalizedModId = modId.trim();
        if (normalizedModId.isEmpty()) {
            return;
        }

        if (Constants.MOD_ID.equals(normalizedModId)) {
            return;
        }

        String normalizedName = name == null ? normalizedModId : name.trim();
        if (normalizedName.isEmpty()) {
            normalizedName = normalizedModId;
        }

        CompatibleModule module = new CompatibleModule(normalizedModId, normalizedName, normalizeText(description), normalizeText(iconPath));
        compatibleModulesById.put(normalizedModId, module);
    }

    public static Snapshot snapshot(Level level) {
        return new Snapshot(
                rails(level),
                trains(level),
                stations(level),
                routes(level),
                platforms(level),
                sidings(level),
                services(level)
        );
    }

    static List<CompatibleModule> compatibleModules() {
        return List.copyOf(compatibleModulesById.values());
    }

    public static String railKey(BlockPos startPos, BlockPos endPos) {
        if (startPos == null || endPos == null) {
            return "";
        }

        return Long.toUnsignedString(RailSegmentIndex.pairKey(startPos, endPos));
    }

    public static List<Rail> rails(Level level) {
        List<RailSegment> railSegments = RailClientSegmentCache.allSegments(level);
        if (railSegments.isEmpty()) {
            railSegments = RailNetworkRegistry.get(level).allSegments();
        }

        List<Rail> rails = new ArrayList<>(railSegments.size());
        for (RailSegment railSegment : railSegments) {
            rails.add(railSnapshot(railSegment));
        }

        return List.copyOf(rails);
    }

    public static List<Train> trains(Level level) {
        AABB area = new AABB(-3.0E7, level.getMinBuildHeight(), -3.0E7, 3.0E7, level.getMaxBuildHeight(), 3.0E7);
        List<Train> trains = new ArrayList<>();
        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, area)) {
            Train snapshotTrain = trainSnapshot(train);
            if (snapshotTrain != null) {
                trains.add(snapshotTrain);
            }
        }

        return List.copyOf(trains);
    }

    public static Train train(TrainEntity train) {
        return trainSnapshot(train);
    }

    public static Train train(Level level, UUID trainId) {
        if (level == null || trainId == null) {
            return null;
        }

        AABB area = new AABB(-3.0E7, level.getMinBuildHeight(), -3.0E7, 3.0E7, level.getMaxBuildHeight(), 3.0E7);
        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, area, candidate -> trainId.equals(candidate.getUUID()))) {
            return train(train);
        }

        return null;
    }

    public static List<Station> stations(Level level) {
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

    public static List<Route> routes(Level level) {
        List<Route> routes = new ArrayList<>();
        for (ScenarioNetworkRegistry.RouteDefinition route : ScenarioNetworkRegistry.get(level).routes()) {
            routes.add(new Route(route.routeId(), route.displayName(), List.copyOf(route.platformMarkerIds())));
        }

        return List.copyOf(routes);
    }

    public static List<Platform> platforms(Level level) {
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

    public static List<Siding> sidings(Level level) {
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

    public static List<Service> services(Level level) {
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
            services.add(new Service(
                    consistId,
                    tasks(taskEntries),
                    targets(taskEntries, routesById, platformsById, sidingsById),
                    state.enabled(),
                    state.manualScheduleActive(),
                    state.loopRoute(),
                    state.serviceType(),
                    state.serviceName(),
                    state.serviceBackgroundColor(),
                    state.serviceTextColor(),
                    runtime == null ? -1 : runtime.globalTargetIndex(),
                    runtime != null && runtime.dwelling(),
                    runtime == null ? 0L : runtime.dwellTicksRemaining(),
                    runtime == null ? 0L : runtime.delayTicks()
            ));
        }

        return List.copyOf(services);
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
                    taskEntry.scheduledMinutes()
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
        if (sections.isEmpty()) {
            return List.of();
        }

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

    private static Train trainSnapshot(TrainEntity train) {
        RailAnchor anchor = train.getAnchor();
        if (anchor == null || anchor.railSegment() == null) {
            return null;
        }

        RailSegment rail = anchor.railSegment();
        RailTrace trace = RailTrace.build(rail, RailTrace.sampleCount(rail));
        double distance = anchor.distanceAlong();
        double progress = trace.length() <= 1.0e-9 ? 0.0 : Math.clamp(distance / trace.length(), 0.0, 1.0);
        TrainDefinition definition = train.getDefinition();

        return new Train(
                train.getUUID(),
                TrainConsistManager.getConsistId(train),
                train.getTrainType(),
                railKey(rail.startPos(), rail.endPos()),
                distance,
                progress,
                point(trace.pointAtDistance(distance)),
                point(train.getRailDirection()),
                train.getSpeed() * 20.0,
                definition == null ? 0.0 : definition.bodyLength(),
                hasDriverSeat(definition)
        );
    }

    private static boolean hasDriverSeat(TrainDefinition definition) {
        if (definition == null || definition.seats() == null) {
            return false;
        }

        for (TrainSeatDefinition seat : definition.seats()) {
            if (seat.isDriver()) {
                return true;
            }
        }

        return false;
    }

    private static Point point(Vec3 point) {
        return point == null ? null : new Point(point.x, point.y, point.z);
    }

    private static String normalizeText(String value) {
        return value == null ? "" : value;
    }
}
