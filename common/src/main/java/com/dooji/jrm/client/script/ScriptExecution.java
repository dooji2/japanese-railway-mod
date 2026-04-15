package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Collections;

public class ScriptExecution {
    private static final WeakHashMap<TrainEntity, ScriptState> states = new WeakHashMap<>();

    private final Map<String, Double> vars = new HashMap<>();
    private final Map<String, String> stringVars = new HashMap<>();
    private final Map<String, ObjTransform> transforms = new HashMap<>();
    private final Map<String, Float> emissive = new HashMap<>();
    private final Map<String, Integer> emissiveColors = new HashMap<>();
    private final Set<String> hiddenParts = new LinkedHashSet<>();
    private final Map<String, ObjTransform> transformsView = Collections.unmodifiableMap(transforms);
    private final Map<String, Float> emissiveView = Collections.unmodifiableMap(emissive);
    private final Map<String, Integer> emissiveColorsView = Collections.unmodifiableMap(emissiveColors);
    private final Set<String> hiddenPartsView = Collections.unmodifiableSet(hiddenParts);
    private final Map<String, List<String>> patternCache = new HashMap<>();
    private final ObjModel model;
    private final TrainEntity train;
    private String activeScriptId = "script";

    ScriptExecution(TrainEntity train, ObjModel model, float partialTicks) {
        this.train = train;
        this.model = model;
        initVars(train, partialTicks);
    }

    public Map<String, ObjTransform> transforms() {
        return transformsView;
    }

    public Map<String, Float> emissive() {
        return emissiveView;
    }

    public Map<String, Integer> emissiveColors() {
        return emissiveColorsView;
    }

    public Set<String> hiddenParts() {
        return hiddenPartsView;
    }

    public void setActiveScriptId(String scriptId) {
        if (scriptId != null && !scriptId.isBlank()) {
            activeScriptId = scriptId;
        }
    }

    private double getVar(String name) {
        return vars.getOrDefault(name, 0.0);
    }

    ScriptValue getValue(String name) {
        if (stringVars.containsKey(name)) {
            return ScriptValue.text(stringVars.get(name));
        }

        return ScriptValue.number(getVar(name));
    }

    ScriptValue getPropertyValue(List<String> path) {
        if (path == null || path.isEmpty()) {
            return ScriptValue.zero();
        }

        if (path.size() == 1) {
            return getValue(path.get(0));
        }

        if (!"train".equals(path.get(0)) || path.size() != 2) {
            return ScriptValue.zero();
        }

        return getTrainPropertyValue(path.get(1));
    }

    void setValue(String name, ScriptValue value) {
        if (value.text() != null) {
            stringVars.put(name, value.asText());
            vars.remove(name);
        } else {
            vars.put(name, value.asNumber());
            stringVars.remove(name);
        }
    }

    ScriptValue callFunction(String name, List<ScriptValue> args) {
        return switch (name) {
            case "min" -> ScriptValue.number(args.size() >= 2 ? Math.min(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0);
            case "max" -> ScriptValue.number(args.size() >= 2 ? Math.max(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0);
            case "abs" -> ScriptValue.number(args.size() >= 1 ? Math.abs(args.get(0).asNumber()) : 0.0);
            case "floor" -> ScriptValue.number(args.size() >= 1 ? Math.floor(args.get(0).asNumber()) : 0.0);
            case "ceil" -> ScriptValue.number(args.size() >= 1 ? Math.ceil(args.get(0).asNumber()) : 0.0);
            case "sqrt" -> ScriptValue.number(args.size() >= 1 ? Math.sqrt(Math.max(0.0, args.get(0).asNumber())) : 0.0);
            case "sin" -> ScriptValue.number(args.size() >= 1 ? Math.sin(args.get(0).asNumber()) : 0.0);
            case "cos" -> ScriptValue.number(args.size() >= 1 ? Math.cos(args.get(0).asNumber()) : 0.0);
            case "tan" -> ScriptValue.number(args.size() >= 1 ? Math.tan(args.get(0).asNumber()) : 0.0);
            case "lerp" -> ScriptValue.number(args.size() >= 3 ? args.get(0).asNumber() + (args.get(1).asNumber() - args.get(0).asNumber()) * args.get(2).asNumber() : 0.0);
            case "clamp" -> ScriptValue.number(args.size() >= 3 ? Mth.clamp(args.get(0).asNumber(), args.get(1).asNumber(), args.get(2).asNumber()) : 0.0);
            case "pow" -> ScriptValue.number(args.size() >= 2 ? Math.pow(args.get(0).asNumber(), args.get(1).asNumber()) : 0.0);
            default -> ScriptValue.zero();
        };
    }

    public void rotate(String pattern, ScriptAxis axis, double degrees) {
        if (degrees == 0.0) {
            return;
        }
        for (String part : resolvePattern(pattern)) {
            ObjModel.Bounds bounds = model.partBounds().get(part);
            if (bounds == null) {
                continue;
            }

            Vec3 pivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
            ObjTransform current = transforms.getOrDefault(part, new ObjTransform(Vec3.ZERO, Vec3.ZERO, pivot));
            Vec3 rot = current.rotationDeg();
            double rx = rot.x;
            double ry = rot.y;
            double rz = rot.z;
            switch (axis) {
                case X -> rx += degrees;
                case Y -> ry += degrees;
                case Z -> rz += degrees;
            }

            transforms.put(part, current.withRotation(new Vec3(rx, ry, rz)));
        }
    }

    public void offset(String pattern, double x, double y, double z) {
        if (x == 0.0 && y == 0.0 && z == 0.0) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            ObjModel.Bounds bounds = model.partBounds().get(part);
            if (bounds == null) {
                continue;
            }

            Vec3 pivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
            ObjTransform current = transforms.getOrDefault(part, new ObjTransform(Vec3.ZERO, Vec3.ZERO, pivot));
            Vec3 offset = current.offset();
            transforms.put(part, current.withOffset(new Vec3(offset.x + x, offset.y + y, offset.z + z)));
        }
    }

    public void emissive(String pattern, double value, Integer color) {
        float glow = (float) Mth.clamp(value, 0.0, 1.0);
        if (glow <= 0.0f) {
            return;
        }

        for (String part : resolvePattern(pattern)) {
            float current = emissive.getOrDefault(part, 0.0f);
            emissive.put(part, Math.max(current, glow));
            if (color != null) {
                emissiveColors.put(part, color & 0xFFFFFF);
            }
        }
    }

    public void setPartVisible(String pattern, boolean visible) {
        for (String part : resolvePattern(pattern)) {
            if (visible) {
                hiddenParts.remove(part);
            } else {
                hiddenParts.add(part);
            }
        }
    }

    public void log(String message) {
        logInternal(message);
    }

    void log(String message, ScriptValue value) {
        if (value == null) {
            logInternal(message);
            return;
        }

        logInternal(message + " " + value.asText());
    }

    void log(ScriptValue value) {
        if (value != null) {
            logInternal(value.asText());
        }
    }

    private List<String> resolvePattern(String pattern) {
        if (patternCache.containsKey(pattern)) {
            return patternCache.get(pattern);
        }

        Set<String> resolved = new LinkedHashSet<>();
        Map<String, ObjModel.Bounds> bounds = model.partBounds();
        boolean hasWildcard = pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
        if (!hasWildcard && bounds.containsKey(pattern)) {
            resolved.add(pattern);
        } else {
            for (String name : bounds.keySet()) {
                if (hasWildcard ? globMatch(pattern, name) : name.startsWith(pattern)) {
                    resolved.add(name);
                }
            }
        }

        List<String> resolvedParts = resolved.isEmpty() ? List.of() : List.copyOf(resolved);
        patternCache.put(pattern, resolvedParts);
        return resolvedParts;
    }

    private static boolean globMatch(String pattern, String value) {
        int patternIndex = 0;
        int valueIndex = 0;
        int starPatternIndex = -1;
        int matchedValueIndex = 0;
        while (valueIndex < value.length()) {
            if (patternIndex < pattern.length()) {
                char patternChar = pattern.charAt(patternIndex);
                if (patternChar == '?' || patternChar == value.charAt(valueIndex)) {
                    patternIndex++;
                    valueIndex++;
                    continue;
                }

                if (patternChar == '*') {
                    starPatternIndex = patternIndex++;
                    matchedValueIndex = valueIndex;
                    continue;
                }
            }

            if (starPatternIndex != -1) {
                patternIndex = starPatternIndex + 1;
                valueIndex = ++matchedValueIndex;
                continue;
            }

            return false;
        }

        while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
            patternIndex++;
        }

        return patternIndex == pattern.length();
    }

    private void initVars(TrainEntity train, float partialTicks) {
        vars.put("pi", Math.PI);
        vars.put("tau", Math.PI * 2.0);
        vars.put("time_sec", 0.0);
        vars.put("speed", 0.0);
        vars.put("speed_kmh", 0.0);
        vars.put("direction", 0.0);
        vars.put("reverser", 0.0);
        vars.put("door_left", 0.0);
        vars.put("door_right", 0.0);
        vars.put("door_left_target", 0.0);
        vars.put("door_right_target", 0.0);
        vars.put("door_count_left", 0.0);
        vars.put("door_count_right", 0.0);
        vars.put("distance", 0.0);
        vars.put("movement_dir", 0.0);
        vars.put("movement_distance", 0.0);
        vars.put("line_powered", 0.0);
        vars.put("driver_enabled", 0.0);
        vars.put("driver_running", 0.0);
        vars.put("loop_route", 0.0);
        vars.put("route_assigned", 0.0);
        vars.put("route_count", 0.0);
        vars.put("assigned_stop_count", 0.0);
        vars.put("global_target_index", 0.0);
        vars.put("current_route_index", 0.0);
        vars.put("current_route_stop_index", 0.0);
        vars.put("current_route_stop_count", 0.0);
        vars.put("current_route_stops_remaining", 0.0);
        vars.put("dwell_ticks_remaining", 0.0);
        vars.put("dwelling", 0.0);
        vars.put("remaining_distance", Double.POSITIVE_INFINITY);
        vars.put("next_signal_distance_m", Double.POSITIVE_INFINITY);
        vars.put("next_speed_limit_distance_m", Double.POSITIVE_INFINITY);
        vars.put("next_speed_limit_kmh", 0.0);
        vars.put("has_next_stop", 0.0);
        vars.put("stops_remaining", 0.0);
        vars.put("next_platform_marker_id", 0.0);
        vars.put("next_platform_dwell_sec", 0.0);
        vars.put("service_background_color", (double) ScenarioTrainDriverRegistry.defaultServiceBackgroundColor());
        vars.put("service_text_color", (double) ScenarioTrainDriverRegistry.defaultServiceTextColor());
        stringVars.put("service_type", "");
        stringVars.put("service_name", "");
        stringVars.put("current_route_name", "");
        stringVars.put("next_signal_aspect", "none");
        stringVars.put("target_platform_side", "auto");
        stringVars.put("target_station_name", "");
        stringVars.put("target_platform", "");
        stringVars.put("previous_station_name", "");
        stringVars.put("previous_platform", "");
        stringVars.put("next_station_name", "");
        stringVars.put("next_platform", "");
        stringVars.put("destination_station_name", "");
        stringVars.put("destination_platform", "");

        if (train == null || train.level() == null) {
            return;
        }

        double speed = train.getSpeed();
        double speedKmh = speed * 72.0;
        int reverser = train.getReverser();

        vars.put("speed", speed);
        vars.put("speed_kmh", speedKmh);
        vars.put("reverser", (double) reverser);
        vars.put("line_powered", train.isLinePowered() ? 1.0 : 0.0);

        int directionSign = 1;
        RailAnchor frontAnchor = null;

        Entity frontEntity = train.level().getEntity(train.getFrontBogieEntityId());
        Entity rearEntity = train.level().getEntity(train.getRearBogieEntityId());
        if (frontEntity instanceof TrainBogieEntity front && rearEntity instanceof TrainBogieEntity rear) {
            frontAnchor = front.getAnchor();
            Vec3 bodyForward = front.position().subtract(rear.position());
            Vec3 travelTangent = front.getTangent().add(rear.getTangent());
            if (travelTangent.lengthSqr() <= 1.0e-9) {
                travelTangent = front.getTangent();
            }

            if (bodyForward.lengthSqr() > 1.0e-9 && travelTangent.lengthSqr() > 1.0e-9) {
                directionSign = bodyForward.normalize().dot(travelTangent.normalize()) >= 0.0 ? 1 : -1;
            }
        }

        if (frontAnchor != null) {
            boolean increasingRawDistance = signalDirectionMatchesAts(train, frontAnchor);

            List<RailSignalRegistry.SignalDistance> upcomingSignals = RailSignalRegistry.get(train.level()).findUpcomingSignals(train.level(), frontAnchor, increasingRawDistance, 1, 100000.0);
            if (!upcomingSignals.isEmpty()) {
                RailSignalRegistry.SignalDistance nextSignal = upcomingSignals.get(0);
                vars.put("next_signal_distance_m", nextSignal.distanceMeters());
                stringVars.put("next_signal_aspect", nextSignal.aspect().name().toLowerCase());
            }

            List<RailSegmentRegistry.SpeedLimitDistance> upcomingSpeedLimits = RailSegmentRegistry.get(train.level()).findUpcomingSpeedLimits(train.level(), frontAnchor, increasingRawDistance, 1, 100000.0);
            if (!upcomingSpeedLimits.isEmpty()) {
                RailSegmentRegistry.SpeedLimitDistance nextSpeedLimit = upcomingSpeedLimits.get(0);
                vars.put("next_speed_limit_distance_m", nextSpeedLimit.distanceMeters());
                vars.put("next_speed_limit_kmh", (double) nextSpeedLimit.speedLimit());
            }
        }

        double movementStep = train.getDeltaMovement().length() * directionSign;
        vars.put("direction", (double) directionSign);
        vars.put("movement_dir", (double) directionSign);

        float doorLeft = Mth.lerp(partialTicks, train.getDoorLeftProgressO(), train.getDoorLeftProgress());
        float doorRight = Mth.lerp(partialTicks, train.getDoorRightProgressO(), train.getDoorRightProgress());

        vars.put("door_left", (double) smoothstep(doorLeft));
        vars.put("door_right", (double) smoothstep(doorRight));
        vars.put("door_left_target", train.isDoorLeftTargetOpen() ? 1.0 : 0.0);
        vars.put("door_right_target", train.isDoorRightTargetOpen() ? 1.0 : 0.0);

        TrainDefinition trainDefinition = train.getDefinition();
        if (trainDefinition != null && trainDefinition.doors() != null && !trainDefinition.doors().isEmpty()) {
            int leftDoorCount = 0;
            int rightDoorCount = 0;
            Map<String, ObjModel.Bounds> bounds = model.partBounds();
            for (TrainDoorPart part : trainDefinition.doors().parts()) {
                if (part.isEmpty()) {
                    continue;
                }

                int pairSize = part.pairSize();
                List<String> materials = part.materials();
                for (int materialIndex = 0; materialIndex < materials.size(); materialIndex += pairSize) {
                    int pairEnd = Math.min(materialIndex + pairSize, materials.size());
                    TrainDoorSide side = part.side();
                    if (side == TrainDoorSide.AUTO || side == TrainDoorSide.BOTH) {
                        double center = 0.0;
                        int counted = 0;
                        for (int pairIndex = materialIndex; pairIndex < pairEnd; pairIndex++) {
                            ObjModel.Bounds meshBounds = bounds.get(materials.get(pairIndex));
                            if (meshBounds == null) {
                                continue;
                            }

                            center += (meshBounds.minX() + meshBounds.maxX()) * 0.5;
                            counted++;
                        }

                        if (counted > 0) {
                            center /= counted;
                        }

                        side = center < 0.0 ? TrainDoorSide.LEFT : TrainDoorSide.RIGHT;
                    }

                    if (side == TrainDoorSide.LEFT) {
                        leftDoorCount++;
                    } else if (side == TrainDoorSide.RIGHT) {
                        rightDoorCount++;
                    }
                }
            }

            vars.put("door_count_left", (double) leftDoorCount);
            vars.put("door_count_right", (double) rightDoorCount);
        }

        long gameTime = train.level().getGameTime();
        double rawTime = (double)gameTime + (double)partialTicks;
        vars.put("time_sec", rawTime / 20.0);

        ScriptState state = states.computeIfAbsent(train, key -> new ScriptState(gameTime));
        long deltaTicks = gameTime - state.lastGameTime;
        if (deltaTicks < 0 || deltaTicks > 20) {
            deltaTicks = 0;
        }

        if (deltaTicks > 0) {
            state.distance += movementStep * deltaTicks;
            state.movementDistance += movementStep * deltaTicks;
            state.lastGameTime = gameTime;
        }

        double renderDistance = state.distance + movementStep * partialTicks;
        vars.put("distance", renderDistance);
        double renderMovementDistance = state.movementDistance + movementStep * partialTicks;
        vars.put("movement_distance", renderMovementDistance);

        UUID consistId = train.getConsistId();
        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(train.level()).state(consistId);
        vars.put("driver_enabled", scriptBool(driverState.enabled()));
        vars.put("driver_running", scriptBool(driverState.running()));
        vars.put("loop_route", scriptBool(driverState.loopRoute()));
        vars.put("service_background_color", (double) driverState.serviceBackgroundColor());
        vars.put("service_text_color", (double) driverState.serviceTextColor());
        stringVars.put("service_type", driverState.serviceType());
        stringVars.put("service_name", driverState.serviceName());

        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
        if (driverRuntime != null) {
            vars.put("global_target_index", (double) driverRuntime.globalTargetIndex());
            vars.put("dwell_ticks_remaining", (double) driverRuntime.dwellTicksRemaining());
            vars.put("dwelling", scriptBool(driverRuntime.dwelling()));
            vars.put("remaining_distance", driverRuntime.remainingDistance());
            stringVars.put("target_platform_side", driverRuntime.platformDoorSide() == null || driverRuntime.platformDoorSide().isBlank() ? "auto" : driverRuntime.platformDoorSide());
        }

        List<UUID> routeIds = ScenarioTrainRouteRegistry.get(train.level()).route(consistId);
        vars.put("route_assigned", scriptBool(!routeIds.isEmpty()));
        vars.put("route_count", (double) routeIds.size());
        if (routeIds.isEmpty()) {
            return;
        }

        Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById = new HashMap<>();
        for (ScenarioNetworkRegistry.RouteDefinition routeDefinition : ScenarioNetworkRegistry.get(train.level()).routes()) {
            routesById.put(routeDefinition.routeId(), routeDefinition);
        }

        Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> markersById = new HashMap<>();
        for (ScenarioPlatformMarkerRegistry.PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(train.level()).markers()) {
            markersById.put(platformMarker.markerId(), platformMarker);
        }

        List<ScenarioPlatformMarkerRegistry.PlatformMarker> assignedStops = new ArrayList<>();
        List<Integer> routeStopCounts = new ArrayList<>();
        for (UUID routeId : routeIds) {
            ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(routeId);
            if (routeDefinition == null) {
                continue;
            }

            int routeStopCount = 0;
            for (Integer platformMarkerId : routeDefinition.platformMarkerIds()) {
                ScenarioPlatformMarkerRegistry.PlatformMarker platformMarker = markersById.get(platformMarkerId);
                if (platformMarker != null) {
                    assignedStops.add(platformMarker);
                    routeStopCount++;
                }
            }

            routeStopCounts.add(routeStopCount);
        }

        vars.put("assigned_stop_count", (double) assignedStops.size());
        if (driverRuntime == null || assignedStops.isEmpty()) {
            return;
        }

        int targetIndex = Math.min(driverRuntime.globalTargetIndex(), assignedStops.size() - 1);
        ScenarioPlatformMarkerRegistry.PlatformMarker nextStop = assignedStops.get(targetIndex);
        vars.put("has_next_stop", 1.0);
        vars.put("stops_remaining", (double) Math.max(assignedStops.size() - targetIndex, 0));
        vars.put("next_platform_marker_id", (double) nextStop.markerId());
        vars.put("next_platform_dwell_sec", (double) nextStop.dwellSeconds());

        int routeBaseIndex = 0;
        for (int routeIndex = 0; routeIndex < routeStopCounts.size(); routeIndex++) {
            int routeStopCount = routeStopCounts.get(routeIndex);
            if (targetIndex < routeBaseIndex + routeStopCount) {
                int currentRouteStopIndex = targetIndex - routeBaseIndex;
                vars.put("current_route_index", (double) routeIndex);
                vars.put("current_route_stop_index", (double) currentRouteStopIndex);
                vars.put("current_route_stop_count", (double) routeStopCount);
                vars.put("current_route_stops_remaining", (double) Math.max(routeStopCount - currentRouteStopIndex, 0));
                if (routeIndex < routeIds.size()) {
                    ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(routeIds.get(routeIndex));
                    if (routeDefinition != null) {
                        stringVars.put("current_route_name", routeDefinition.displayName());
                    }
                }
                break;
            }

            routeBaseIndex += routeStopCount;
        }

        Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId = new HashMap<>();
        for (ScenarioNetworkRegistry.StationDefinition stationDefinition : ScenarioNetworkRegistry.get(train.level()).stations()) {
            for (Integer platformMarkerId : stationDefinition.platformMarkerIds()) {
                stationsByPlatformMarkerId.put(platformMarkerId, stationDefinition);
            }
        }

        fillStopStrings("target", targetIndex, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("previous", targetIndex - 1, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("next", targetIndex + 1, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("destination", assignedStops.size() - 1, assignedStops, stationsByPlatformMarkerId);
    }

    private ScriptValue getTrainPropertyValue(String name) {
        if (train == null || train.level() == null) {
            return ScriptValue.zero();
        }

        return switch (name) {
            case "speed_kmh" -> ScriptValue.number(train.getSpeed() * 72.0);
            case "time_sec" -> ScriptValue.number(getVar("time_sec"));
            case "distance" -> ScriptValue.number(getVar("distance"));
            case "position_x" -> ScriptValue.number(train.getX());
            case "position_y" -> ScriptValue.number(train.getY());
            case "position_z" -> ScriptValue.number(train.getZ());
            case "yaw_deg" -> ScriptValue.number(train.getYRot());
            case "reverser" -> ScriptValue.number(train.getReverser());
            case "throttle_notch", "notch" -> ScriptValue.number(train.getThrottleNotch());
            case "max_notch" -> ScriptValue.number(train.getMaxNotchForSounds());
            case "max_brake_notch" -> ScriptValue.number(train.getMaxBrakeNotch());
            case "emergency_brake_notch" -> ScriptValue.number(train.getEmergencyBrakeNotch());
            case "current_speed_limit", "speed_limit" -> ScriptValue.number(train.getCurrentSpeedLimit());
            case "ats_state" -> ScriptValue.number(train.getAtsState());
            case "ats_p_pattern_target_speed_kmh" -> ScriptValue.number(train.getAtsPPatternTargetSpeedKmh());
            case "ats_p_pattern_distance_m" -> ScriptValue.number(train.getAtsPPatternDistanceM());
            case "ats_p_service_pattern_speed_kmh" -> ScriptValue.number(train.getAtsPServicePatternSpeedKmh());
            case "ats_p_emergency_pattern_speed_kmh" -> ScriptValue.number(train.getAtsPEmergencyPatternSpeedKmh());
            case "ats_p_pattern_source" -> ScriptValue.number(train.getAtsPPatternSource());
            case "ats_p_service_active" -> ScriptValue.number(scriptBool(train.isAtsPServiceBrakeActive()));
            case "ats_p_emergency_active" -> ScriptValue.number(scriptBool(train.isAtsPEmergencyActive()));
            case "ats_acknowledge_remaining_sec" -> ScriptValue.number(train.getAtsAcknowledgeRemainingSec());
            case "brake_cylinder_kpa" -> ScriptValue.number(train.getBrakeCylinderKpa());
            case "main_reservoir_kpa" -> ScriptValue.number(train.getMainReservoirKpa());
            case "brake_pipe_kpa" -> ScriptValue.number(train.getBrakePipeKpa());
            case "brake_pipe_ref_kpa" -> ScriptValue.number(train.getBrakePipeRefKpa());
            case "line_current_a" -> ScriptValue.number(train.getLineCurrentA());
            case "brake_cylinder_mode" -> ScriptValue.number(train.getBrakeCylinderMode().ordinal());
            case "compressor_active" -> ScriptValue.number(scriptBool(train.isCompressorActive()));
            case "line_powered" -> ScriptValue.number(scriptBool(train.isLinePowered()));
            case "door_left" -> ScriptValue.number(getVar("door_left"));
            case "door_right" -> ScriptValue.number(getVar("door_right"));
            case "door_left_target" -> ScriptValue.number(scriptBool(train.isDoorLeftTargetOpen()));
            case "door_right_target" -> ScriptValue.number(scriptBool(train.isDoorRightTargetOpen()));
            case "door_count_left" -> ScriptValue.number(getVar("door_count_left"));
            case "door_count_right" -> ScriptValue.number(getVar("door_count_right"));
            case "pantograph_raised" -> ScriptValue.number(scriptBool(train.isPantographRaised()));
            case "driver_enabled" -> ScriptValue.number(getVar("driver_enabled"));
            case "driver_running" -> ScriptValue.number(getVar("driver_running"));
            case "loop_route" -> ScriptValue.number(getVar("loop_route"));
            case "route_assigned" -> ScriptValue.number(getVar("route_assigned"));
            case "route_count" -> ScriptValue.number(getVar("route_count"));
            case "assigned_stop_count" -> ScriptValue.number(getVar("assigned_stop_count"));
            case "global_target_index" -> ScriptValue.number(getVar("global_target_index"));
            case "current_route_index" -> ScriptValue.number(getVar("current_route_index"));
            case "current_route_stop_index" -> ScriptValue.number(getVar("current_route_stop_index"));
            case "current_route_stop_count" -> ScriptValue.number(getVar("current_route_stop_count"));
            case "current_route_stops_remaining" -> ScriptValue.number(getVar("current_route_stops_remaining"));
            case "dwell_ticks_remaining" -> ScriptValue.number(getVar("dwell_ticks_remaining"));
            case "dwelling" -> ScriptValue.number(getVar("dwelling"));
            case "remaining_distance" -> ScriptValue.number(getVar("remaining_distance"));
            case "next_signal_distance_m" -> ScriptValue.number(getVar("next_signal_distance_m"));
            case "next_speed_limit_distance_m" -> ScriptValue.number(getVar("next_speed_limit_distance_m"));
            case "next_speed_limit_kmh" -> ScriptValue.number(getVar("next_speed_limit_kmh"));
            case "has_next_stop" -> ScriptValue.number(getVar("has_next_stop"));
            case "stops_remaining" -> ScriptValue.number(getVar("stops_remaining"));
            case "next_platform_marker_id" -> ScriptValue.number(getVar("next_platform_marker_id"));
            case "next_platform_dwell_sec" -> ScriptValue.number(getVar("next_platform_dwell_sec"));
            case "service_background_color" -> ScriptValue.number(getVar("service_background_color"));
            case "service_text_color" -> ScriptValue.number(getVar("service_text_color"));
            case "service_type" -> ScriptValue.text(stringVars.getOrDefault("service_type", ""));
            case "service_name" -> ScriptValue.text(stringVars.getOrDefault("service_name", ""));
            case "current_route_name" -> ScriptValue.text(stringVars.getOrDefault("current_route_name", ""));
            case "next_signal_aspect" -> ScriptValue.text(stringVars.getOrDefault("next_signal_aspect", "none"));
            case "target_platform_side" -> ScriptValue.text(stringVars.getOrDefault("target_platform_side", "auto"));
            case "target_station_name" -> ScriptValue.text(stringVars.getOrDefault("target_station_name", ""));
            case "target_platform" -> ScriptValue.text(stringVars.getOrDefault("target_platform", ""));
            case "previous_station_name" -> ScriptValue.text(stringVars.getOrDefault("previous_station_name", ""));
            case "previous_platform" -> ScriptValue.text(stringVars.getOrDefault("previous_platform", ""));
            case "next_station_name" -> ScriptValue.text(stringVars.getOrDefault("next_station_name", ""));
            case "next_platform" -> ScriptValue.text(stringVars.getOrDefault("next_platform", ""));
            case "destination_station_name" -> ScriptValue.text(stringVars.getOrDefault("destination_station_name", ""));
            case "destination_platform" -> ScriptValue.text(stringVars.getOrDefault("destination_platform", ""));
            default -> ScriptValue.zero();
        };
    }

    private void fillStopStrings(String prefix, int stopIndex, List<ScenarioPlatformMarkerRegistry.PlatformMarker> assignedStops, Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId) {
        if (stopIndex < 0 || stopIndex >= assignedStops.size()) {
            return;
        }

        ScenarioPlatformMarkerRegistry.PlatformMarker stop = assignedStops.get(stopIndex);
        String stationName = stop.displayName();
        ScenarioNetworkRegistry.StationDefinition stationDefinition = stationsByPlatformMarkerId.get(stop.markerId());
        if (stationDefinition != null) {
            stationName = stationDefinition.displayName();
        }

        stringVars.put(prefix + "_station_name", stationName == null ? "" : stationName);
        stringVars.put(prefix + "_platform", stop.platformNumber() == null ? "" : stop.platformNumber());
    }

    private void logInternal(String message) {
        if (message == null) {
            return;
        }
        
        Constants.LOGGER.info("[JRM Scripting] ({}) {}", activeScriptId, message);
    }

    private static float smoothstep(float value) {
        float clamped = Mth.clamp(value, 0.0f, 1.0f);
        return clamped * clamped * (3.0f - 2.0f * clamped);
    }

    private static double scriptBool(boolean value) {
        return value ? 1.0 : 0.0;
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

    private static class ScriptState {
        private long lastGameTime;
        private double distance;
        private double movementDistance;

        private ScriptState(long gameTime) {
            this.lastGameTime = gameTime;
        }
    }
}
