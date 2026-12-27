package com.dooji.jrm.client.script;

import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ScriptTrainSyncPayload;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.script.TrainScriptValue;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class ScriptTrainData {
    private static final WeakHashMap<TrainEntity, Map<String, ScriptState>> statesByTrain = new WeakHashMap<>();
    private static final Map<UUID, Map<String, ScriptTrainSyncPayload.ScriptVar>> scriptVarsByTrain = new HashMap<>();

    private final TrainEntity train;
    private final TrainBogieEntity bogie;
    private final ObjModel model;
    private final Map<String, Double> vars;
    private final Map<String, String> stringVars;
    private final Map<PathWindow, ScriptPathData> pathDataByWindow = new HashMap<>();
    private float partialTicks;
    private TrainBogieEntity frontBogie;
    private TrainBogieEntity rearBogie;
    private List<RouteStopData> currentRouteStops = List.of();
    private List<RouteStopData> routeStops = List.of();

    ScriptTrainData(TrainEntity train, TrainBogieEntity bogie, ObjModel model, Map<String, Double> vars, Map<String, String> stringVars) {
        this.train = train;
        this.bogie = bogie;
        this.model = model;
        this.vars = vars;
        this.stringVars = stringVars;
    }

    void init(float partialTicks) {
        this.partialTicks = partialTicks;
        vars.put("pi", Math.PI);
        vars.put("tau", Math.PI * 2.0);
        vars.put("time_sec", 0.0);
        vars.put("system_time_sec", 0.0);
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
        vars.put("car_count", 1.0);
        vars.put("lead_index", 0.0);
        vars.put("distance", 0.0);
        vars.put("movement_dir", 0.0);
        vars.put("movement_distance", 0.0);
        vars.put("line_powered", 0.0);
        vars.put("pantograph_progress", 0.0);
        vars.put("interior_lights", 0.0);
        vars.put("head_lights_on", 0.0);
        vars.put("tail_lights_on", 0.0);
        vars.put("head_lights", 0.0);
        vars.put("tail_lights", 0.0);
        vars.put("service_brake_decel_kmh_per_sec", 0.0);
        vars.put("brake_cylinder_service_max_kpa", 0.0);
        vars.put("brake_cylinder_emergency_max_kpa", 0.0);
        vars.put("brake_pipe_normal_kpa", 0.0);
        vars.put("front_head_lights", 0.0);
        vars.put("rear_head_lights", 0.0);
        vars.put("front_tail_lights", 0.0);
        vars.put("rear_tail_lights", 0.0);
        vars.put("consist_front", 0.0);
        vars.put("consist_rear", 0.0);
        vars.put("driver_enabled", 0.0);
        vars.put("driver_running", 0.0);
        vars.put("driver_use_rear_anchor", 0.0);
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
        vars.put("target_scheduled_arrival_time_ms", -1.0);
        vars.put("next_signal_distance_m", Double.POSITIVE_INFINITY);
        vars.put("next_speed_limit_distance_m", Double.POSITIVE_INFINITY);
        vars.put("next_speed_limit_kmh", 0.0);
        vars.put("has_next_stop", 0.0);
        vars.put("stops_remaining", 0.0);
        vars.put("next_platform_marker_id", 0.0);
        vars.put("next_platform_dwell_sec", 0.0);
        vars.put("onboard_passenger_count", 0.0);
        vars.put("service_background_color", (double) ScenarioTrainRouteRegistry.defaultServiceBackgroundColor());
        vars.put("service_text_color", (double) ScenarioTrainRouteRegistry.defaultServiceTextColor());
        stringVars.put("service_type", "");
        stringVars.put("service_name", "");
        stringVars.put("operation_number", "");
        stringVars.put("model_id", "");
        stringVars.put("current_route_name", "");
        stringVars.put("next_signal_aspect", "none");
        stringVars.put("target_platform_side", "none");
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

        ScriptClientSync.ensureSynced(train.level());
        applyScriptVars();

        double speed = train.getSpeed();
        double speedKmh = speed * 72.0;
        TrainControlState control = train.control();
        int reverser = control.getReverser();

        vars.put("speed", speed);
        vars.put("speed_kmh", speedKmh);
        vars.put("reverser", (double) reverser);
        vars.put("line_powered", control.isLinePowered() ? 1.0 : 0.0);
        vars.put("interior_lights", scriptBool(control.areInteriorLightsOn()));
        vars.put("head_lights_on", scriptBool(control.areHeadLightsOn()));
        vars.put("tail_lights_on", scriptBool(control.areTailLightsOn()));

        int directionSign = control.getDriveSign() >= 0 ? 1 : -1;

        frontBogie = bogieEntity(train, train.getFrontBogieEntityId());
        rearBogie = bogieEntity(train, train.getRearBogieEntityId());

        Vec3 movement = train.getDeltaMovement();
        if (bogie != null) {
            Vec3 bogieForward = bogieFacing(partialTicks);
            if (bogieForward.lengthSqr() > 1.0e-9 && movement.lengthSqr() > 1.0e-9) {
                directionSign = bogieForward.normalize().dot(movement.normalize()) >= 0.0 ? 1 : -1;
            }
        } else {
            Vec3 bodyForward = train.getRailDirection();
            if (bodyForward.lengthSqr() > 1.0e-9 && movement.lengthSqr() > 1.0e-9) {
                directionSign = bodyForward.normalize().dot(movement.normalize()) >= 0.0 ? 1 : -1;
            }
        }

        boolean reverse = reverser == 0 ? directionSign < 0 : reverser < 0;
        TrainBogieEntity leadingBogie = reverse ? rearBogie : frontBogie;
        RailAnchor railAnchor = leadingBogie != null ? leadingBogie.syncedRailAnchor() : null;
        if (railAnchor != null) {
            boolean increasingRawDistance = (leadingBogie.syncedRailDirection() > 0.0f) != reverse;

            List<RailSignalRegistry.SignalDistance> upcomingSignals = RailSignalRegistry.get(train.level()).findUpcomingSignals(train.level(), railAnchor, increasingRawDistance, 1, 100000.0);
            if (!upcomingSignals.isEmpty()) {
                RailSignalRegistry.SignalDistance nextSignal = upcomingSignals.get(0);
                vars.put("next_signal_distance_m", nextSignal.distanceMeters());
                stringVars.put("next_signal_aspect", nextSignal.aspect().name().toLowerCase());
            }

            List<RailSegmentRegistry.SpeedLimitDistance> upcomingSpeedLimits = RailSegmentRegistry.get(train.level()).findUpcomingSpeedLimits(train.level(), railAnchor, increasingRawDistance, 1, 100000.0);
            if (!upcomingSpeedLimits.isEmpty()) {
                RailSegmentRegistry.SpeedLimitDistance nextSpeedLimit = upcomingSpeedLimits.get(0);
                vars.put("next_speed_limit_distance_m", nextSpeedLimit.distanceMeters());
                vars.put("next_speed_limit_kmh", (double) nextSpeedLimit.speedLimit());
            }
        }

        double movementStep = train.getDeltaMovement().length() * directionSign;
        vars.put("direction", (double) directionSign);
        vars.put("movement_dir", (double) directionSign);

        float doorLeft = Mth.lerp(partialTicks, control.getDoorLeftProgressO(), control.getDoorLeftProgress());
        float doorRight = Mth.lerp(partialTicks, control.getDoorRightProgressO(), control.getDoorRightProgress());

        vars.put("door_left", (double) smoothstep(doorLeft));
        vars.put("door_right", (double) smoothstep(doorRight));
        vars.put("door_left_target", control.isDoorLeftTargetOpen() ? 1.0 : 0.0);
        vars.put("door_right_target", control.isDoorRightTargetOpen() ? 1.0 : 0.0);

        TrainDefinition def = train.getDefinition();
        if (def != null && def.id() != null) {
            stringVars.put("model_id", def.id().toString());
        }

        if (def != null) {
            vars.put("service_brake_decel_kmh_per_sec", def.serviceBrakeDecelKmhPerSec());
            vars.put("brake_type", (double) def.brakeType());
            vars.put("brake_control_system", (double) def.brakeControlSystem());
            vars.put("brake_control_speed_kmh", def.brakeControlSpeedKmh());
            vars.put("static_friction", def.staticFriction());
            vars.put("brake_cylinder_service_max_kpa", def.pressure().brakeCylinderServiceMaxKpa());
            vars.put("brake_cylinder_emergency_max_kpa", def.pressure().brakeCylinderEmergencyMaxKpa());
            vars.put("brake_pipe_normal_kpa", def.pressure().brakePipeNormalKpa());
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist != null) {
            vars.put("car_count", (double) consist.cars().size());
            vars.put("lead_index", (double) Math.max(consist.indexOf(train), 0));
        }
        applyLightVars(control, consist);

        if (def != null && def.doors() != null && !def.doors().isEmpty() && model != null) {
            int leftDoorCount = 0;
            int rightDoorCount = 0;
            Map<String, ObjModel.Bounds> bounds = model.partBounds();
            for (TrainDoorPart part : def.doors().parts()) {
                if (part.isEmpty()) {
                    continue;
                }

                TrainDoorSide side = part.side();
                if (side == TrainDoorSide.BOTH) {
                    double center = 0.0;
                    int counted = 0;
                    for (String name : part.parts()) {
                        ObjModel.Bounds meshBounds = bounds.get(name);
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

            vars.put("door_count_left", (double) leftDoorCount);
            vars.put("door_count_right", (double) rightDoorCount);
        }

        long gameTime = train.level().getGameTime();
        long systemTimeMs = System.currentTimeMillis();
        double rawTime = (double) gameTime + (double) partialTicks;
        vars.put("time_sec", rawTime / 20.0);
        vars.put("system_time_sec", (double) systemTimeMs / 1000.0);

        Map<String, ScriptState> statesByContext = statesByTrain.computeIfAbsent(train, key -> new HashMap<>());
        ScriptState state = statesByContext.computeIfAbsent(stateKey(), key -> new ScriptState(gameTime));
        long deltaTicks = gameTime - state.lastGameTime;
        if (deltaTicks > 0) {
            state.movementDistance += state.lastMovementStep + movementStep * (deltaTicks <= 20 ? deltaTicks - 1 : 0);
        }

        if (deltaTicks > 0 && deltaTicks <= 20) {
            state.distance += movementStep * deltaTicks;
        }
        state.lastGameTime = gameTime;
        state.lastMovementStep = movementStep;

        vars.put("distance", state.distance + movementStep * partialTicks);
        vars.put("movement_distance", state.movementDistance + movementStep * partialTicks);

        UUID consistId = train.getConsistId();
        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(train.level()).state(consistId);
        vars.put("driver_enabled", scriptBool(driverState.enabled()));
        vars.put("driver_running", scriptBool(driverState.running()));
        vars.put("loop_route", scriptBool(driverState.loopRoute()));
        stringVars.put("service_type", ScenarioTrainRouteRegistry.defaultServiceType());
        stringVars.put("service_name", ScenarioTrainRouteRegistry.defaultServiceName());
        stringVars.put("operation_number", driverState.operationNumber());

        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
        if (driverRuntime != null) {
            vars.put("global_target_index", (double) driverRuntime.globalTargetIndex());
            vars.put("dwell_ticks_remaining", (double) control.getScenarioDwellTicksRemaining());
            vars.put("dwelling", scriptBool(driverRuntime.dwelling()));
            vars.put("remaining_distance", control.getScenarioRemainingDistance());
            vars.put("target_scheduled_arrival_time_ms", (double) driverRuntime.scheduledTargetArrivalTimeMillis());
            vars.put("driver_use_rear_anchor", scriptBool(driverRuntime.useRearAnchor()));
            vars.put("onboard_passenger_count", (double) driverRuntime.onboardPassengerCount());
            stringVars.put("target_platform_side", normalizePlatformSide(driverRuntime.platformDoorSide()));
        }

        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(train.level());
        List<UUID> routeIds = routeRegistry.route(consistId);
        vars.put("route_assigned", scriptBool(!routeIds.isEmpty()));
        vars.put("route_count", (double) routeIds.size());
        currentRouteStops = List.of();
        routeStops = List.of();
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
        int globalTargetIndex = driverRuntime == null ? -1 : driverRuntime.globalTargetIndex();
        int targetBaseIndex = 0;
        for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : routeRegistry.taskEntries(consistId)) {
            if (taskEntry.type() != ScenarioTrainRouteRegistry.TaskType.ROUTE) {
                if (globalTargetIndex >= targetBaseIndex && taskEntry.sidingMarkerId() != null && ScenarioSidingMarkerRegistry.get(train.level()).marker(taskEntry.sidingMarkerId()) != null) {
                    targetBaseIndex++;
                }

                continue;
            }

            ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(taskEntry.routeId());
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
            if (globalTargetIndex >= targetBaseIndex && globalTargetIndex < targetBaseIndex + routeStopCount) {
                vars.put("service_background_color", (double) taskEntry.serviceBackgroundColor());
                vars.put("service_text_color", (double) taskEntry.serviceTextColor());
                stringVars.put("service_type", taskEntry.serviceType());
                stringVars.put("service_name", taskEntry.serviceName());
            }

            targetBaseIndex += routeStopCount;
        }

        vars.put("assigned_stop_count", (double) assignedStops.size());
        Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId = stationsByPlatformMarkerId(markersById);
        routeStops = buildRouteStops(0, assignedStops.size(), assignedStops, stationsByPlatformMarkerId);
        if (driverRuntime == null || assignedStops.isEmpty()) {
            return;
        }

        int targetIndex = Math.min(globalTargetIndex, assignedStops.size() - 1);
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

                currentRouteStops = buildRouteStops(routeBaseIndex, routeStopCount, assignedStops, stationsByPlatformMarkerId);
                break;
            }

            routeBaseIndex += routeStopCounts.get(routeIndex);
        }

        fillStopStrings("target", targetIndex, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("previous", targetIndex - 1, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("next", targetIndex + 1, assignedStops, stationsByPlatformMarkerId);
        fillStopStrings("destination", assignedStops.size() - 1, assignedStops, stationsByPlatformMarkerId);
    }

    Object getPropertyValue(String name) {
        if (train == null || train.level() == null) {
            return switch (name) {
                case "front_coupled_model_id", "rear_coupled_model_id", "front_coupled_end", "rear_coupled_end" -> "";
                default -> vars.containsKey(name) ? vars.get(name) : stringVars.get(name);
            };
        }

        TrainControlState control = train.control();
        TrainAtsState ats = train.ats();
        TrainBrakeState brakes = train.brakes();
        return switch (name) {
            case "speed_kmh" -> train.getSpeed() * 72.0;
            case "long_g" -> (double) train.getLongAccel(1.0f) / 9.80665;
            case "lat_g" -> (double) train.getLatAccel(1.0f) / 9.80665;
            case "time_sec" -> getVar("time_sec");
            case "system_time_sec" -> getVar("system_time_sec");
            case "distance" -> getVar("distance");
            case "position_x" -> train.getX();
            case "position_y" -> train.getY();
            case "position_z" -> train.getZ();
            case "yaw_deg" -> train.getYRot();
            case "reverser" -> (double) control.getReverser();
            case "throttle_notch" -> (double) control.getThrottleNotch();
            case "max_notch" -> (double) train.getMaxNotchForSounds();
            case "max_brake_notch" -> (double) train.getMaxBrakeNotch();
            case "emergency_brake_notch" -> (double) train.getEmergencyBrakeNotch();
            case "emergency_brake_active" -> scriptBool(train.safety().isEmergencyBrakeActive());
            case "current_speed_limit" -> (double) ats.getCurrentSpeedLimit();
            case "ats_state" -> (double) ats.getAtsState();
            case "ats_type" -> train.getDefinition().atsType().name();
            case "ats_p_pattern_target_speed_kmh" -> ats.getAtsPPatternTargetSpeedKmh();
            case "ats_p_pattern_distance_m" -> ats.getAtsPPatternDistanceM();
            case "ats_p_service_pattern_speed_kmh" -> ats.getAtsPServicePatternSpeedKmh();
            case "ats_p_pattern_source" -> (double) ats.getAtsPPatternSource();
            case "ats_p_service_active" -> scriptBool(ats.isAtsPServiceBrakeActive());
            case "ats_p_emergency_active" -> scriptBool(ats.isAtsPEmergencyActive());
            case "ats_acknowledge_remaining_sec" -> ats.getAtsAcknowledgeRemainingSec();
            case "brake_cylinder_kpa" -> brakes.getBrakeCylinderKpa();
            case "main_reservoir_kpa" -> brakes.getMainReservoirKpa();
            case "brake_pipe_kpa" -> brakes.getBrakePipeKpa();
            case "brake_pipe_ref_kpa" -> brakes.getBrakePipeRefKpa();
            case "line_current_a" -> control.getLineCurrentA();
            case "brake_cylinder_mode" -> (double) brakes.getBrakeCylinderMode().ordinal();
            case "compressor_active" -> scriptBool(brakes.isCompressorActive());
            case "line_powered" -> scriptBool(control.isLinePowered());
            case "interior_lights" -> scriptBool(control.areInteriorLightsOn());
            case "head_lights_on" -> scriptBool(control.areHeadLightsOn());
            case "tail_lights_on" -> scriptBool(control.areTailLightsOn());
            case "head_lights" -> getVar("head_lights");
            case "tail_lights" -> getVar("tail_lights");
            case "service_brake_decel_kmh_per_sec" -> getVar("service_brake_decel_kmh_per_sec");
            case "front_head_lights" -> getVar("front_head_lights");
            case "rear_head_lights" -> getVar("rear_head_lights");
            case "front_tail_lights" -> getVar("front_tail_lights");
            case "rear_tail_lights" -> getVar("rear_tail_lights");
            case "consist_front" -> getVar("consist_front");
            case "consist_rear" -> getVar("consist_rear");
            case "front_coupled_model_id" -> coupledModelId(TrainCouplerEnd.FRONT);
            case "rear_coupled_model_id" -> coupledModelId(TrainCouplerEnd.REAR);
            case "front_coupled_end" -> coupledEnd(TrainCouplerEnd.FRONT);
            case "rear_coupled_end" -> coupledEnd(TrainCouplerEnd.REAR);
            case "door_left" -> getVar("door_left");
            case "door_right" -> getVar("door_right");
            case "pantograph_progress" -> (double) control.getPantographProgress();
            case "door_left_target" -> scriptBool(control.isDoorLeftTargetOpen());
            case "door_right_target" -> scriptBool(control.isDoorRightTargetOpen());
            case "door_count_left" -> getVar("door_count_left");
            case "door_count_right" -> getVar("door_count_right");
            case "car_count" -> getVar("car_count");
            case "lead_index" -> getVar("lead_index");
            case "pantograph_raised" -> scriptBool(control.isPantographRaised());
            case "consist_pantograph_raised" -> scriptBool(control.isConsistPantographRaised());
            case "driver_enabled" -> getVar("driver_enabled");
            case "driver_running" -> getVar("driver_running");
            case "driver_use_rear_anchor" -> getVar("driver_use_rear_anchor");
            case "loop_route" -> getVar("loop_route");
            case "route_assigned" -> getVar("route_assigned");
            case "route_count" -> getVar("route_count");
            case "assigned_stop_count" -> getVar("assigned_stop_count");
            case "global_target_index" -> getVar("global_target_index");
            case "current_route_index" -> getVar("current_route_index");
            case "current_route_stop_index" -> getVar("current_route_stop_index");
            case "current_route_stop_count" -> getVar("current_route_stop_count");
            case "current_route_stops_remaining" -> getVar("current_route_stops_remaining");
            case "dwell_ticks_remaining" -> getVar("dwell_ticks_remaining");
            case "dwelling" -> getVar("dwelling");
            case "remaining_distance" -> getVar("remaining_distance");
            case "target_scheduled_arrival_time_ms" -> getVar("target_scheduled_arrival_time_ms");
            case "next_signal_distance_m" -> getVar("next_signal_distance_m");
            case "next_speed_limit_distance_m" -> getVar("next_speed_limit_distance_m");
            case "next_speed_limit_kmh" -> getVar("next_speed_limit_kmh");
            case "has_next_stop" -> getVar("has_next_stop");
            case "stops_remaining" -> getVar("stops_remaining");
            case "next_platform_marker_id" -> getVar("next_platform_marker_id");
            case "next_platform_dwell_sec" -> getVar("next_platform_dwell_sec");
            case "onboard_passenger_count" -> getVar("onboard_passenger_count");
            case "service_background_color" -> getVar("service_background_color");
            case "service_text_color" -> getVar("service_text_color");
            case "service_type" -> stringVars.getOrDefault("service_type", "");
            case "service_name" -> stringVars.getOrDefault("service_name", "");
            case "operation_number" -> stringVars.getOrDefault("operation_number", "");
            case "model_id" -> stringVars.getOrDefault("model_id", "");
            case "current_route_name" -> stringVars.getOrDefault("current_route_name", "");
            case "next_signal_aspect" -> stringVars.getOrDefault("next_signal_aspect", "none");
            case "target_platform_side" -> stringVars.getOrDefault("target_platform_side", "none");
            case "target_station_name" -> stringVars.getOrDefault("target_station_name", "");
            case "target_platform" -> stringVars.getOrDefault("target_platform", "");
            case "previous_station_name" -> stringVars.getOrDefault("previous_station_name", "");
            case "previous_platform" -> stringVars.getOrDefault("previous_platform", "");
            case "next_station_name" -> stringVars.getOrDefault("next_station_name", "");
            case "next_platform" -> stringVars.getOrDefault("next_platform", "");
            case "destination_station_name" -> stringVars.getOrDefault("destination_station_name", "");
            case "destination_platform" -> stringVars.getOrDefault("destination_platform", "");
            default -> scriptValue(name);
        };
    }

    Object getInputPropertyValue(String name) {
        TrainPartInteractionClient.ClientInput input = TrainPartInteractionClient.inputFor(train);
        return switch (name) {
            case "event_counter" -> (double) input.eventCounter();
            case "action" -> input.action();
            case "material" -> input.material();
            case "u" -> input.u();
            case "v" -> input.v();
            case "delta" -> input.delta();
            default -> null;
        };
    }

    private String coupledModelId(TrainCouplerEnd end) {
        TrainEntity other = train.getCoupledTrain(end);
        return other != null ? other.getTrainType().toString() : "";
    }

    private String coupledEnd(TrainCouplerEnd end) {
        TrainEntity other = train.getCoupledTrain(end);
        TrainCouplerEnd otherEnd = other != null ? other.getCoupledEnd(train.getId()) : null;
        return otherEnd == null ? "" : otherEnd == TrainCouplerEnd.FRONT ? "front" : "rear";
    }

    boolean canRenderCoupledObj(TrainCouplerEnd end) {
        return train != null && bogie == null && train.getCoupledTrainEntityId(end) != -1;
    }

    Double contactWireY(double x, double y, double z) {
        if (train == null || train.level() == null) {
            return null;
        }

        TrainBodyPose bodyPose = TrainBodyPose.ofBogies(train, frontBogie, rearBogie, partialTicks);
        Vec3 position = bodyPose.localToWorld(new Vec3(-x, y, -z));
        TrainBogieEntity referenceBogie = frontBogie;
        if (referenceBogie == null) {
            referenceBogie = rearBogie;
        } else if (rearBogie != null) {
            double frontDistance = referenceBogie.getPosition(partialTicks).distanceToSqr(position);
            double rearDistance = rearBogie.getPosition(partialTicks).distanceToSqr(position);
            if (rearDistance < frontDistance) {
                referenceBogie = rearBogie;
            }
        }

        if (referenceBogie == null || referenceBogie.getAnchor() == null) {
            return null;
        }

        RailAnchor railAnchor = referenceBogie.getAnchor();
        RailCursor cursor = new RailCursor(train.level(), railAnchor.railSegment(), railAnchor.distanceAlong(), 1.0);
        cursor.move(position.subtract(referenceBogie.getPosition(partialTicks)).dot(cursor.tangent()));
        Vec3 point = ScenarioMarkerClient.contactWirePoint(position, cursor.toAnchor(), train.getDefinition().bodyWidth() * 0.5);
        return point == null ? null : bodyPose.worldToLocal(point).y;
    }

    public static void applyScriptVars(List<ScriptTrainSyncPayload.ScriptVarState> states) {
        scriptVarsByTrain.clear();
        for (ScriptTrainSyncPayload.ScriptVarState state : states) {
            Map<String, ScriptTrainSyncPayload.ScriptVar> vars = new HashMap<>();
            for (ScriptTrainSyncPayload.ScriptVar var : state.vars()) {
                vars.put(var.name(), var);
            }

            scriptVarsByTrain.put(state.trainId(), vars);
        }
    }

    public static Map<String, ScriptTrainSyncPayload.ScriptVar> scriptVars(TrainEntity train) {
        Map<String, ScriptTrainSyncPayload.ScriptVar> vars = train == null ? null : scriptVarsByTrain.get(train.getUUID());
        return vars == null ? Collections.emptyMap() : vars;
    }

    private void applyScriptVars() {
        Map<String, ScriptTrainSyncPayload.ScriptVar> synced = scriptVarsByTrain.get(train.getUUID());
        if (synced == null || synced.isEmpty()) {
            return;
        }

        for (Map.Entry<String, ScriptTrainSyncPayload.ScriptVar> entry : synced.entrySet()) {
            TrainScriptValue value = entry.getValue().value();
            if (value == null) {
                continue;
            }

            if (value.isString()) {
                stringVars.put(entry.getKey(), value.text());
            } else if (value.isNumericLike()) {
                vars.put(entry.getKey(), value.number());
            }
        }
    }

    private Object scriptValue(String name) {
        Map<String, ScriptTrainSyncPayload.ScriptVar> synced = scriptVarsByTrain.get(train.getUUID());
        if (synced == null) {
            return null;
        }

        ScriptTrainSyncPayload.ScriptVar var = synced.get(name);
        TrainScriptValue value = var == null ? null : var.value();
        if (value == null) {
            return null;
        }

        return value.toPlainObject();
    }

    private double getVar(String name) {
        return vars.getOrDefault(name, 0.0);
    }

    private void applyLightVars(TrainControlState control, TrainConsist consist) {
        boolean frontHead = control.frontHeadLights();
        boolean rearHead = control.rearHeadLights();
        boolean frontTail = control.frontTailLights();
        boolean rearTail = control.rearTailLights();
        boolean consistFront = consist == null || consist.indexOf(train) == 0;
        boolean consistRear = consist == null || consist.indexOf(train) == consist.cars().size() - 1;
        vars.put("front_head_lights", scriptBool(frontHead));
        vars.put("rear_head_lights", scriptBool(rearHead));
        vars.put("front_tail_lights", scriptBool(frontTail));
        vars.put("rear_tail_lights", scriptBool(rearTail));
        vars.put("head_lights", scriptBool(frontHead || rearHead));
        vars.put("tail_lights", scriptBool(frontTail || rearTail));
        vars.put("consist_front", scriptBool(consistFront));
        vars.put("consist_rear", scriptBool(consistRear));
    }

    ScriptPathData pathData(double behindDistanceM, double aheadDistanceM) {
        if (train == null || train.level() == null) {
            return ScriptPathData.empty();
        }

        double resolvedBehindDistanceM = Math.max(0.0, behindDistanceM);
        double resolvedAheadDistanceM = Math.max(0.0, aheadDistanceM);
        ScriptClientSync.ensureRailSegments(train.level(), train.position(), Math.max(resolvedBehindDistanceM, resolvedAheadDistanceM) + 128.0);
        PathWindow window = new PathWindow(resolvedBehindDistanceM, resolvedAheadDistanceM);
        ScriptPathData cached = pathDataByWindow.get(window);
        if (cached != null) {
            return cached;
        }

        ScriptPathData pathData = ScriptPathData.build(train, resolvedBehindDistanceM, resolvedAheadDistanceM);
        pathDataByWindow.put(window, pathData);
        return pathData;
    }

    String currentRouteStopName(int stopIndex) {
        if (stopIndex < 0 || stopIndex >= currentRouteStops.size()) {
            return "";
        }

        return currentRouteStops.get(stopIndex).stationName();
    }

    String currentRouteStopPlatform(int stopIndex) {
        if (stopIndex < 0 || stopIndex >= currentRouteStops.size()) {
            return "";
        }

        return currentRouteStops.get(stopIndex).platform();
    }

    String routeStopName(int stopIndex) {
        if (stopIndex < 0 || stopIndex >= routeStops.size()) {
            return "";
        }

        return routeStops.get(stopIndex).stationName();
    }

    String routeStopPlatform(int stopIndex) {
        if (stopIndex < 0 || stopIndex >= routeStops.size()) {
            return "";
        }

        return routeStops.get(stopIndex).platform();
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

    private Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId(Map<Integer, ScenarioPlatformMarkerRegistry.PlatformMarker> markersById) {
        Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId = new HashMap<>();
        for (ScenarioNetworkRegistry.StationDefinition stationDefinition : ScenarioNetworkRegistry.get(train.level()).stations()) {
            for (Integer platformMarkerId : stationDefinition.platformMarkerIds()) {
                if (markersById.containsKey(platformMarkerId)) {
                    stationsByPlatformMarkerId.put(platformMarkerId, stationDefinition);
                }
            }
        }

        return stationsByPlatformMarkerId;
    }

    private List<RouteStopData> buildRouteStops(int startIndex, int stopCount, List<ScenarioPlatformMarkerRegistry.PlatformMarker> assignedStops, Map<Integer, ScenarioNetworkRegistry.StationDefinition> stationsByPlatformMarkerId) {
        if (stopCount <= 0) {
            return List.of();
        }

        List<RouteStopData> stops = new ArrayList<>(stopCount);
        for (int stopIndex = 0; stopIndex < stopCount; stopIndex++) {
            int globalStopIndex = startIndex + stopIndex;
            if (globalStopIndex < 0 || globalStopIndex >= assignedStops.size()) {
                continue;
            }

            ScenarioPlatformMarkerRegistry.PlatformMarker stop = assignedStops.get(globalStopIndex);
            String stationName = stop.displayName();
            ScenarioNetworkRegistry.StationDefinition stationDefinition = stationsByPlatformMarkerId.get(stop.markerId());
            if (stationDefinition != null) {
                stationName = stationDefinition.displayName();
            }

            stops.add(new RouteStopData(
                    stationName == null ? "" : stationName,
                    stop.platformNumber() == null ? "" : stop.platformNumber()
            ));
        }

        return stops.isEmpty() ? List.of() : List.copyOf(stops);
    }

    private static float smoothstep(float value) {
        float clamped = Mth.clamp(value, 0.0f, 1.0f);
        return clamped * clamped * (3.0f - 2.0f * clamped);
    }

    private static double scriptBool(boolean value) {
        return value ? 1.0 : 0.0;
    }

    private static String normalizePlatformSide(String raw) {
        if (raw == null || raw.isBlank()) {
            return "none";
        }

        return raw.trim().toLowerCase();
    }

    static TrainBogieEntity bogieEntity(TrainEntity train, int bogieEntityId) {
        if (train == null || train.level() == null) {
            return null;
        }

        Entity entity = train.level().getEntity(bogieEntityId);
        if (entity instanceof TrainBogieEntity bogie) {
            return bogie;
        }

        return null;
    }

    static RailAnchor bogieAnchor(TrainEntity train, int bogieEntityId) {
        TrainBogieEntity bogie = bogieEntity(train, bogieEntityId);
        return bogie != null ? bogie.getAnchor() : null;
    }

    private Vec3 bogieFacing(float partialTicks) {
        if (bogie == null) {
            return Vec3.ZERO;
        }

        float yaw = bogie.getClientRenderYaw(partialTicks);
        float pitch = bogie.getClientRenderPitch(partialTicks);
        float yawRadians = yaw * Mth.DEG_TO_RAD;
        float pitchRadians = pitch * Mth.DEG_TO_RAD;
        double horizontal = Math.cos(pitchRadians);
        return new Vec3(
                -Math.sin(yawRadians) * horizontal,
                Math.sin(pitchRadians),
                Math.cos(yawRadians) * horizontal
        );
    }

    private String stateKey() {
        return bogie != null ? "bogie:" + bogie.getId() : "train";
    }

    private static final class ScriptState {
        private long lastGameTime;
        private double distance;
        private double movementDistance;
        private double lastMovementStep;

        private ScriptState(long gameTime) {
            this.lastGameTime = gameTime;
        }
    }

    private record RouteStopData(String stationName, String platform) {}
    private record PathWindow(double behindDistanceM, double aheadDistanceM) {}
}
