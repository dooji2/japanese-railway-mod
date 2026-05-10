package com.dooji.jrm.train.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Script;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

record ServerTrainScript(ResourceLocation scriptId, String callback, Script program) {
    private static final Map<TrainEntity, Map<ResourceLocation, Scriptable>> stateByTrain = new WeakHashMap<>();

    static void clearState() {
        stateByTrain.clear();
    }

    boolean tick(TrainEntity train, double deltaTimeSeconds, String callback) {
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            Scriptable scope = context.initSafeStandardObjects();
            putLogFunctions(scope);
            Scriptable trainObject = trainObject(scope, train, deltaTimeSeconds);
            ScriptableObject.putProperty(scope, "state", stateObject(scope, train, scriptId));
            ScriptableObject.putProperty(scope, "train", trainObject);
            program.exec(context, scope, scope);

            Function function = function(scope, callback);
            if (function == null || !Context.toBoolean(function.call(context, scope, scope, new Object[]{trainObject}))) {
                return false;
            }

            applyTrainObject(train, trainObject);
            return true;
        } catch (RuntimeException exception) {
            Constants.LOGGER.warn("Failed to execute server train script {}", scriptId, exception);
            return false;
        } finally {
            Context.exit();
        }
    }

    boolean interact(ServerPlayer player, TrainEntity train, String part, TrainScriptEvent event, String callback) {
        Context context = Context.enter();
        try {
            context.setLanguageVersion(Context.VERSION_ES6);
            Scriptable scope = context.initSafeStandardObjects();
            putLogFunctions(scope);
            Scriptable trainObject = trainObject(scope, train, 0.0);
            Scriptable eventObject = eventObject(scope, event);
            Scriptable playerObject = playerObject(scope, player);
            ScriptableObject.putProperty(scope, "state", stateObject(scope, train, scriptId));
            ScriptableObject.putProperty(scope, "train", trainObject);
            ScriptableObject.putProperty(scope, "part", part);
            ScriptableObject.putProperty(scope, "event", eventObject);
            ScriptableObject.putProperty(scope, "player", playerObject);
            program.exec(context, scope, scope);

            Function function = function(scope, callback);
            if (function == null || !Context.toBoolean(function.call(context, scope, scope, new Object[]{trainObject, part, eventObject, playerObject}))) {
                return false;
            }

            applyTrainObject(train, trainObject);
            return true;
        } catch (RuntimeException exception) {
            Constants.LOGGER.warn("Failed to execute server train interaction {}", scriptId, exception);
            return false;
        } finally {
            Context.exit();
        }
    }

    private static Function function(Scriptable scope, String name) {
        Object value = ScriptableObject.getProperty(scope, name);
        return value instanceof Function function ? function : null;
    }

    private void putLogFunctions(Scriptable scope) {
        BaseFunction log = new BaseFunction() {
            @Override
            public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
                StringBuilder message = new StringBuilder();
                for (Object arg : args) {
                    if (!message.isEmpty()) {
                        message.append(' ');
                    }

                    message.append(Context.toString(arg));
                }

                logInternal(message.toString());
                return Context.getUndefinedValue();
            }
        };

        ScriptableObject.putProperty(scope, "log", log);
        ScriptableObject.putProperty(scope, "print", log);
    }

    private void logInternal(String message) {
        if (message == null) {
            return;
        }

        Constants.LOGGER.info("[JRM Scripting] ({}) {}", scriptId, message);
    }

    private static Scriptable stateObject(Scriptable scope, TrainEntity train, ResourceLocation scriptId) {
        Map<ResourceLocation, Scriptable> trainState = stateByTrain.computeIfAbsent(train, ignored -> new LinkedHashMap<>());
        Scriptable state = trainState.computeIfAbsent(scriptId, ignored -> new NativeObject());
        state.setParentScope(scope);
        state.setPrototype(ScriptableObject.getObjectPrototype(scope));
        return state;
    }

    private static Scriptable trainObject(Scriptable scope, TrainEntity train, double deltaTimeSeconds) {
        NativeObject object = new NativeObject();
        object.setParentScope(scope);
        object.setPrototype(ScriptableObject.getObjectPrototype(scope));
        Vec3 railDir = train.getRailDirection();
        ScriptableObject.putProperty(object, "entityId", train.getId());
        ScriptableObject.putProperty(object, "type", train.getTrainType().toString());
        ScriptableObject.putProperty(object, "time", train.level().getGameTime() / 20.0);
        ScriptableObject.putProperty(object, "deltaTime", deltaTimeSeconds);
        ScriptableObject.putProperty(object, "speed", train.getSpeed() * 20.0);
        ScriptableObject.putProperty(object, "speedKmh", train.getSpeed() * 72.0);
        ScriptableObject.putProperty(object, "massKg", train.brakes().getMass() * 1000.0);
        ScriptableObject.putProperty(object, "throttleNotch", train.control().getThrottleNotch());
        ScriptableObject.putProperty(object, "maxNotch", train.getMaxNotchForSounds());
        ScriptableObject.putProperty(object, "maxBrakeNotch", train.getMaxBrakeNotch());
        ScriptableObject.putProperty(object, "emergencyBrakeNotch", train.getEmergencyBrakeNotch());
        ScriptableObject.putProperty(object, "reverser", train.control().getReverser());
        ScriptableObject.putProperty(object, "brakeCylinderKpa", train.brakes().getBrakeCylinderKpa());
        ScriptableObject.putProperty(object, "brakePipeKpa", train.brakes().getBrakePipeKpa());
        ScriptableObject.putProperty(object, "brakePipeRefKpa", train.brakes().getBrakePipeRefKpa());
        ScriptableObject.putProperty(object, "brakePipeDropRateKpaPerSec", train.brakes().getBrakePipeDropRateKpaPerSec());
        ScriptableObject.putProperty(object, "mainReservoirKpa", train.brakes().getMainReservoirKpa());
        ScriptableObject.putProperty(object, "compressorActive", train.brakes().isCompressorActive());
        ScriptableObject.putProperty(object, "tractionCurrentA", train.control().getTractionCurrentA());
        ScriptableObject.putProperty(object, "lineCurrentA", train.control().getLineCurrentA());
        ScriptableObject.putProperty(object, "linePowered", train.control().isLinePowered());
        ScriptableObject.putProperty(object, "motorAccelKmhPerSec", train.control().getMotorAccelKmhPerSec());
        ScriptableObject.putProperty(object, "doorLeftTarget", train.control().isDoorLeftTargetOpen());
        ScriptableObject.putProperty(object, "doorRightTarget", train.control().isDoorRightTargetOpen());
        ScriptableObject.putProperty(object, "interiorLights", train.control().areInteriorLightsOn());
        ScriptableObject.putProperty(object, "headLights", train.control().areHeadLightsOn());
        ScriptableObject.putProperty(object, "tailLights", train.control().areTailLightsOn());
        ScriptableObject.putProperty(object, "pantographRaised", train.control().isPantographRaised());
        ScriptableObject.putProperty(object, "atsAck", false);
        ScriptableObject.putProperty(object, "railX", railDir.x);
        ScriptableObject.putProperty(object, "railY", railDir.y);
        ScriptableObject.putProperty(object, "railZ", railDir.z);
        ScriptableObject.putProperty(object, "set", new BaseFunction() {
            @Override
            public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 2) {
                    return false;
                }

                ServerTrainScriptVars.set(train, Context.toString(args[0]), args[1]);
                return true;
            }
        });
        ScriptableObject.putProperty(object, "get", new BaseFunction() {
            @Override
            public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1) {
                    return null;
                }

                ServerTrainScriptVars.Value value = ServerTrainScriptVars.get(train, Context.toString(args[0]));
                return value == null ? null : value.toJs();
            }
        });
        return object;
    }

    private static Scriptable eventObject(Scriptable scope, TrainScriptEvent event) {
        NativeObject object = new NativeObject();
        object.setParentScope(scope);
        object.setPrototype(ScriptableObject.getObjectPrototype(scope));
        ScriptableObject.putProperty(object, "action", event.action());
        ScriptableObject.putProperty(object, "hitX", event.hitX());
        ScriptableObject.putProperty(object, "hitY", event.hitY());
        ScriptableObject.putProperty(object, "hitZ", event.hitZ());
        ScriptableObject.putProperty(object, "delta", event.delta());
        return object;
    }

    private static Scriptable playerObject(Scriptable scope, ServerPlayer player) {
        NativeObject object = new NativeObject();
        object.setParentScope(scope);
        object.setPrototype(ScriptableObject.getObjectPrototype(scope));
        ScriptableObject.putProperty(object, "uuid", player.getUUID().toString());
        ScriptableObject.putProperty(object, "name", player.getGameProfile().getName());
        ScriptableObject.putProperty(object, "x", player.getX());
        ScriptableObject.putProperty(object, "y", player.getY());
        ScriptableObject.putProperty(object, "z", player.getZ());
        return object;
    }

    private static void applyTrainObject(TrainEntity train, Scriptable object) {
        Double speed = number(object, "speed");
        if (speed == null) {
            Double speedKmh = number(object, "speedKmh");
            if (speedKmh != null) {
                speed = speedKmh / 3.6;
            }
        }

        if (speed != null) {
            train.setSpeed(speed / 20.0);
        }

        Double throttleNotch = number(object, "throttleNotch");
        if (throttleNotch != null) {
            int notch = Mth.clamp((int) Math.round(throttleNotch), train.getEmergencyBrakeNotch(), train.getDefinition().powerNotches());
            train.control().setThrottleNotch(notch);
            train.data().set(TrainEntityDataKeys.dataThrottle, notch);
        }

        Double reverser = number(object, "reverser");
        if (reverser != null) {
            train.control().setReverser((int) Math.round(reverser));
        }

        setBrake(object, "brakeCylinderKpa", train.brakes()::setBrakeCylinderKpa);
        setBrake(object, "brakePipeKpa", train.brakes()::setBrakePipeKpa);
        setBrake(object, "brakePipeRefKpa", train.brakes()::setBrakePipeRefKpa);
        setBrake(object, "brakePipeDropRateKpaPerSec", train.brakes()::setBrakePipeDropRateKpaPerSec);
        setBrake(object, "mainReservoirKpa", train.brakes()::setMainReservoirKpa);

        Boolean compressorActive = bool(object, "compressorActive");
        if (compressorActive != null) {
            train.brakes().setCompressorActive(compressorActive);
        }

        Double tractionCurrentA = number(object, "tractionCurrentA");
        if (tractionCurrentA != null) {
            train.control().setTractionCurrentA(tractionCurrentA);
        }

        Double lineCurrentA = number(object, "lineCurrentA");
        if (lineCurrentA != null) {
            train.control().setLineCurrentA(lineCurrentA);
        }

        Boolean linePowered = bool(object, "linePowered");
        if (linePowered != null) {
            train.control().setLinePowered(linePowered);
        }

        Double motorAccelKmhPerSec = number(object, "motorAccelKmhPerSec");
        if (motorAccelKmhPerSec == null) {
            motorAccelKmhPerSec = number(object, "motorAccel");
        }

        if (motorAccelKmhPerSec != null) {
            train.control().setMotorAccelKmhPerSec(motorAccelKmhPerSec);
        }

        Boolean doorLeftTarget = bool(object, "doorLeftTarget");
        if (doorLeftTarget != null) {
            train.control().setDoorLeftTarget(doorLeftTarget);
        }

        Boolean doorRightTarget = bool(object, "doorRightTarget");
        if (doorRightTarget != null) {
            train.control().setDoorRightTarget(doorRightTarget);
        }

        Boolean interiorLights = bool(object, "interiorLights");
        if (interiorLights != null) {
            train.control().setInteriorLightsOn(interiorLights);
        }

        Boolean headLights = bool(object, "headLights");
        if (headLights != null) {
            train.control().setHeadLightsOn(headLights);
        }

        Boolean tailLights = bool(object, "tailLights");
        if (tailLights != null) {
            train.control().setTailLightsOn(tailLights);
        }

        Boolean pantographRaised = bool(object, "pantographRaised");
        if (pantographRaised != null) {
            train.control().setPantographRaised(pantographRaised);
        }

        Boolean atsAck = bool(object, "atsAck");
        if (Boolean.TRUE.equals(atsAck)) {
            train.ats().acknowledge();
        }
    }

    private static void setBrake(Scriptable object, String name, PressureSetter setter) {
        Double value = number(object, name);
        if (value != null) {
            setter.set(Math.max(0.0, value));
        }
    }

    private static Double number(Scriptable object, String name) {
        Object value = ScriptableObject.getProperty(object, name);
        if (value == Scriptable.NOT_FOUND) {
            return null;
        }

        double number = Context.toNumber(value);
        return Double.isFinite(number) ? number : null;
    }

    private static Boolean bool(Scriptable object, String name) {
        Object value = ScriptableObject.getProperty(object, name);
        return value == Scriptable.NOT_FOUND ? null : Context.toBoolean(value);
    }

    private interface PressureSetter {
        void set(double value);
    }
}
