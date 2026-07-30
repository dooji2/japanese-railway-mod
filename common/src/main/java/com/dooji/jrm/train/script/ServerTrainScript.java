package com.dooji.jrm.train.script;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.entity.TrainSafetyState;
import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainElectricConfig;
import com.dooji.jrm.train.TrainMotorEntry;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.simulation.BrakeMode;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Script;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        TrackingNativeObject object = nativeObject(scope);
        TrainDefinition definition = train.getDefinition();
        TrainControlState control = train.control();
        TrainAtsState ats = train.ats();
        TrainConsist consist = TrainConsistManager.getConsist(train);
        Vec3 railDir = train.getRailDirection();
        int resolvedNotch = control.getThrottleNotch();
        if (train.safety().isEmergencyBrakeActive() && resolvedNotch > train.getEmergencyBrakeNotch()) {
            resolvedNotch = train.getEmergencyBrakeNotch();
        } else if (ats.isAtsServiceBrakeActiveFlag()) {
            resolvedNotch = Math.min(resolvedNotch, -train.getMaxBrakeNotch());
        }

        putDefinitionFields(scope, object, definition);
        ScriptableObject.putProperty(object, "entityId", train.getId());
        ScriptableObject.putProperty(object, "type", train.getTrainType().toString());
        ScriptableObject.putProperty(object, "time", train.level().getGameTime() / 20.0);
        ScriptableObject.putProperty(object, "deltaTime", deltaTimeSeconds);
        ScriptableObject.putProperty(object, "speed", train.getSpeed() * 20.0);
        ScriptableObject.putProperty(object, "speedKmh", train.getSpeed() * 72.0);
        ScriptableObject.putProperty(object, "massKg", train.brakes().getMass() * 1000.0);
        ScriptableObject.putProperty(object, "throttleNotch", control.getThrottleNotch());
        ScriptableObject.putProperty(object, "maxNotch", train.getMaxNotchForSounds());
        ScriptableObject.putProperty(object, "maxBrakeNotch", train.getMaxBrakeNotch());
        ScriptableObject.putProperty(object, "emergencyBrakeNotch", train.getEmergencyBrakeNotch());
        ScriptableObject.putProperty(object, "emergencyBrakeActive", train.safety().isEmergencyBrakeActive());
        ScriptableObject.putProperty(object, "resolvedNotch", resolvedNotch);
        ScriptableObject.putProperty(object, "reverser", control.getReverser());
        ScriptableObject.putProperty(object, "brakeCylinderKpa", train.brakes().getBrakeCylinderKpa());
        ScriptableObject.putProperty(object, "brakeCylinderMode", train.brakes().getBrakeCylinderMode().name().toLowerCase());
        ScriptableObject.putProperty(object, "brakePipeKpa", train.brakes().getBrakePipeKpa());
        ScriptableObject.putProperty(object, "brakePipeRefKpa", train.brakes().getBrakePipeRefKpa());
        ScriptableObject.putProperty(object, "brakePipeDropRateKpaPerSec", train.brakes().getBrakePipeDropRateKpaPerSec());
        ScriptableObject.putProperty(object, "mainReservoirKpa", train.brakes().getMainReservoirKpa());
        ScriptableObject.putProperty(object, "compressorActive", train.brakes().isCompressorActive());
        ScriptableObject.putProperty(object, "tractionCurrentA", control.getTractionCurrentA());
        ScriptableObject.putProperty(object, "lineCurrentA", control.getLineCurrentA());
        ScriptableObject.putProperty(object, "linePowered", control.isLinePowered());
        ScriptableObject.putProperty(object, "motorAccelKmhPerSec", control.getMotorAccelKmhPerSec());
        ScriptableObject.putProperty(object, "bodyRoll", train.getBodyRoll(1.0f));
        ScriptableObject.putProperty(object, "bodyPitch", train.getBodyPitch(1.0f));
        ScriptableObject.putProperty(object, "bodyHeave", train.getBodyHeave(1.0f));
        ScriptableObject.putProperty(object, "bodySway", train.getBodySway(1.0f));
        ScriptableObject.putProperty(object, "bodyHuntYaw", train.getBodyHuntYaw(1.0f));
        ScriptableObject.putProperty(object, "longAccel", train.getLongAccel(1.0f));
        ScriptableObject.putProperty(object, "latAccel", train.getLatAccel(1.0f));
        ScriptableObject.putProperty(object, "longJerk", train.getLongJerk(1.0f));
        ScriptableObject.putProperty(object, "doorLeftTarget", control.isDoorLeftTargetOpen());
        ScriptableObject.putProperty(object, "doorRightTarget", control.isDoorRightTargetOpen());
        ScriptableObject.putProperty(object, "interiorLights", control.areInteriorLightsOn());
        ScriptableObject.putProperty(object, "headLights", control.areHeadLightsOn());
        ScriptableObject.putProperty(object, "tailLights", control.areTailLightsOn());
        ScriptableObject.putProperty(object, "pantographRaised", control.isPantographRaised());
        ScriptableObject.putProperty(object, "atsState", ats.getAtsState());
        ScriptableObject.putProperty(object, "currentSpeedLimitKmh", ats.getCurrentSpeedLimit());
        ScriptableObject.putProperty(object, "atsEmergencyActive", ats.isAtsEmergencyActiveFlag());
        ScriptableObject.putProperty(object, "atsServiceBrakeActive", ats.isAtsServiceBrakeActiveFlag());
        ScriptableObject.putProperty(object, "atsAcknowledged", ats.isAtsAcknowledgedFlag());
        ScriptableObject.putProperty(object, "atsResetRequested", ats.isAtsResetRequestedFlag());
        ScriptableObject.putProperty(object, "atsAckTicks", ats.getAtsAckTicksValue());
        ScriptableObject.putProperty(object, "atsAckRemainingSec", ats.getAtsAcknowledgeRemainingSec());
        ScriptableObject.putProperty(object, "atsPPatternActive", ats.isAtsPPatternActiveFlag());
        ScriptableObject.putProperty(object, "atsPPatternDistanceM", ats.getAtsPPatternDistanceMValue());
        ScriptableObject.putProperty(object, "atsPPatternTargetSpeedKmh", ats.getAtsPPatternTargetSpeedKmhValue());
        ScriptableObject.putProperty(object, "atsPPatternSource", ats.getAtsPPatternSourceValue());
        ScriptableObject.putProperty(object, "atsPSpeedFilteredKmh", ats.getAtsPSpeedFilteredKmh());
        ScriptableObject.putProperty(object, "atsPServiceOverspeedTicks", ats.getAtsPServiceOverspeedTicks());
        ScriptableObject.putProperty(object, "atsPEmergencyOverspeedTicks", ats.getAtsPEmergencyOverspeedTicks());
        ScriptableObject.putProperty(object, "atsPReleaseTicks", ats.getAtsPReleaseTicks());
        ScriptableObject.putProperty(object, "atsPEmergencyReleaseTicks", ats.getAtsPEmergencyReleaseTicks());
        ScriptableObject.putProperty(object, "atsPWarningActive", ats.isAtsPWarningActiveFlag());
        ScriptableObject.putProperty(object, "atsPServiceActive", ats.isAtsPServiceBrakeActive());
        ScriptableObject.putProperty(object, "atsPEmergencyActive", ats.isAtsPEmergencyActive());
        ScriptableObject.putProperty(object, "atsAck", false);
        ScriptableObject.putProperty(object, "railX", railDir.x);
        ScriptableObject.putProperty(object, "railY", railDir.y);
        ScriptableObject.putProperty(object, "railZ", railDir.z);
        ScriptableObject.putProperty(object, "consist", consist == null ? null : consistObject(scope, consist, train));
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

                TrainScriptValue value = ServerTrainScriptVars.get(train, Context.toString(args[0]));
                return value == null ? null : value.toJs(scope);
            }
        });
        ScriptableObject.putProperty(object, "door", new BaseFunction() {
            @Override
            public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 2) {
                    return false;
                }

                String id = Context.toString(args[0]);
                for (TrainDoorPart door : train.getDefinition().doors().parts()) {
                    if (door.id().equals(id)) {
                        train.control().setDoorTarget(id, Context.toBoolean(args[1]));
                        return true;
                    }
                }

                return false;
            }
        });
        object.beginWriteTracking();
        return object;
    }

    private static TrackingNativeObject nativeObject(Scriptable scope) {
        TrackingNativeObject object = new TrackingNativeObject();
        object.setParentScope(scope);
        object.setPrototype(ScriptableObject.getObjectPrototype(scope));
        return object;
    }

    private static void putDefinitionFields(Scriptable scope, Scriptable object, TrainDefinition definition) {
        if (definition == null) {
            return;
        }

        TrainPressureConfig pressure = definition.pressure();
        TrainElectricConfig electric = definition.electric();
        TrainAtsPConfig atsPConfig = definition.atsPConfig();
        ScriptableObject.putProperty(object, "bodyLengthM", definition.bodyLength());
        ScriptableObject.putProperty(object, "bodyWidthM", definition.bodyWidth());
        ScriptableObject.putProperty(object, "bodyHeightM", definition.bodyHeight());
        ScriptableObject.putProperty(object, "carLengthM", definition.carLengthMeters());
        ScriptableObject.putProperty(object, "carMassKg", definition.carMassKg());
        ScriptableObject.putProperty(object, "maxSpeedKmh", definition.maxSpeedKmh());
        ScriptableObject.putProperty(object, "accelerationKmhPerSec", definition.accelerationKmhPerSec());
        ScriptableObject.putProperty(object, "serviceBrakeDecelKmhPerSec", definition.serviceBrakeDecelKmhPerSec());
        ScriptableObject.putProperty(object, "emergencyBrakeDecelKmhPerSec", definition.emergencyBrakeDecelKmhPerSec());
        ScriptableObject.putProperty(object, "brakeType", definition.brakeType());
        ScriptableObject.putProperty(object, "brakeControlSystem", definition.brakeControlSystem());
        ScriptableObject.putProperty(object, "brakeControlSpeedKmh", definition.brakeControlSpeedKmh());
        ScriptableObject.putProperty(object, "staticFriction", definition.staticFriction());
        ScriptableObject.putProperty(object, "rollingResistance", definition.rollingResistance());
        ScriptableObject.putProperty(object, "aeroDrag", definition.aeroDrag());
        ScriptableObject.putProperty(object, "brakeCylinderServiceMaxKpa", pressure.brakeCylinderServiceMaxKpa());
        ScriptableObject.putProperty(object, "brakeCylinderEmergencyMaxKpa", pressure.brakeCylinderEmergencyMaxKpa());
        ScriptableObject.putProperty(object, "mainReservoirMinKpa", pressure.mainReservoirMinKpa());
        ScriptableObject.putProperty(object, "mainReservoirMaxKpa", pressure.mainReservoirMaxKpa());
        ScriptableObject.putProperty(object, "brakePipeNormalKpa", pressure.brakePipeNormalKpa());
        ScriptableObject.putProperty(object, "bcVolumeM3", definition.bcVolumeM3());
        ScriptableObject.putProperty(object, "mrVolumeM3", definition.mrVolumeM3());
        ScriptableObject.putProperty(object, "applyPortAreaM2", definition.applyPortAreaM2());
        ScriptableObject.putProperty(object, "releasePortAreaM2", definition.releasePortAreaM2());
        ScriptableObject.putProperty(object, "emergencyPortAreaM2", definition.emergencyPortAreaM2());
        ScriptableObject.putProperty(object, "dischargeCoeff", definition.dischargeCoeff());
        ScriptableObject.putProperty(object, "emergencyBpDropRateKpaPerS", definition.emergencyBpDropRateKpaPerS());
        ScriptableObject.putProperty(object, "emergencyBpAbsoluteKpa", definition.emergencyBpAbsoluteKpa());
        ScriptableObject.putProperty(object, "lapDeadbandKpa", definition.lapDeadbandKpa());
        ScriptableObject.putProperty(object, "brakeForcePerKpaN", definition.brakeForcePerKpaN());
        ScriptableObject.putProperty(object, "brakeEfficiency", definition.brakeEfficiency());
        ScriptableObject.putProperty(object, "maxBrakeForcePerCarN", definition.maxBrakeForcePerCarN());
        ScriptableObject.putProperty(object, "motorized", definition.motorized());
        ScriptableObject.putProperty(object, "hasPantograph", definition.hasPantograph());
        ScriptableObject.putProperty(object, "collectorCurrentLimitA", definition.collectorCurrentLimitA());
        ScriptableObject.putProperty(object, "hasCompressor", definition.hasCompressor());
        ScriptableObject.putProperty(object, "atsType", definition.atsType().name().toLowerCase());

        NativeObject atsPObject = nativeObject(scope);
        ScriptableObject.putProperty(atsPObject, "serviceDecelKmhPerSec", atsPConfig.serviceDecelKmhPerSec());
        ScriptableObject.putProperty(atsPObject, "emergencyDecelKmhPerSec", atsPConfig.emergencyDecelKmhPerSec());
        ScriptableObject.putProperty(atsPObject, "patternMarginM", atsPConfig.patternMarginM());
        ScriptableObject.putProperty(atsPObject, "warningSpeedMarginKmh", atsPConfig.warningSpeedMarginKmh());
        ScriptableObject.putProperty(atsPObject, "brakeDelayS", atsPConfig.brakeDelayS());
        ScriptableObject.putProperty(atsPObject, "approachSpeedKmh", atsPConfig.approachSpeedKmh());
        ScriptableObject.putProperty(atsPObject, "serviceOverspeedTimeS", atsPConfig.serviceOverspeedTimeS());
        ScriptableObject.putProperty(atsPObject, "emergencyOverspeedTimeS", atsPConfig.emergencyOverspeedTimeS());
        ScriptableObject.putProperty(atsPObject, "releaseHysteresisKmh", atsPConfig.releaseHysteresisKmh());
        ScriptableObject.putProperty(atsPObject, "speedFilterTauS", atsPConfig.speedFilterTauS());
        ScriptableObject.putProperty(atsPObject, "emergencyOverspeedKmh", atsPConfig.emergencyOverspeedKmh());
        ScriptableObject.putProperty(atsPObject, "serviceToEmergencyDelayS", atsPConfig.serviceToEmergencyDelayS());
        ScriptableObject.putProperty(atsPObject, "brakeReleaseDelayS", atsPConfig.brakeReleaseDelayS());
        ScriptableObject.putProperty(atsPObject, "stopPointWindowM", atsPConfig.stopPointWindowM());
        ScriptableObject.putProperty(atsPObject, "stopPointSpeedKmh", atsPConfig.stopPointSpeedKmh());
        ScriptableObject.putProperty(object, "atsPConfig", atsPObject);

        Object[] accelCurves = new Object[definition.accelCurves().size()];
        for (int index = 0; index < definition.accelCurves().size(); index++) {
            TrainAccelCurve curve = definition.accelCurves().get(index);
            NativeObject curveObject = nativeObject(scope);
            ScriptableObject.putProperty(curveObject, "a0", curve.a0());
            ScriptableObject.putProperty(curveObject, "a1", curve.a1());
            ScriptableObject.putProperty(curveObject, "v1", curve.v1());
            ScriptableObject.putProperty(curveObject, "v2", curve.v2());
            ScriptableObject.putProperty(curveObject, "exponent", curve.exponent());
            accelCurves[index] = curveObject;
        }
        ScriptableObject.putProperty(object, "accelCurves", Context.getCurrentContext().newArray(scope, accelCurves));
        ScriptableObject.putProperty(object, "motorTableP1", motorEntries(scope, definition.motorTable().p1()));
        ScriptableObject.putProperty(object, "motorTableP2", motorEntries(scope, definition.motorTable().p2()));
        ScriptableObject.putProperty(object, "motorTableB1", motorEntries(scope, definition.motorTable().b1()));
        ScriptableObject.putProperty(object, "motorTableB2", motorEntries(scope, definition.motorTable().b2()));

        ScriptableObject.putProperty(object, "lineVoltageV", electric != null ? electric.lineVoltageV() : 0.0);
        ScriptableObject.putProperty(object, "motorRatedPowerKw", electric != null ? electric.motorRatedPowerKw() : 0.0);
        ScriptableObject.putProperty(object, "motorRatedCurrentA", electric != null ? electric.motorRatedCurrentA() : 0.0);
        ScriptableObject.putProperty(object, "motorRatedSpeedRpm", electric != null ? electric.motorRatedSpeedRpm() : 0.0);
        ScriptableObject.putProperty(object, "gearRatio", electric != null ? electric.gearRatio() : 0.0);
        ScriptableObject.putProperty(object, "wheelRadiusM", electric != null ? electric.wheelRadiusM() : 0.0);
        ScriptableObject.putProperty(object, "motorCount", electric != null ? electric.motorCount() : 0);
        ScriptableObject.putProperty(object, "currentLimitA", electric != null ? electric.currentLimitA() : 0.0);
        ScriptableObject.putProperty(object, "currentLimitEmptyA", electric != null ? electric.currentLimitEmptyA() : 0.0);
        ScriptableObject.putProperty(object, "currentLimitFullA", electric != null ? electric.currentLimitFullA() : 0.0);
        ScriptableObject.putProperty(object, "fullLoadMassKg", electric != null ? electric.fullLoadMassKg() : 0.0);
        ScriptableObject.putProperty(object, "electricEfficiency", electric != null ? electric.efficiency() : 0.0);
        ScriptableObject.putProperty(object, "currentRiseRateAps", electric != null ? electric.currentRiseRateAps() : 0.0);
        ScriptableObject.putProperty(object, "currentFallRateAps", electric != null ? electric.currentFallRateAps() : 0.0);
        Object[] notchCurrent = new Object[electric == null ? 0 : electric.notchCurrentA().size()];
        if (electric != null) {
            for (int index = 0; index < electric.notchCurrentA().size(); index++) {
                Double value = electric.notchCurrentA().get(index);
                notchCurrent[index] = value != null && Double.isFinite(value) ? value : 0.0;
            }
        }
        ScriptableObject.putProperty(object, "notchCurrentA", Context.getCurrentContext().newArray(scope, notchCurrent));
    }

    private static Scriptable motorEntries(Scriptable scope, List<TrainMotorEntry> entries) {
        Object[] rawEntries = new Object[entries == null ? 0 : entries.size()];
        if (entries != null) {
            for (int index = 0; index < entries.size(); index++) {
                TrainMotorEntry entry = entries.get(index);
                NativeObject entryObject = nativeObject(scope);
                ScriptableObject.putProperty(entryObject, "soundIndex", entry.soundIndex());
                ScriptableObject.putProperty(entryObject, "pitch", entry.pitch());
                ScriptableObject.putProperty(entryObject, "volume", entry.volume());
                rawEntries[index] = entryObject;
            }
        }

        return Context.getCurrentContext().newArray(scope, rawEntries);
    }

    private static Scriptable consistObject(Scriptable scope, TrainConsist consist, TrainEntity currentTrain) {
        TrackingNativeObject object = nativeObject(scope);
        List<TrainConsist.CarState> cars = consist.cars();
        ScriptableObject.putProperty(object, "id", consist.consistId().toString());
        ScriptableObject.putProperty(object, "size", cars.size());
        ScriptableObject.putProperty(object, "index", consist.indexOf(currentTrain));
        ScriptableObject.putProperty(object, "isLead", consist.isLead(currentTrain));
        ScriptableObject.putProperty(object, "isTail", consist.isTail(currentTrain));
        ScriptableObject.putProperty(object, "totalMassKg", consist.totalMassKg());
        ScriptableObject.putProperty(object, "totalLengthM", consist.totalLengthMeters());
        ScriptableObject.putProperty(object, "headPipeKpa", consist.headPipeKpa());
        ScriptableObject.putProperty(object, "tailPipeKpa", consist.tailPipeKpa());
        ScriptableObject.putProperty(object, "mainReservoirKpa", consist.mainReservoirKpa());
        ScriptableObject.putProperty(object, "compressorActive", consist.isCompressorActive());
        ScriptableObject.putProperty(object, "totalLineCurrentA", consist.totalLineCurrentA());
        ScriptableObject.putProperty(object, "lastTractiveForceN", consist.lastTractiveForceN());

        Object[] rawCars = new Object[cars.size()];
        for (int index = 0; index < cars.size(); index++) {
            TrainConsist.CarState car = cars.get(index);
            TrackingNativeObject carObject = nativeObject(scope);
            putDefinitionFields(scope, carObject, car.definition());
            ScriptableObject.putProperty(carObject, "entityId", car.train().getId());
            ScriptableObject.putProperty(carObject, "type", car.train().getTrainType().toString());
            ScriptableObject.putProperty(carObject, "index", index);
            ScriptableObject.putProperty(carObject, "inverted", car.inverted());
            ScriptableObject.putProperty(carObject, "isLead", index == 0);
            ScriptableObject.putProperty(carObject, "isTail", index == cars.size() - 1);
            ScriptableObject.putProperty(carObject, "sampleDistanceM", car.sampleDistanceMeters());
            ScriptableObject.putProperty(carObject, "brakeCylinderKpa", car.brakeCylinderKpa());
            ScriptableObject.putProperty(carObject, "brakeCylinderMode", car.brakeCylinderMode().name().toLowerCase());
            ScriptableObject.putProperty(carObject, "brakePipeKpa", car.brakePipeKpa());
            ScriptableObject.putProperty(carObject, "brakePipeRefKpa", car.brakePipeRefKpa());
            ScriptableObject.putProperty(carObject, "brakePipeDropRateKpaPerSec", car.brakePipeDropRateKpaPerSec());
            ScriptableObject.putProperty(carObject, "mainReservoirKpa", car.mainReservoirKpa());
            ScriptableObject.putProperty(carObject, "compressorActive", car.compressorActive());
            ScriptableObject.putProperty(carObject, "tractionCurrentA", car.tractionCurrentA());
            ScriptableObject.putProperty(carObject, "lineCurrentA", car.lineCurrentA());
            ScriptableObject.putProperty(carObject, "linePowered", car.linePowered());
            ScriptableObject.putProperty(carObject, "bodyRoll", car.train().getBodyRoll(1.0f));
            ScriptableObject.putProperty(carObject, "bodyPitch", car.train().getBodyPitch(1.0f));
            ScriptableObject.putProperty(carObject, "bodyHeave", car.train().getBodyHeave(1.0f));
            ScriptableObject.putProperty(carObject, "bodySway", car.train().getBodySway(1.0f));
            ScriptableObject.putProperty(carObject, "bodyHuntYaw", car.train().getBodyHuntYaw(1.0f));
            ScriptableObject.putProperty(carObject, "longAccel", car.train().getLongAccel(1.0f));
            ScriptableObject.putProperty(carObject, "latAccel", car.train().getLatAccel(1.0f));
            ScriptableObject.putProperty(carObject, "longJerk", car.train().getLongJerk(1.0f));
            carObject.beginWriteTracking();
            rawCars[index] = carObject;
        }

        ScriptableObject.putProperty(object, "cars", Context.getCurrentContext().newArray(scope, rawCars));
        object.beginWriteTracking();
        return object;
    }

    private static Scriptable eventObject(Scriptable scope, TrainScriptEvent event) {
        NativeObject object = nativeObject(scope);
        ScriptableObject.putProperty(object, "action", event.action());
        ScriptableObject.putProperty(object, "hitX", event.hitX());
        ScriptableObject.putProperty(object, "hitY", event.hitY());
        ScriptableObject.putProperty(object, "hitZ", event.hitZ());
        ScriptableObject.putProperty(object, "delta", event.delta());
        return object;
    }

    private static Scriptable playerObject(Scriptable scope, ServerPlayer player) {
        NativeObject object = nativeObject(scope);
        ScriptableObject.putProperty(object, "uuid", player.getUUID().toString());
        ScriptableObject.putProperty(object, "name", player.getGameProfile().getName());
        ScriptableObject.putProperty(object, "x", player.getX());
        ScriptableObject.putProperty(object, "y", player.getY());
        ScriptableObject.putProperty(object, "z", player.getZ());
        return object;
    }

    private static void applyTrainObject(TrainEntity train, Scriptable object) {
        TrainConsist consist = TrainConsistManager.getConsist(train);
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

        Boolean emergencyBrakeActive = bool(object, "emergencyBrakeActive");
        if (emergencyBrakeActive != null) {
            if (emergencyBrakeActive) {
                train.safety().requestEmergencyBrake(TrainSafetyState.EmergencyBrakeSource.SCRIPT);
            } else {
                train.safety().releaseEmergencyBrake(TrainSafetyState.EmergencyBrakeSource.SCRIPT);
            }
        }

        Double reverser = number(object, "reverser");
        if (reverser != null) {
            train.control().setReverser((int) Math.round(reverser));
        }

        setBrake(object, "brakeCylinderKpa", train.brakes()::setBrakeCylinderKpa);
        BrakeMode brakeMode = brakeMode(object, "brakeCylinderMode");
        if (brakeMode != null) {
            train.brakes().setBrakeCylinderMode(brakeMode);
        }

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
            if (consist != null) {
                consist.setTotalLineCurrentA(lineCurrentA);
            }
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

        boolean bodyMotionAssigned = wasAssigned(object, "bodyRoll")
                || wasAssigned(object, "bodyPitch")
                || wasAssigned(object, "bodyHeave")
                || wasAssigned(object, "bodySway")
                || wasAssigned(object, "bodyHuntYaw");
        if (bodyMotionAssigned) {
            train.setScriptBodyMotion(
                    assignedMotionValue(object, "bodyRoll"),
                    assignedMotionValue(object, "bodyPitch"),
                    assignedMotionValue(object, "bodyHeave"),
                    assignedMotionValue(object, "bodySway"),
                    assignedMotionValue(object, "bodyHuntYaw")
            );
        } else {
            train.clearScriptBodyMotionOverride();
        }

        if (consist != null) {
            int carIndex = consist.indexOf(train);
            if (carIndex >= 0) {
                TrainConsist.CarState car = consist.cars().get(carIndex);
                Double brakeCylinderKpa = number(object, "brakeCylinderKpa");
                if (brakeCylinderKpa != null) {
                    car.setBrakeCylinderKpa(brakeCylinderKpa);
                }

                if (brakeMode != null) {
                    car.setBrakeCylinderMode(brakeMode);
                }

                Double brakePipeKpa = number(object, "brakePipeKpa");
                if (brakePipeKpa != null) {
                    car.setBrakePipeKpa(brakePipeKpa);
                }

                Double brakePipeRefKpa = number(object, "brakePipeRefKpa");
                if (brakePipeRefKpa != null) {
                    car.setBrakePipeRefKpa(brakePipeRefKpa);
                }

                Double brakePipeDropRateKpaPerSec = number(object, "brakePipeDropRateKpaPerSec");
                if (brakePipeDropRateKpaPerSec != null) {
                    car.setBrakePipeDropRateKpaPerSec(brakePipeDropRateKpaPerSec);
                }

                Double mainReservoirKpa = number(object, "mainReservoirKpa");
                if (mainReservoirKpa != null) {
                    car.setMainReservoirKpa(mainReservoirKpa);
                    consist.setMainReservoirKpa(mainReservoirKpa);
                }

                if (compressorActive != null) {
                    car.setCompressorActive(compressorActive);
                    consist.setCompressorActive(compressorActive);
                }

                if (tractionCurrentA != null) {
                    car.setTractionCurrentA(tractionCurrentA);
                }

                if (lineCurrentA != null) {
                    car.setLineCurrentA(lineCurrentA);
                }

                if (linePowered != null) {
                    car.setLinePowered(linePowered);
                }
            }

            applyConsistObject(consist, scriptable(object, "consist"));
        }
    }

    private static void setBrake(Scriptable object, String name, PressureSetter setter) {
        Double value = number(object, name);
        if (value != null) {
            setter.set(Math.max(0.0, value));
        }
    }

    private static void applyConsistObject(TrainConsist consist, Scriptable object) {
        if (consist == null || object == null) {
            return;
        }

        Double mainReservoirKpa = number(object, "mainReservoirKpa");
        if (mainReservoirKpa != null) {
            consist.setMainReservoirKpa(mainReservoirKpa);
        }

        Boolean compressorActive = bool(object, "compressorActive");
        if (compressorActive != null) {
            consist.setCompressorActive(compressorActive);
        }

        Double totalLineCurrentA = number(object, "totalLineCurrentA");
        if (totalLineCurrentA != null) {
            consist.setTotalLineCurrentA(totalLineCurrentA);
        }

        Double lastTractiveForceN = number(object, "lastTractiveForceN");
        if (lastTractiveForceN != null) {
            consist.setLastTractiveForceN(lastTractiveForceN);
        }

        Object carsValue = ScriptableObject.getProperty(object, "cars");
        if (!(carsValue instanceof NativeArray carsArray)) {
            return;
        }

        List<TrainConsist.CarState> cars = consist.cars();
        int size = (int) Math.min(carsArray.getLength(), cars.size());
        boolean sawCarLineCurrent = false;
        for (int index = 0; index < size; index++) {
            Object carValue = ScriptableObject.getProperty(carsArray, index);
            if (!(carValue instanceof Scriptable carObject)) {
                continue;
            }

            TrainConsist.CarState car = cars.get(index);
            setBrake(carObject, "brakeCylinderKpa", car::setBrakeCylinderKpa);
            BrakeMode carMode = brakeMode(carObject, "brakeCylinderMode");
            if (carMode != null) {
                car.setBrakeCylinderMode(carMode);
            }

            setBrake(carObject, "brakePipeKpa", car::setBrakePipeKpa);
            setBrake(carObject, "brakePipeRefKpa", car::setBrakePipeRefKpa);
            Double dropRate = number(carObject, "brakePipeDropRateKpaPerSec");
            if (dropRate != null) {
                car.setBrakePipeDropRateKpaPerSec(dropRate);
            }

            setBrake(carObject, "mainReservoirKpa", car::setMainReservoirKpa);
            Boolean carCompressorActive = bool(carObject, "compressorActive");
            if (carCompressorActive != null) {
                car.setCompressorActive(carCompressorActive);
            }

            Double tractionCurrentA = number(carObject, "tractionCurrentA");
            if (tractionCurrentA != null) {
                car.setTractionCurrentA(tractionCurrentA);
            }

            Double carLineCurrentA = number(carObject, "lineCurrentA");
            if (carLineCurrentA != null) {
                car.setLineCurrentA(carLineCurrentA);
                sawCarLineCurrent = true;
            }

            Boolean carLinePowered = bool(carObject, "linePowered");
            if (carLinePowered != null) {
                car.setLinePowered(carLinePowered);
            }

            boolean carBodyMotionAssigned = wasAssigned(carObject, "bodyRoll")
                    || wasAssigned(carObject, "bodyPitch")
                    || wasAssigned(carObject, "bodyHeave")
                    || wasAssigned(carObject, "bodySway")
                    || wasAssigned(carObject, "bodyHuntYaw");
            if (carBodyMotionAssigned) {
                car.train().setScriptBodyMotion(
                        assignedMotionValue(carObject, "bodyRoll"),
                        assignedMotionValue(carObject, "bodyPitch"),
                        assignedMotionValue(carObject, "bodyHeave"),
                        assignedMotionValue(carObject, "bodySway"),
                        assignedMotionValue(carObject, "bodyHuntYaw")
                );
            } else {
                car.train().clearScriptBodyMotionOverride();
            }
        }

        if (sawCarLineCurrent) {
            double sumLineCurrentA = 0.0;
            for (TrainConsist.CarState car : cars) {
                sumLineCurrentA += car.lineCurrentA();
            }

            consist.setTotalLineCurrentA(sumLineCurrentA);
        }
    }

    private static BrakeMode brakeMode(Scriptable object, String name) {
        Object value = ScriptableObject.getProperty(object, name);
        if (value == Scriptable.NOT_FOUND) {
            return null;
        }

        if (value instanceof Number number) {
            int ordinal = number.intValue();
            BrakeMode[] values = BrakeMode.values();
            if (ordinal >= 0 && ordinal < values.length) {
                return values[ordinal];
            }

            return null;
        }

        String modeName = Context.toString(value);
        if (modeName == null || modeName.isBlank()) {
            return null;
        }

        String normalized = modeName.trim();
        for (BrakeMode mode : BrakeMode.values()) {
            if (mode.name().equalsIgnoreCase(normalized)) {
                return mode;
            }
        }

        return null;
    }

    private static Scriptable scriptable(Scriptable object, String name) {
        Object value = ScriptableObject.getProperty(object, name);
        return value instanceof Scriptable scriptable ? scriptable : null;
    }

    private static boolean wasAssigned(Scriptable object, String name) {
        return object instanceof TrackingNativeObject tracking && tracking.wasAssigned(name);
    }

    private static Float assignedMotionValue(Scriptable object, String name) {
        if (!wasAssigned(object, name)) {
            return null;
        }

        Object value = ScriptableObject.getProperty(object, name);
        if (value == Scriptable.NOT_FOUND || value == null || value == Undefined.instance) {
            return null;
        }

        double number = Context.toNumber(value);
        return Double.isFinite(number) ? (float) number : null;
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

    private static final class TrackingNativeObject extends NativeObject {
        private final Set<String> assignedProperties = new LinkedHashSet<>();
        private boolean trackingWrites;

        void beginWriteTracking() {
            assignedProperties.clear();
            trackingWrites = true;
        }

        boolean wasAssigned(String name) {
            return trackingWrites && assignedProperties.contains(name);
        }

        @Override
        public void put(String name, Scriptable start, Object value) {
            super.put(name, start, value);
            if (trackingWrites && name != null) {
                assignedProperties.add(name);
            }
        }
    }
}
