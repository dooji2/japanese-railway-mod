package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.sound.TrainSoundRegistry;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.client.sound.RailCrossingSoundManager;
import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainElectricConfig;
import com.dooji.jrm.train.TrainMotorEntry;
import com.dooji.jrm.train.TrainMotorTable;
import com.dooji.jrm.train.TrainMoveConfig;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainSuspensionConfig;
import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.format.openbve.TrainDatDefinition;
import com.dooji.jrm.train.format.openbve.TrainDatParser;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import com.dooji.jrm.train.simulation.BrakeSystemType;
import com.dooji.jrm.train.simulation.TrainBrakeCylinderConfig;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.script.TrainScriptDefinition;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.dooji.jrm.util.JRMResourceUtil;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TrainModelRegistry implements ResourceManagerReloadListener {
    public static final TrainModelRegistry instance = new TrainModelRegistry();
    private static final ResourceLocation registryId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_models");
    private static final Map<ResourceLocation, TrainModel> models = new LinkedHashMap<>();
    private static final Map<ResourceLocation, TrainModelOption> options = new LinkedHashMap<>();

    public static TrainModel get(ResourceLocation modelId) {
        TrainModel model = models.get(modelId);
        if (model != null) {
            return model;
        }

        return models.get(TrainRegistry.defaultId);
    }

    public String getName() {
        return registryId.toString();
    }

    public static List<TrainModelOption> listOptions() {
        return List.copyOf(options.values());
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        TrainSoundManager.stopAll();
        RailCrossingSoundManager.stopAll();
        BmpTextureLoader.reset();
        models.clear();
        options.clear();
        TrainRegistry.clear();
        TrainSoundRegistry.clear();
        TrainScriptRegistry.clear();
        TrainRegistry.bootstrap();
        Map<ResourceLocation, Resource> resources = manager.listResources("trains", path -> path.getPath().endsWith("train.json"));
        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(entry.getValue().open()))) {
                JsonObject root = GsonHelper.parse(reader);
                JsonArray trains = root.has("trains") ? GsonHelper.getAsJsonArray(root, "trains") : new JsonArray();
                for (JsonElement element : trains) {
                    if (!element.isJsonObject()) {
                        continue;
                    }

                    JsonObject trainObject = element.getAsJsonObject();
                    String trainIdRaw = GsonHelper.getAsString(trainObject, "id", "");
                    if (trainIdRaw.isEmpty()) {
                        continue;
                    }

                    ResourceLocation trainModelId = parseId(trainIdRaw);
                    JsonObject uiObject = GsonHelper.getAsJsonObject(trainObject, "ui");
                    ResourceLocation icon = parsePath(GsonHelper.getAsString(uiObject, "icon"));
                    ResourceLocation details = parsePath(GsonHelper.getAsString(uiObject, "details"));
                    ResourceLocation descriptionText = parsePath(GsonHelper.getAsString(uiObject, "descriptionText"));
                    JsonObject modelObject = GsonHelper.getAsJsonObject(trainObject, "model");
                    ResourceLocation bodyModelPath = parsePath(GsonHelper.getAsString(modelObject, "obj"));
                    ResourceLocation bodyMaterialPath = parsePath(GsonHelper.getAsString(modelObject, "mtl"));
                    ModelTransform bodyTransform = ModelTransform.fromJson(modelObject.has("transform") ? GsonHelper.getAsJsonObject(modelObject, "transform") : null);
                    ObjModel body = ObjModel.load(manager, bodyModelPath, bodyMaterialPath);
                    if (body == null) {
                        Constants.LOGGER.warn("Train model {} missing body OBJ", trainModelId);
                        continue;
                    }

                    ObjModel bogie = null;
                    ModelTransform bogieTransform = ModelTransform.identity();
                    JsonObject bogieModelObject = trainObject.has("bogieModel") ? GsonHelper.getAsJsonObject(trainObject, "bogieModel") : null;
                    if (bogieModelObject != null) {
                        ResourceLocation bogieModelPath = parsePath(GsonHelper.getAsString(bogieModelObject, "obj"));
                        ResourceLocation bogieMaterialPath = parsePath(GsonHelper.getAsString(bogieModelObject, "mtl"));
                        bogieTransform = ModelTransform.fromJson(bogieModelObject.has("transform") ? GsonHelper.getAsJsonObject(bogieModelObject, "transform") : null);
                        bogie = ObjModel.load(manager, bogieModelPath, bogieMaterialPath);
                    }

                    ObjModel underTrain = null;
                    ModelTransform underTrainTransform = ModelTransform.identity();
                    JsonObject underTrainModelObject = trainObject.has("underTrainModel") ? GsonHelper.getAsJsonObject(trainObject, "underTrainModel") : null;
                    if (underTrainModelObject != null) {
                        ResourceLocation underTrainModelPath = parsePath(GsonHelper.getAsString(underTrainModelObject, "obj"));
                        ResourceLocation underTrainMaterialPath = parsePath(GsonHelper.getAsString(underTrainModelObject, "mtl"));
                        underTrainTransform = ModelTransform.fromJson(underTrainModelObject.has("transform") ? GsonHelper.getAsJsonObject(underTrainModelObject, "transform") : null);
                        underTrain = ObjModel.load(manager, underTrainModelPath, underTrainMaterialPath);
                    }

                    boolean backfaceCulling = GsonHelper.getAsBoolean(trainObject, "backfaceCulling", false);
                    Set<String> additiveMaterials = parseBlendMaterials(trainObject, "additive");
                    models.put(trainModelId, new TrainModel(body, bogie, bodyTransform, bogieTransform, underTrain, underTrainTransform, backfaceCulling, additiveMaterials));
                    options.put(trainModelId, new TrainModelOption(trainModelId, icon, details, descriptionText));

                    TrainDefinition fallback = TrainRegistry.getDefault();
                    double length = GsonHelper.getAsDouble(trainObject, "length", fallback.bodyLength());
                    double width = GsonHelper.getAsDouble(trainObject, "width", fallback.bodyWidth());
                    double height = GsonHelper.getAsDouble(trainObject, "height", fallback.bodyHeight());
                    double bogieWidth = trainObject.has("bogieModelWidth") ? GsonHelper.getAsDouble(trainObject, "bogieModelWidth") : (trainObject.has("bogieWidth") ? GsonHelper.getAsDouble(trainObject, "bogieWidth") : fallback.bogieWidth());
                    if (!Double.isFinite(bogieWidth) || bogieWidth <= 0.0) {
                        bogieWidth = fallback.bogieWidth();
                    }

                    double bogieHeight = trainObject.has("bogieModelHeight") ? GsonHelper.getAsDouble(trainObject, "bogieModelHeight") : fallback.bogieHeight();
                    if (!Double.isFinite(bogieHeight) || bogieHeight <= 0.0) {
                        bogieHeight = fallback.bogieHeight();
                    }

                    double bogieLength = trainObject.has("bogieModelLength") ? GsonHelper.getAsDouble(trainObject, "bogieModelLength") : (trainObject.has("bogieLength") ? GsonHelper.getAsDouble(trainObject, "bogieLength") : fallback.bogieLength());
                    if (!Double.isFinite(bogieLength) || bogieLength <= 0.0) {
                        bogieLength = fallback.bogieLength();
                    }

                    double bogieOffsetY = trainObject.has("bogieOffsetY") ? GsonHelper.getAsDouble(trainObject, "bogieOffsetY") : (trainObject.has("bogieHeight") ? GsonHelper.getAsDouble(trainObject, "bogieHeight") : fallback.bogieOffsetY());
                    if (!Double.isFinite(bogieOffsetY)) {
                        bogieOffsetY = fallback.bogieOffsetY();
                    }

                    double frontInset = fallback.frontBogieOffset();
                    double rearInset = fallback.rearBogieOffset();
                    if (trainObject.has("bogies") && trainObject.get("bogies").isJsonArray()) {
                        JsonArray bogies = trainObject.getAsJsonArray("bogies");
                        for (int i = 0; i < bogies.size(); i++) {
                            JsonElement bogieEl = bogies.get(i);
                            if (!bogieEl.isJsonObject()) {
                                continue;
                            }

                            JsonObject bogieJson = bogieEl.getAsJsonObject();
                            String bogieId = GsonHelper.getAsString(bogieJson, "id", "");
                            double offset = GsonHelper.getAsDouble(bogieJson, "offset", 0.0);
                            if (offset < 0.0) {
                                offset = Math.abs(offset);
                            }

                            if ("front".equals(bogieId) || (bogieId.isEmpty() && i == 0)) {
                                frontInset = offset;
                            } else if ("rear".equals(bogieId) || (bogieId.isEmpty() && i == 1)) {
                                rearInset = offset;
                            }
                        }
                    }

                    double bogieSpacing = length - frontInset - rearInset;
                    if (bogieSpacing <= 0.0) {
                        bogieSpacing = fallback.bogieSpacing();
                    }

                    double maxSpeedKmh = trainObject.has("maxSpeedKmh") ? GsonHelper.getAsDouble(trainObject, "maxSpeedKmh") : fallback.maxSpeedKmh();
                    double accelKmhPerSec = trainObject.has("accelerationKmhPerSec") ? GsonHelper.getAsDouble(trainObject, "accelerationKmhPerSec") : fallback.accelerationKmhPerSec();
                    ResourceLocation soundConfigPath = null;
                    if (trainObject.has("soundCfg")) {
                        soundConfigPath = parsePath(GsonHelper.getAsString(trainObject, "soundCfg"));
                    } else if (fallback.soundConfig() != null) {
                        soundConfigPath = fallback.soundConfig();
                    }

                    ResourceLocation trainDatPath = null;
                    if (trainObject.has("trainDat")) {
                        trainDatPath = parsePath(GsonHelper.getAsString(trainObject, "trainDat"));
                    }

                    if (trainDatPath == null) {
                        ResourceLocation basePath = soundConfigPath != null ? soundConfigPath : bodyModelPath;
                        if (basePath != null) {
                            String folder = basePath.getPath();
                            int lastSlashIndex = folder.lastIndexOf('/');
                            if (lastSlashIndex > 0) {
                                folder = folder.substring(0, lastSlashIndex);
                                trainDatPath = ResourceLocation.fromNamespaceAndPath(basePath.getNamespace(), folder + "/train.dat");
                            }
                        }
                    }

                    TrainDatDefinition trainDatDefinition = TrainDatParser.load(manager, trainDatPath).orElse(null);

                    double weight = resolveWeight(trainObject, trainDatDefinition, fallback);

                    double serviceBrake = fallback.serviceBrakeDecelKmhPerSec();
                    if (trainDatDefinition != null && trainDatDefinition.serviceDecelKmhPerSec() > 0.0) {
                        serviceBrake = trainDatDefinition.serviceDecelKmhPerSec();
                    } else if (trainObject.has("serviceBrakeDecelKmhPerSec")) {
                        serviceBrake = GsonHelper.getAsDouble(trainObject, "serviceBrakeDecelKmhPerSec");
                    } else if (trainObject.has("brakeDecelKmhPerSec")) {
                        serviceBrake = GsonHelper.getAsDouble(trainObject, "brakeDecelKmhPerSec");
                    }

                    double emergencyBrake = trainObject.has("emergencyBrakeDecelKmhPerSec") ? GsonHelper.getAsDouble(trainObject, "emergencyBrakeDecelKmhPerSec") : fallback.emergencyBrakeDecelKmhPerSec();
                    if (emergencyBrake <= 0.0) {
                        emergencyBrake = serviceBrake;
                    }

                    int powerNotches = trainObject.has("powerNotches") ? GsonHelper.getAsInt(trainObject, "powerNotches") : (trainDatDefinition != null && trainDatDefinition.powerNotches() > 0 ? trainDatDefinition.powerNotches() : fallback.powerNotches());
                    if (powerNotches <= 0) {
                        powerNotches = fallback.powerNotches();
                    }

                    int brakeNotches = trainObject.has("brakeNotches") ? GsonHelper.getAsInt(trainObject, "brakeNotches") : (trainDatDefinition != null && trainDatDefinition.brakeNotches() > 0 ? trainDatDefinition.brakeNotches() : fallback.brakeNotches());
                    if (brakeNotches <= 0) {
                        brakeNotches = fallback.brakeNotches();
                    }

                    double rollingResistance = trainDatDefinition != null ? trainDatDefinition.rollingResistance() : (trainObject.has("rollingResistance") ? GsonHelper.getAsDouble(trainObject, "rollingResistance") : fallback.rollingResistance());
                    double aeroDrag = trainDatDefinition != null ? trainDatDefinition.aeroDrag() : (trainObject.has("aeroDrag") ? GsonHelper.getAsDouble(trainObject, "aeroDrag") : fallback.aeroDrag());
                    TrainPressureConfig pressure = parsePressure(trainObject, trainDatDefinition != null ? trainDatDefinition.pressure() : fallback.pressure());
                    TrainMoveConfig move = parseMove(trainObject, trainDatDefinition != null ? trainDatDefinition.move() : fallback.move());
                    TrainBrakeCylinderConfig brakeCylinder = parseBrakeCylinder(trainObject, fallback.brakeCylinder());
                    TrainMotorTable motorTable = parseMotorTable(trainObject, trainDatDefinition != null ? trainDatDefinition.motorTable() : fallback.motorTable());
                    List<TrainAccelCurve> accelCurves = parseAccelCurves(trainObject, trainDatDefinition != null && !trainDatDefinition.accelCurves().isEmpty() ? trainDatDefinition.accelCurves() : fallback.accelCurves());
                    TrainSuspensionConfig suspension = parseSuspension(trainObject, fallback.suspension());
                    List<TrainSeatDefinition> seats = parseSeats(trainObject);
                    TrainDoorConfig doors = parseDoors(trainObject, body);
                    List<String> interiorLights = parseInteriorLights(trainObject, body);
                    List<TrainScriptDefinition> scripts = parseScripts(trainObject, entry.getKey());
                    double carLengthMeters = trainObject.has("carLength_m") ? GsonHelper.getAsDouble(trainObject, "carLength_m") : length;
                    double carMassKg = trainObject.has("carMass_kg") ? GsonHelper.getAsDouble(trainObject, "carMass_kg") : weight * 1000.0;
                    double couplerFront = length * 0.5;
                    double couplerRear = -length * 0.5;
                    if (trainObject.has("couplers") && trainObject.get("couplers").isJsonObject()) {
                        JsonObject couplers = trainObject.getAsJsonObject("couplers");
                        if (couplers.has("front")) {
                            couplerFront = GsonHelper.getAsDouble(couplers, "front", couplerFront);
                        }

                        if (couplers.has("rear")) {
                            couplerRear = GsonHelper.getAsDouble(couplers, "rear", couplerRear);
                        }
                    }

                    double brakeForcePerKpaN = trainObject.has("brakeForcePerKpa_N") ? GsonHelper.getAsDouble(trainObject, "brakeForcePerKpa_N") : 0.0;
                    double brakeEfficiency = trainObject.has("brakeEfficiency") ? GsonHelper.getAsDouble(trainObject, "brakeEfficiency") : 1.0;
                    double maxBrakeForcePerCarN = trainObject.has("maxBrakeForcePerCar_N") ? GsonHelper.getAsDouble(trainObject, "maxBrakeForcePerCar_N") : 0.0;
                    BrakeSystemType brakeSystemType = fallback.brakeSystemType();
                    if (trainObject.has("brakeSystemType")) {
                        String brakeSystemTypeName = GsonHelper.getAsString(trainObject, "brakeSystemType", brakeSystemType.name());
                        try {
                            brakeSystemType = BrakeSystemType.valueOf(brakeSystemTypeName.toUpperCase());
                        } catch (IllegalArgumentException ignored) {
                            brakeSystemType = fallback.brakeSystemType();
                        }
                    }

                    double bcVolumeM3 = trainObject.has("bcVolume_m3") ? GsonHelper.getAsDouble(trainObject, "bcVolume_m3") : fallback.bcVolumeM3();
                    double mrVolumeM3 = trainObject.has("mrVolume_m3") ? GsonHelper.getAsDouble(trainObject, "mrVolume_m3") : fallback.mrVolumeM3();
                    double applyPortAreaM2 = trainObject.has("applyPortArea_m2") ? GsonHelper.getAsDouble(trainObject, "applyPortArea_m2") : fallback.applyPortAreaM2();
                    double releasePortAreaM2 = trainObject.has("releasePortArea_m2") ? GsonHelper.getAsDouble(trainObject, "releasePortArea_m2") : fallback.releasePortAreaM2();
                    double emergencyPortAreaM2 = trainObject.has("emergencyPortArea_m2") ? GsonHelper.getAsDouble(trainObject, "emergencyPortArea_m2") : fallback.emergencyPortAreaM2();
                    double dischargeCoeff = trainObject.has("dischargeCoeff") ? GsonHelper.getAsDouble(trainObject, "dischargeCoeff") : fallback.dischargeCoeff();
                    double emergencyBpDropRateKpaPerS = trainObject.has("emergencyBpDropRateKpaPerS") ? GsonHelper.getAsDouble(trainObject, "emergencyBpDropRateKpaPerS") : fallback.emergencyBpDropRateKpaPerS();
                    double emergencyBpAbsoluteKpa = trainObject.has("emergencyBpAbsoluteKpa") ? GsonHelper.getAsDouble(trainObject, "emergencyBpAbsoluteKpa") : fallback.emergencyBpAbsoluteKpa();
                    double lapDeadbandKpa = trainObject.has("lapDeadbandKpa") ? GsonHelper.getAsDouble(trainObject, "lapDeadbandKpa") : fallback.lapDeadbandKpa();
                    TrainAtsType atsType = fallback.atsType();
                    if (trainObject.has("atsType")) {
                        String atsTypeName = GsonHelper.getAsString(trainObject, "atsType", atsType.name());
                        atsType = TrainAtsType.fromString(atsTypeName);
                    }

                    TrainAtsPConfig atsPConfig = fallback.atsPConfig();
                    if (trainObject.has("atsP") && trainObject.get("atsP").isJsonObject()) {
                        JsonObject atsP = trainObject.getAsJsonObject("atsP");
                        double serviceDecelKmhPerSec = GsonHelper.getAsDouble(atsP, "serviceDecelKmhPerSec", fallback.serviceBrakeDecelKmhPerSec());
                        double emergencyDecelKmhPerSec = GsonHelper.getAsDouble(atsP, "emergencyDecelKmhPerSec", fallback.emergencyBrakeDecelKmhPerSec());
                        double patternMarginM = GsonHelper.getAsDouble(atsP, "patternMarginM", atsPConfig != null ? atsPConfig.patternMarginM() : 30.0);
                        double warningSpeedMarginKmh = GsonHelper.getAsDouble(atsP, "warningSpeedMarginKmh", atsPConfig != null ? atsPConfig.warningSpeedMarginKmh() : 2.0);
                        double brakeDelayS = GsonHelper.getAsDouble(atsP, "brakeDelayS", atsPConfig != null ? atsPConfig.brakeDelayS() : 0.8);
                        double approachSpeedKmh = GsonHelper.getAsDouble(atsP, "approachSpeedKmh", atsPConfig != null ? atsPConfig.approachSpeedKmh() : 45.0);
                        double serviceOverspeedTimeS = GsonHelper.getAsDouble(atsP, "serviceOverspeedTimeS", atsPConfig != null ? atsPConfig.serviceOverspeedTimeS() : 0.2);
                        double emergencyOverspeedTimeS = GsonHelper.getAsDouble(atsP, "emergencyOverspeedTimeS", atsPConfig != null ? atsPConfig.emergencyOverspeedTimeS() : 0.5);
                        double releaseHysteresisKmh = GsonHelper.getAsDouble(atsP, "releaseHysteresisKmh", atsPConfig != null ? atsPConfig.releaseHysteresisKmh() : 1.0);
                        double speedFilterTauS = GsonHelper.getAsDouble(atsP, "speedFilterTauS", atsPConfig != null ? atsPConfig.speedFilterTauS() : 0.0);
                        double emergencyOverspeedKmh = GsonHelper.getAsDouble(atsP, "emergencyOverspeedKmh", atsPConfig != null ? atsPConfig.emergencyOverspeedKmh() : 8.0);
                        double serviceToEmergencyDelayS = GsonHelper.getAsDouble(atsP, "serviceToEmergencyDelayS", atsPConfig != null ? atsPConfig.serviceToEmergencyDelayS() : 2.0);
                        double brakeReleaseDelayS = GsonHelper.getAsDouble(atsP, "brakeReleaseDelayS", atsPConfig != null ? atsPConfig.brakeReleaseDelayS() : 0.5);
                        double stopPointWindowM = GsonHelper.getAsDouble(atsP, "stopPointWindowM", atsPConfig != null ? atsPConfig.stopPointWindowM() : 0.5);
                        double stopPointSpeedKmh = GsonHelper.getAsDouble(atsP, "stopPointSpeedKmh", atsPConfig != null ? atsPConfig.stopPointSpeedKmh() : 1.0);
                        atsPConfig = new TrainAtsPConfig(
                                serviceDecelKmhPerSec, emergencyDecelKmhPerSec, patternMarginM, warningSpeedMarginKmh,
                                brakeDelayS, approachSpeedKmh, serviceOverspeedTimeS, emergencyOverspeedTimeS,
                                releaseHysteresisKmh, speedFilterTauS, emergencyOverspeedKmh, serviceToEmergencyDelayS,
                                brakeReleaseDelayS, stopPointWindowM, stopPointSpeedKmh
                        );
                    }

                    TrainElectricConfig trainElectricConfig = fallback.electric();
                    if (trainObject.has("electric") && trainObject.get("electric").isJsonObject()) {
                        JsonObject electricObject = trainObject.getAsJsonObject("electric");
                        double lineVoltageV = GsonHelper.getAsDouble(electricObject, "lineVoltage_V", trainElectricConfig != null ? trainElectricConfig.lineVoltageV() : 1500.0);
                        double motorRatedPowerKw = GsonHelper.getAsDouble(electricObject, "motorRatedPower_kW", trainElectricConfig != null ? trainElectricConfig.motorRatedPowerKw() : 0.0);
                        double motorRatedCurrentA = GsonHelper.getAsDouble(electricObject, "motorRatedCurrent_A", trainElectricConfig != null ? trainElectricConfig.motorRatedCurrentA() : 0.0);
                        double motorRatedSpeedRpm = GsonHelper.getAsDouble(electricObject, "motorRatedSpeed_rpm", trainElectricConfig != null ? trainElectricConfig.motorRatedSpeedRpm() : 0.0);
                        double gearRatio = GsonHelper.getAsDouble(electricObject, "gearRatio", trainElectricConfig != null ? trainElectricConfig.gearRatio() : 5.6);
                        double wheelRadiusM = GsonHelper.getAsDouble(electricObject, "wheelRadius_m", trainElectricConfig != null ? trainElectricConfig.wheelRadiusM() : 0.43);
                        int motorCount = GsonHelper.getAsInt(electricObject, "motorCount", trainElectricConfig != null ? trainElectricConfig.motorCount() : 4);
                        double currentLimitA = GsonHelper.getAsDouble(electricObject, "currentLimit_A", trainElectricConfig != null ? trainElectricConfig.currentLimitA() : 0.0);
                        double currentLimitEmptyA = GsonHelper.getAsDouble(electricObject, "currentLimitEmpty_A", trainElectricConfig != null ? trainElectricConfig.currentLimitEmptyA() : 0.0);
                        double currentLimitFullA = GsonHelper.getAsDouble(electricObject, "currentLimitFull_A", trainElectricConfig != null ? trainElectricConfig.currentLimitFullA() : 0.0);
                        double fullLoadMassKg = GsonHelper.getAsDouble(electricObject, "fullLoadMass_kg", trainElectricConfig != null ? trainElectricConfig.fullLoadMassKg() : 0.0);
                        double efficiency = GsonHelper.getAsDouble(electricObject, "efficiency", trainElectricConfig != null ? trainElectricConfig.efficiency() : 0.9);
                        List<Double> notchCurrentA = trainElectricConfig != null ? trainElectricConfig.notchCurrentA() : List.of();
                        if (electricObject.has("notchCurrent_A") && electricObject.get("notchCurrent_A").isJsonArray()) {
                            JsonArray notchCurrentArray = electricObject.getAsJsonArray("notchCurrent_A");
                            List<Double> values = new ArrayList<>();
                            for (JsonElement notchElement : notchCurrentArray) {
                                if (notchElement != null && notchElement.isJsonPrimitive()) {
                                    double value = notchElement.getAsDouble();
                                    if (Double.isFinite(value) && value >= 0.0) {
                                        values.add(value);
                                    }
                                }
                            }

                            notchCurrentA = values;
                        }

                        double currentRiseRateAps = GsonHelper.getAsDouble(electricObject, "currentRiseRate_Aps", trainElectricConfig != null ? trainElectricConfig.currentRiseRateAps() : 0.0);
                        double currentFallRateAps = GsonHelper.getAsDouble(electricObject, "currentFallRate_Aps", trainElectricConfig != null ? trainElectricConfig.currentFallRateAps() : 0.0);
                        trainElectricConfig = new TrainElectricConfig(
                                lineVoltageV, motorRatedPowerKw, motorRatedCurrentA, motorRatedSpeedRpm,
                                gearRatio, wheelRadiusM, motorCount, currentLimitA,
                                currentLimitEmptyA, currentLimitFullA, fullLoadMassKg, efficiency,
                                notchCurrentA, currentRiseRateAps, currentFallRateAps
                        );
                    }

                    boolean motorized = GsonHelper.getAsBoolean(trainObject, "motorized", trainElectricConfig != null && trainElectricConfig.isValid());
                    boolean hasPantograph = GsonHelper.getAsBoolean(trainObject, "hasPantograph", motorized);
                    double collectorCurrentLimitA = GsonHelper.getAsDouble(trainObject, "collectorCurrentLimit_A", hasPantograph && trainElectricConfig != null ? trainElectricConfig.currentLimitA(carMassKg, carMassKg) : 0.0);
                    boolean hasCompressor = GsonHelper.getAsBoolean(trainObject, "hasCompressor", motorized);

                    TrainDefinition trainDefinition = new TrainDefinition(
                            trainModelId, bogieSpacing, frontInset, rearInset,
                            (float) length, (float) width, (float) height, (float) bogieLength,
                            (float) bogieWidth, (float) bogieHeight, (float) bogieOffsetY, fallback.railOffset(),
                            maxSpeedKmh, accelKmhPerSec, weight, serviceBrake,
                            emergencyBrake, powerNotches, brakeNotches, rollingResistance,
                            aeroDrag, pressure, move, brakeCylinder,
                            motorTable, accelCurves, soundConfigPath, doors,
                            seats, interiorLights, scripts, carLengthMeters,
                            carMassKg, couplerFront, couplerRear, brakeForcePerKpaN,
                            brakeEfficiency, maxBrakeForcePerCarN, brakeSystemType, bcVolumeM3,
                            mrVolumeM3, applyPortAreaM2, releasePortAreaM2, emergencyPortAreaM2,
                            dischargeCoeff, emergencyBpDropRateKpaPerS, emergencyBpAbsoluteKpa, lapDeadbandKpa,
                            atsType, atsPConfig, trainElectricConfig,
                            motorized, hasPantograph, collectorCurrentLimitA, hasCompressor,
                            suspension,
                            fallback.suspensionPivotY(), fallback.suspensionPivotZ()
                    );

                    TrainRegistry.register(trainModelId, trainDefinition);
                    TrainSoundRegistry.load(manager, trainModelId, soundConfigPath);
                    TrainScriptRegistry.load(manager, trainModelId, scripts);
                }
            } catch (Exception exception) {
                Constants.LOGGER.warn("Failed to load train models from {}", entry.getKey(), exception);
            }
        }
    }

    private static ResourceLocation parsePath(String value) {
        return JRMResourceUtil.parsePath(value);
    }

    private static ResourceLocation parseId(String value) {
        return JRMResourceUtil.parseId(value);
    }

    private static List<TrainSeatDefinition> parseSeats(JsonObject train) {
        if (!train.has("seats") || !train.get("seats").isJsonArray()) {
            return List.of();
        }

        JsonArray seats = train.getAsJsonArray("seats");
        if (seats.isEmpty()) {
            return List.of();
        }

        List<TrainSeatDefinition> parsed = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            JsonElement seatElement = seats.get(i);
            if (!seatElement.isJsonObject()) {
                continue;
            }

            JsonObject seat = seatElement.getAsJsonObject();
            String typeRaw = GsonHelper.getAsString(seat, "type", "passenger");
            String facingRaw = GsonHelper.getAsString(seat, "direction", "front");
            double x = GsonHelper.getAsDouble(seat, "x", 0.0);
            double y = GsonHelper.getAsDouble(seat, "y", 0.0);
            double z = GsonHelper.getAsDouble(seat, "z", 0.0);
            TrainSeatType type = TrainSeatType.fromString(typeRaw);
            TrainSeatFacing facing = TrainSeatFacing.fromString(facingRaw);
            parsed.add(new TrainSeatDefinition(type, facing, x, y, z));
        }

        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static List<String> parseInteriorLights(JsonObject train, ObjModel model) {
        if (model == null || !train.has("interiorLights") || !train.get("interiorLights").isJsonArray()) {
            return List.of();
        }

        JsonArray lights = train.getAsJsonArray("interiorLights");
        if (lights.isEmpty()) {
            return List.of();
        }

        Map<String, ObjModel.Bounds> bounds = model.materialBounds();
        LinkedHashSet<String> resolved = new LinkedHashSet<>();
        for (JsonElement element : lights) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                continue;
            }

            String name = element.getAsString();
            if (name.isEmpty()) {
                continue;
            }

            String prefix = interiorPrefix(name);
            if (bounds.containsKey(prefix)) {
                resolved.add(prefix);
                continue;
            }

            for (String material : bounds.keySet()) {
                if (material.startsWith(prefix)) {
                    resolved.add(material);
                }
            }
        }

        return resolved.isEmpty() ? List.of() : List.copyOf(resolved);
    }

    private static String interiorPrefix(String value) {
        if (value.endsWith("*")) {
            return value.substring(0, value.length() - 1);
        }

        return value;
    }

    private static double resolveWeight(JsonObject train, TrainDatDefinition trainDatDefinition, TrainDefinition fallback) {
        if (train.has("weight")) {
            return GsonHelper.getAsDouble(train, "weight", fallback.weight());
        }

        boolean hasCarComposition = train.has("motorCarMass_t") || train.has("motorCars")
                || train.has("trailerCarMass_t") || train.has("trailerCars")
                || train.has("motorCarMass") || train.has("trailerCarMass");
        if (hasCarComposition) {
            double motorCarMass = train.has("motorCarMass_t") ? GsonHelper.getAsDouble(train, "motorCarMass_t", 0.0) : GsonHelper.getAsDouble(train, "motorCarMass", 0.0);
            int motorCars = GsonHelper.getAsInt(train, "motorCars", 0);
            double trailerCarMass = train.has("trailerCarMass_t") ? GsonHelper.getAsDouble(train, "trailerCarMass_t", 0.0) : GsonHelper.getAsDouble(train, "trailerCarMass", 0.0);
            int trailerCars = GsonHelper.getAsInt(train, "trailerCars", 0);
            double computedWeight = motorCarMass * Math.max(0, motorCars) + trailerCarMass * Math.max(0, trailerCars);
            if (computedWeight > 0.0) {
                return computedWeight;
            }
        }

        if (trainDatDefinition != null && trainDatDefinition.totalWeight() > 0.0) {
            return trainDatDefinition.totalWeight();
        }

        return fallback.weight();
    }

    private static TrainPressureConfig parsePressure(JsonObject train, TrainPressureConfig fallback) {
        if (!train.has("pressure") || !train.get("pressure").isJsonObject()) {
            return fallback;
        }

        JsonObject pressureObject = train.getAsJsonObject("pressure");
        double serviceMaxKpa = GsonHelper.getAsDouble(pressureObject, "brakeCylinderServiceMaxKpa", fallback.brakeCylinderServiceMaxKpa());
        double emergencyMaxKpa = GsonHelper.getAsDouble(pressureObject, "brakeCylinderEmergencyMaxKpa", fallback.brakeCylinderEmergencyMaxKpa());
        double mainReservoirMinKpa = GsonHelper.getAsDouble(pressureObject, "mainReservoirMinKpa", fallback.mainReservoirMinKpa());
        double mainReservoirMaxKpa = GsonHelper.getAsDouble(pressureObject, "mainReservoirMaxKpa", fallback.mainReservoirMaxKpa());
        double brakePipeNormalKpa = GsonHelper.getAsDouble(pressureObject, "brakePipeNormalKpa", fallback.brakePipeNormalKpa());
        return new TrainPressureConfig(serviceMaxKpa, emergencyMaxKpa, mainReservoirMinKpa, mainReservoirMaxKpa, brakePipeNormalKpa);
    }

    private static TrainSuspensionConfig parseSuspension(JsonObject train, TrainSuspensionConfig fallback) {
        TrainSuspensionConfig defaults = fallback != null ? fallback : TrainSuspensionConfig.defaults();
        if (!train.has("suspension") || !train.get("suspension").isJsonObject()) {
            return defaults;
        }

        JsonObject suspensionObject = train.getAsJsonObject("suspension");
        return new TrainSuspensionConfig(
                GsonHelper.getAsDouble(suspensionObject, "motionScale", defaults.motionScale()),
                GsonHelper.getAsDouble(suspensionObject, "dampingScale", defaults.dampingScale()),
                GsonHelper.getAsDouble(suspensionObject, "rollResponse", defaults.rollResponse()),
                GsonHelper.getAsDouble(suspensionObject, "pitchResponse", defaults.pitchResponse()),
                GsonHelper.getAsDouble(suspensionObject, "swayResponse", defaults.swayResponse()),
                GsonHelper.getAsDouble(suspensionObject, "heaveResponse", defaults.heaveResponse()),
                GsonHelper.getAsDouble(suspensionObject, "huntingStartKmh", defaults.huntingStartKmh()),
                GsonHelper.getAsDouble(suspensionObject, "huntingFullKmh", defaults.huntingFullKmh()),
                GsonHelper.getAsDouble(suspensionObject, "huntingStrength", defaults.huntingStrength()),
                GsonHelper.getAsDouble(suspensionObject, "comfortSoftLimitScale", defaults.comfortSoftLimitScale()),
                GsonHelper.getAsDouble(suspensionObject, "responsiveness", defaults.responsiveness())
        );
    }

    private static TrainMoveConfig parseMove(JsonObject train, TrainMoveConfig fallback) {
        if (!train.has("move") || !train.get("move").isJsonObject()) {
            return fallback;
        }

        JsonObject moveObject = train.getAsJsonObject("move");
        double upRateKpaPerSec = GsonHelper.getAsDouble(moveObject, "brakeCylinderUpRateKpaPerSec", fallback.brakeCylinderUpRateKpaPerSec());
        double downRateKpaPerSec = GsonHelper.getAsDouble(moveObject, "brakeCylinderDownRateKpaPerSec", fallback.brakeCylinderDownRateKpaPerSec());
        return new TrainMoveConfig(upRateKpaPerSec, downRateKpaPerSec);
    }

    private static TrainMotorTable parseMotorTable(JsonObject train, TrainMotorTable fallback) {
        if (!train.has("motorTable") || !train.get("motorTable").isJsonObject()) {
            return fallback;
        }

        JsonObject motorTableObject = train.getAsJsonObject("motorTable");
        List<TrainMotorEntry> p1 = parseMotorEntries(motorTableObject, "p1", fallback.p1());
        List<TrainMotorEntry> p2 = parseMotorEntries(motorTableObject, "p2", fallback.p2());
        List<TrainMotorEntry> b1 = parseMotorEntries(motorTableObject, "b1", fallback.b1());
        List<TrainMotorEntry> b2 = parseMotorEntries(motorTableObject, "b2", fallback.b2());
        return new TrainMotorTable(p1, p2, b1, b2);
    }

    private static List<TrainMotorEntry> parseMotorEntries(JsonObject motorTableObject, String key, List<TrainMotorEntry> fallback) {
        if (!motorTableObject.has(key) || !motorTableObject.get(key).isJsonArray()) {
            return fallback;
        }

        JsonArray entries = motorTableObject.getAsJsonArray(key);
        if (entries.isEmpty()) {
            return List.of();
        }

        List<TrainMotorEntry> parsed = new ArrayList<>();
        for (JsonElement entryElement : entries) {
            if (!entryElement.isJsonObject()) {
                continue;
            }

            JsonObject entryObject = entryElement.getAsJsonObject();
            int soundIndex = GsonHelper.getAsInt(entryObject, "soundIndex", 0);
            float pitch = (float) GsonHelper.getAsDouble(entryObject, "pitch", 1.0);
            float volume = (float) GsonHelper.getAsDouble(entryObject, "volume", 1.0);
            parsed.add(new TrainMotorEntry(soundIndex, pitch, volume));
        }

        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static List<TrainAccelCurve> parseAccelCurves(JsonObject train, List<TrainAccelCurve> fallback) {
        if (!train.has("accelCurves") || !train.get("accelCurves").isJsonArray()) {
            return fallback;
        }

        JsonArray accelCurveArray = train.getAsJsonArray("accelCurves");
        if (accelCurveArray.isEmpty()) {
            return List.of();
        }

        List<TrainAccelCurve> parsed = new ArrayList<>();
        for (JsonElement curveElement : accelCurveArray) {
            if (!curveElement.isJsonObject()) {
                continue;
            }

            JsonObject curveObject = curveElement.getAsJsonObject();
            double a0 = GsonHelper.getAsDouble(curveObject, "a0", 0.0);
            double a1 = GsonHelper.getAsDouble(curveObject, "a1", 0.0);
            double v1 = GsonHelper.getAsDouble(curveObject, "v1", 1.0);
            double v2 = GsonHelper.getAsDouble(curveObject, "v2", v1);
            double exponent = GsonHelper.getAsDouble(curveObject, "exponent", 1.0);
            parsed.add(new TrainAccelCurve(a0, a1, v1, v2, exponent));
        }

        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static TrainBrakeCylinderConfig parseBrakeCylinder(JsonObject train, TrainBrakeCylinderConfig fallback) {
        if (!train.has("brakeCylinder") || !train.get("brakeCylinder").isJsonObject()) {
            return fallback;
        }

        JsonObject brakeCylinderObject = train.getAsJsonObject("brakeCylinder");
        double volume = GsonHelper.getAsDouble(brakeCylinderObject, "bcVolume_m3", fallback.bcVolumeM3());
        double applyTau = GsonHelper.getAsDouble(brakeCylinderObject, "serviceApplyTau_s", fallback.serviceApplyTauS());
        double releaseTau = GsonHelper.getAsDouble(brakeCylinderObject, "serviceReleaseTau_s", fallback.serviceReleaseTauS());
        double emergencyMult = GsonHelper.getAsDouble(brakeCylinderObject, "emergencyMultiplier", fallback.emergencyMultiplier());
        double applyDeadband = GsonHelper.getAsDouble(brakeCylinderObject, "applyDeadband_kPa", fallback.applyDeadbandKPa());
        double releaseDeadband = GsonHelper.getAsDouble(brakeCylinderObject, "releaseDeadband_kPa", fallback.releaseDeadbandKPa());
        double emergencyDrop = GsonHelper.getAsDouble(brakeCylinderObject, "emergencyDropRate_kPaPerS", fallback.emergencyDropRateKPaPerS());
        double fullServiceReduction = GsonHelper.getAsDouble(brakeCylinderObject, "fullServiceReduction_kPa", fallback.fullServiceReductionKPa());
        double bcMax = GsonHelper.getAsDouble(brakeCylinderObject, "bcMax_kPa", fallback.bcMaxKPa());
        return new TrainBrakeCylinderConfig(
                volume, applyTau, releaseTau, emergencyMult,
                applyDeadband, releaseDeadband, emergencyDrop, fullServiceReduction,
                bcMax
        );
    }

    private static TrainDoorConfig parseDoors(JsonObject train, ObjModel model) {
        if (!train.has("doors") || !train.get("doors").isJsonObject()) {
            return new TrainDoorConfig(0.0, 0.0, 0.0, 0.0, 0.0, List.of());
        }

        JsonObject doors = train.getAsJsonObject("doors");
        double slideDistance = 0.0;
        if (doors.has("slideDistance")) {
            slideDistance = GsonHelper.getAsDouble(doors, "slideDistance");
        } else if (doors.has("doorWidth")) {
            slideDistance = GsonHelper.getAsDouble(doors, "doorWidth");
        } else if (doors.has("doorSlideDistance")) {
            slideDistance = GsonHelper.getAsDouble(doors, "doorSlideDistance");
        }

        double speedSeconds = doors.has("speedSeconds") ? GsonHelper.getAsDouble(doors, "speedSeconds") : (doors.has("speed") ? GsonHelper.getAsDouble(doors, "speed") : 0.0);
        double soundDelaySeconds = doors.has("soundDelaySeconds") ? GsonHelper.getAsDouble(doors, "soundDelaySeconds") : (doors.has("soundDelay") ? GsonHelper.getAsDouble(doors, "soundDelay") : 0.0);
        double openDelaySeconds = doors.has("openDelaySeconds") ? GsonHelper.getAsDouble(doors, "openDelaySeconds") : (doors.has("openDelay") ? GsonHelper.getAsDouble(doors, "openDelay") : 0.0);
        double closeDelaySeconds = doors.has("closeDelaySeconds") ? GsonHelper.getAsDouble(doors, "closeDelaySeconds") : (doors.has("closeDelay") ? GsonHelper.getAsDouble(doors, "closeDelay") : 0.0);
        if (!doors.has("parts") || !doors.get("parts").isJsonArray()) {
            return new TrainDoorConfig(slideDistance, speedSeconds, soundDelaySeconds, openDelaySeconds, closeDelaySeconds, List.of());
        }

        JsonArray parts = doors.getAsJsonArray("parts");
        if (parts.isEmpty()) {
            return new TrainDoorConfig(slideDistance, speedSeconds, soundDelaySeconds, openDelaySeconds, closeDelaySeconds, List.of());
        }

        List<TrainDoorPart> parsed = new ArrayList<>();
        for (JsonElement partElement : parts) {
            if (!partElement.isJsonObject()) {
                continue;
            }

            JsonObject part = partElement.getAsJsonObject();
            String pattern = GsonHelper.getAsString(part, "pattern", "");
            if (pattern.isEmpty()) {
                continue;
            }

            int count = GsonHelper.getAsInt(part, "count", 0);
            String suffixMode = GsonHelper.getAsString(part, "suffixMode", "number");
            boolean includeBase = GsonHelper.getAsBoolean(part, "includeBase", true);
            TrainDoorSide side = TrainDoorSide.fromString(GsonHelper.getAsString(part, "side", "auto"));
            TrainDoorAxis axis = TrainDoorAxis.fromString(GsonHelper.getAsString(part, "axis", "x"));
            double distance = part.has("slideDistance") ? GsonHelper.getAsDouble(part, "slideDistance") : slideDistance;
            int pairSize = GsonHelper.getAsInt(part, "pairSize", 1);
            double slideDirection = GsonHelper.getAsDouble(part, "direction", 1.0);
            List<String> materials = collectMaterials(model, pattern, count, suffixMode, includeBase);
            if (materials.isEmpty()) {
                continue;
            }

            parsed.add(new TrainDoorPart(side, axis, distance, pairSize, slideDirection, materials));
        }

        return parsed.isEmpty() ? new TrainDoorConfig(0.0, 0.0, 0.0, 0.0, 0.0, List.of()) : new TrainDoorConfig(slideDistance, speedSeconds, soundDelaySeconds, openDelaySeconds, closeDelaySeconds, List.copyOf(parsed));
    }

    private static List<String> collectMaterials(ObjModel model, String pattern, int count, String suffixMode, boolean includeBase) {
        if (model == null) {
            return List.of();
        }

        List<String> candidates = new ArrayList<>();
        boolean blender = "blender".equalsIgnoreCase(suffixMode);
        if (includeBase || blender || count == 0) {
            candidates.add(pattern);
        }

        if (count > 0) {
            for (int i = 1; i <= count; i++) {
                if (blender) {
                    candidates.add(pattern + "." + String.format("%03d", i));
                } else {
                    candidates.add(pattern + i);
                }
            }
        }

        if (candidates.isEmpty()) {
            return List.of();
        }

        List<String> resolved = new ArrayList<>();
        Map<String, ObjModel.Bounds> bounds = model.partBounds();
        for (String name : candidates) {
            if (bounds.containsKey(name)) {
                resolved.add(name);
            }
        }

        if (!resolved.isEmpty()) {
            return List.copyOf(resolved);
        }

        for (String name : candidates) {
            for (String material : bounds.keySet()) {
                if (material.startsWith(name)) {
                    resolved.add(material);
                }
            }
        }

        return resolved.isEmpty() ? List.of() : List.copyOf(resolved);
    }

    private static List<TrainScriptDefinition> parseScripts(JsonObject train, ResourceLocation trainJsonPath) {
        if (!train.has("scripts") || !train.get("scripts").isJsonArray()) {
            return List.of();
        }

        JsonArray scripts = train.getAsJsonArray("scripts");
        if (scripts.isEmpty()) {
            return List.of();
        }

        String folder = trainJsonPath.getPath();
        int lastSlashIndex = folder.lastIndexOf('/');
        folder = lastSlashIndex > 0 ? folder.substring(0, lastSlashIndex) : folder;
        List<TrainScriptDefinition> parsed = new ArrayList<>();
        for (JsonElement element : scripts) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject scriptObject = element.getAsJsonObject();
            String fileRaw = GsonHelper.getAsString(scriptObject, "file", "");
            if (fileRaw.isEmpty()) {
                continue;
            }

            String scriptId = GsonHelper.getAsString(scriptObject, "id", "");
            String targetRaw = GsonHelper.getAsString(scriptObject, "target", "body");
            TrainScriptTarget target = TrainScriptTarget.fromString(targetRaw);
            ResourceLocation scriptPath = parseScriptPath(fileRaw, trainJsonPath.getNamespace(), folder);
            parsed.add(new TrainScriptDefinition(scriptId, scriptPath, target));
        }
        
        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static ResourceLocation parseScriptPath(String value, String namespace, String baseFolder) {
        return JRMResourceUtil.parseScriptPath(value, namespace, baseFolder);
    }

    private static Set<String> parseBlendMaterials(JsonObject trainObject, String blendMode) {
        if (!trainObject.has("blend") || !trainObject.get("blend").isJsonObject()) {
            return Set.of();
        }

        JsonObject blendObject = trainObject.getAsJsonObject("blend");
        if (!blendObject.has(blendMode) || !blendObject.get(blendMode).isJsonArray()) {
            return Set.of();
        }

        JsonArray materialsArray = blendObject.getAsJsonArray(blendMode);
        if (materialsArray.isEmpty()) {
            return Set.of();
        }

        Set<String> materials = new LinkedHashSet<>();
        for (JsonElement materialElement : materialsArray) {
            if (materialElement == null || !materialElement.isJsonPrimitive()) {
                continue;
            }

            String materialName = materialElement.getAsString().trim();
            if (!materialName.isEmpty()) {
                materials.add(materialName);
            }
        }

        return materials.isEmpty() ? Set.of() : Collections.unmodifiableSet(materials);
    }

    public record TrainModel(ObjModel body, ObjModel bogie, ModelTransform bodyTransform, ModelTransform bogieTransform, ObjModel underTrain, ModelTransform underTrainTransform, boolean backfaceCulling, Set<String> additiveMaterials) {}
    public record TrainModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
