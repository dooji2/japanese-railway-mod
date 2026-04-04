package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Collections;

public class ScriptExecution {
    private static final WeakHashMap<TrainEntity, ScriptState> states = new WeakHashMap<>();

    private final Map<String, Double> vars = new HashMap<>();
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

    public double getVar(String name) {
        return vars.getOrDefault(name, 0.0);
    }

    public double getProperty(List<String> path) {
        if (path == null || path.isEmpty()) {
            return 0.0;
        }

        if (path.size() == 1) {
            return getVar(path.get(0));
        }

        if (!"train".equals(path.get(0)) || path.size() != 2) {
            return 0.0;
        }

        return getTrainProperty(path.get(1));
    }

    public void setVar(String name, double value) {
        vars.put(name, value);
    }

    public double callFunction(String name, List<Double> args) {
        return switch (name) {
            case "min" -> args.size() >= 2 ? Math.min(args.get(0), args.get(1)) : 0.0;
            case "max" -> args.size() >= 2 ? Math.max(args.get(0), args.get(1)) : 0.0;
            case "abs" -> args.size() >= 1 ? Math.abs(args.get(0)) : 0.0;
            case "floor" -> args.size() >= 1 ? Math.floor(args.get(0)) : 0.0;
            case "ceil" -> args.size() >= 1 ? Math.ceil(args.get(0)) : 0.0;
            case "sqrt" -> args.size() >= 1 ? Math.sqrt(Math.max(0.0, args.get(0))) : 0.0;
            case "sin" -> args.size() >= 1 ? Math.sin(args.get(0)) : 0.0;
            case "cos" -> args.size() >= 1 ? Math.cos(args.get(0)) : 0.0;
            case "tan" -> args.size() >= 1 ? Math.tan(args.get(0)) : 0.0;
            case "lerp" -> args.size() >= 3 ? args.get(0) + (args.get(1) - args.get(0)) * args.get(2) : 0.0;
            case "clamp" -> args.size() >= 3 ? Mth.clamp(args.get(0), args.get(1), args.get(2)) : 0.0;
            case "pow" -> args.size() >= 2 ? Math.pow(args.get(0), args.get(1)) : 0.0;
            default -> 0.0;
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

    public void log(String message, double value) {
        logInternal(message + " " + value);
    }

    public void log(double value) {
        logInternal(Double.toString(value));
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
        vars.put("distance", 0.0);
        vars.put("movement_dir", 0.0);
        vars.put("movement_distance", 0.0);
        vars.put("line_powered", 0.0);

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

        Entity frontEntity = train.level().getEntity(train.getFrontBogieEntityId());
        Entity rearEntity = train.level().getEntity(train.getRearBogieEntityId());
        if (frontEntity instanceof TrainBogieEntity front && rearEntity instanceof TrainBogieEntity rear) {
            Vec3 bodyForward = front.position().subtract(rear.position());
            Vec3 travelTangent = front.getTangent().add(rear.getTangent());
            if (travelTangent.lengthSqr() <= 1.0e-9) {
                travelTangent = front.getTangent();
            }

            if (bodyForward.lengthSqr() > 1.0e-9 && travelTangent.lengthSqr() > 1.0e-9) {
                directionSign = bodyForward.normalize().dot(travelTangent.normalize()) >= 0.0 ? 1 : -1;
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
    }

    private double getTrainProperty(String name) {
        if (train == null || train.level() == null) {
            return 0.0;
        }

        return switch (name) {
            case "speed_kmh" -> train.getSpeed() * 72.0;
            case "time_sec" -> getVar("time_sec");
            case "distance" -> getVar("distance");
            case "position_x" -> train.getX();
            case "position_y" -> train.getY();
            case "position_z" -> train.getZ();
            case "yaw_deg" -> train.getYRot();
            case "reverser" -> train.getReverser();
            case "throttle_notch", "notch" -> train.getThrottleNotch();
            case "max_notch" -> train.getMaxNotchForSounds();
            case "max_brake_notch" -> train.getMaxBrakeNotch();
            case "emergency_brake_notch" -> train.getEmergencyBrakeNotch();
            case "current_speed_limit", "speed_limit" -> train.getCurrentSpeedLimit();
            case "ats_state" -> train.getAtsState();
            case "ats_p_pattern_target_speed_kmh" -> train.getAtsPPatternTargetSpeedKmh();
            case "ats_p_pattern_distance_m" -> train.getAtsPPatternDistanceM();
            case "ats_p_service_pattern_speed_kmh" -> train.getAtsPServicePatternSpeedKmh();
            case "ats_p_emergency_pattern_speed_kmh" -> train.getAtsPEmergencyPatternSpeedKmh();
            case "ats_p_pattern_source" -> train.getAtsPPatternSource();
            case "ats_p_service_active" -> scriptBool(train.isAtsPServiceBrakeActive());
            case "ats_p_emergency_active" -> scriptBool(train.isAtsPEmergencyActive());
            case "ats_acknowledge_remaining_sec" -> train.getAtsAcknowledgeRemainingSec();
            case "brake_cylinder_kpa" -> train.getBrakeCylinderKpa();
            case "main_reservoir_kpa" -> train.getMainReservoirKpa();
            case "brake_pipe_kpa" -> train.getBrakePipeKpa();
            case "brake_pipe_ref_kpa" -> train.getBrakePipeRefKpa();
            case "line_current_a" -> train.getLineCurrentA();
            case "brake_cylinder_mode" -> train.getBrakeCylinderMode().ordinal();
            case "compressor_active" -> scriptBool(train.isCompressorActive());
            case "line_powered" -> scriptBool(train.isLinePowered());
            case "door_left" -> getVar("door_left");
            case "door_right" -> getVar("door_right");
            case "door_left_target" -> scriptBool(train.isDoorLeftTargetOpen());
            case "door_right_target" -> scriptBool(train.isDoorRightTargetOpen());
            case "pantograph_raised" -> scriptBool(train.isPantographRaised());
            default -> 0.0;
        };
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

    private static class ScriptState {
        private long lastGameTime;
        private double distance;
        private double movementDistance;

        private ScriptState(long gameTime) {
            this.lastGameTime = gameTime;
        }
    }
}
