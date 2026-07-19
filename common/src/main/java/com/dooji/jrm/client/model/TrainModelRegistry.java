package com.dooji.jrm.client.model;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.BmpTextureLoader;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.render.cache.ObjStaticRenderCache;
import com.dooji.jrm.client.script.TrainScriptRegistry;
import com.dooji.jrm.client.sound.TrainSoundRegistry;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.client.sound.RailCrossingSoundManager;
import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainCabCamera;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainElectricConfig;
import com.dooji.jrm.train.TrainMotorEntry;
import com.dooji.jrm.train.TrainMotorTable;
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
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.script.TrainScriptDefinition;
import com.dooji.jrm.train.script.TrainScriptTarget;
import com.dooji.jrm.train.walk.TrainCollisionArea;
import com.dooji.jrm.util.JRMResources;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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

        return models.get(TrainRegistry.defaultTrainId);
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
        ObjStaticRenderCache.clear();
        models.clear();
        options.clear();
        TrainRegistry.clear();
        TrainSoundRegistry.clear();
        TrainScriptRegistry.clear();
        TrainRegistry.bootstrap();
        Map<ResourceLocation, Resource> resources = manager.listResources("trains", path -> path.getPath().endsWith("train.json"));
        for (Map.Entry<ResourceLocation, Resource> file : resources.entrySet()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject root = GsonHelper.parse(reader);
                JsonArray trains = root.has("trains") ? GsonHelper.getAsJsonArray(root, "trains") : new JsonArray();
                for (JsonElement el : trains) {
                    if (!el.isJsonObject()) {
                        continue;
                    }

                    JsonObject train = el.getAsJsonObject();
                    String idRaw = GsonHelper.getAsString(train, "id", "");
                    if (idRaw.isEmpty()) {
                        continue;
                    }

                    ResourceLocation trainId = JRMResources.parseId(idRaw);
                    JsonObject ui = GsonHelper.getAsJsonObject(train, "ui");
                    ResourceLocation icon = JRMResources.parsePath(GsonHelper.getAsString(ui, "icon"));
                    ResourceLocation details = JRMResources.parsePath(GsonHelper.getAsString(ui, "details"));
                    ResourceLocation descriptionText = JRMResources.parsePath(GsonHelper.getAsString(ui, "descriptionText"));
                    JsonObject bodyModel = GsonHelper.getAsJsonObject(train, "model");
                    ResourceLocation bodyModelPath = JRMResources.parsePath(GsonHelper.getAsString(bodyModel, "obj"));
                    ResourceLocation bodyMaterialPath = JRMResources.parsePath(GsonHelper.getAsString(bodyModel, "mtl"));
                    ModelTransform bodyTransform = ModelTransform.fromJson(bodyModel.has("transform") ? GsonHelper.getAsJsonObject(bodyModel, "transform") : null);
                    ObjModel body = ObjModel.load(manager, bodyModelPath, bodyMaterialPath);
                    if (body == null) {
                        Constants.LOGGER.warn("Train model {} missing body OBJ", trainId);
                        continue;
                    }

                    ObjModel bogie = null;
                    ModelTransform bogieTransform = ModelTransform.identity();
                    JsonObject bogieModel = train.has("bogieModel") ? GsonHelper.getAsJsonObject(train, "bogieModel") : null;
                    if (bogieModel != null) {
                        ResourceLocation bogieModelPath = JRMResources.parsePath(GsonHelper.getAsString(bogieModel, "obj"));
                        ResourceLocation bogieMaterialPath = JRMResources.parsePath(GsonHelper.getAsString(bogieModel, "mtl"));
                        bogieTransform = ModelTransform.fromJson(bogieModel.has("transform") ? GsonHelper.getAsJsonObject(bogieModel, "transform") : null);
                        bogie = ObjModel.load(manager, bogieModelPath, bogieMaterialPath);
                    }

                    boolean backfaceCulling = GsonHelper.getAsBoolean(train, "backfaceCulling", false);
                    Set<String> additiveMaterials = parseBlendMaterials(train, "additive");
                    Set<String> translucentMaterials = parseBlendMaterials(train, "translucent");
                    models.put(trainId, new TrainModel(body, bogie, bodyTransform, bogieTransform, backfaceCulling, additiveMaterials, translucentMaterials));
                    options.put(trainId, new TrainModelOption(trainId, icon, details, descriptionText));

                    TrainDefinition fallback = TrainRegistry.getDefault();
                    String displayName = GsonHelper.getAsString(train, "displayName", trainId.toString());
                    double length = GsonHelper.getAsDouble(train, "length", fallback.bodyLength());
                    double width = GsonHelper.getAsDouble(train, "width", fallback.bodyWidth());
                    double height = GsonHelper.getAsDouble(train, "height", fallback.bodyHeight());
                    double bogieWidth = train.has("bogieModelWidth") ? GsonHelper.getAsDouble(train, "bogieModelWidth") : fallback.bogieWidth();
                    if (!Double.isFinite(bogieWidth) || bogieWidth <= 0.0) {
                        bogieWidth = fallback.bogieWidth();
                    }

                    double bogieHeight = train.has("bogieModelHeight") ? GsonHelper.getAsDouble(train, "bogieModelHeight") : fallback.bogieHeight();
                    if (!Double.isFinite(bogieHeight) || bogieHeight <= 0.0) {
                        bogieHeight = fallback.bogieHeight();
                    }

                    double bogieLength = train.has("bogieModelLength") ? GsonHelper.getAsDouble(train, "bogieModelLength") : fallback.bogieLength();
                    if (!Double.isFinite(bogieLength) || bogieLength <= 0.0) {
                        bogieLength = fallback.bogieLength();
                    }

                    double trackHeightOffset = GsonHelper.getAsDouble(train, "trackHeightOffset", fallback.trackHeightOffset());
                    if (!Double.isFinite(trackHeightOffset)) {
                        trackHeightOffset = fallback.trackHeightOffset();
                    }

                    double frontInset = fallback.frontBogieOffset();
                    double rearInset = fallback.rearBogieOffset();
                    if (train.has("bogies") && train.get("bogies").isJsonArray()) {
                        JsonArray bogies = train.getAsJsonArray("bogies");
                        for (int i = 0; i < bogies.size(); i++) {
                            JsonElement bogieEl = bogies.get(i);
                            if (!bogieEl.isJsonObject()) {
                                continue;
                            }

                            JsonObject bogiePos = bogieEl.getAsJsonObject();
                            String bogieId = GsonHelper.getAsString(bogiePos, "id", "");
                            double offset = GsonHelper.getAsDouble(bogiePos, "offset", 0.0);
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

                    double maxSpeedKmh = train.has("maxSpeedKmh") ? GsonHelper.getAsDouble(train, "maxSpeedKmh") : fallback.maxSpeedKmh();
                    double accelKmhPerSec = train.has("accelerationKmhPerSec") ? GsonHelper.getAsDouble(train, "accelerationKmhPerSec") : fallback.accelerationKmhPerSec();
                    ResourceLocation soundConfigPath = null;
                    if (train.has("soundCfg")) {
                        soundConfigPath = JRMResources.parsePath(GsonHelper.getAsString(train, "soundCfg"));
                    } else if (fallback.soundConfig() != null) {
                        soundConfigPath = fallback.soundConfig();
                    }

                    ResourceLocation trainDatPath = null;
                    if (train.has("trainDat")) {
                        trainDatPath = JRMResources.parsePath(GsonHelper.getAsString(train, "trainDat"));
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

                    TrainDatDefinition trainDat = TrainDatParser.load(manager, trainDatPath).orElse(null);

                    double mass = resolveMass(train, trainDat, fallback);

                    double serviceBrake = fallback.serviceBrakeDecelKmhPerSec();
                    if (trainDat != null && trainDat.serviceDecelKmhPerSec() > 0.0) {
                        serviceBrake = trainDat.serviceDecelKmhPerSec();
                    } else if (train.has("serviceBrakeDecelKmhPerSec")) {
                        serviceBrake = GsonHelper.getAsDouble(train, "serviceBrakeDecelKmhPerSec");
                    }

                    double emergencyBrake = train.has("emergencyBrakeDecelKmhPerSec") ? GsonHelper.getAsDouble(train, "emergencyBrakeDecelKmhPerSec") : fallback.emergencyBrakeDecelKmhPerSec();
                    if (emergencyBrake <= 0.0) {
                        emergencyBrake = serviceBrake;
                    }

                    int powerNotches = train.has("powerNotches") ? GsonHelper.getAsInt(train, "powerNotches") : (trainDat != null && trainDat.powerNotches() > 0 ? trainDat.powerNotches() : fallback.powerNotches());
                    if (powerNotches <= 0) {
                        powerNotches = fallback.powerNotches();
                    }

                    int brakeNotches = train.has("brakeNotches") ? GsonHelper.getAsInt(train, "brakeNotches") : (trainDat != null && trainDat.brakeNotches() > 0 ? trainDat.brakeNotches() : fallback.brakeNotches());
                    if (brakeNotches <= 0) {
                        brakeNotches = fallback.brakeNotches();
                    }

                    int brakeType = train.has("brakeType") ? GsonHelper.getAsInt(train, "brakeType") : (trainDat != null ? trainDat.brakeType() : fallback.brakeType());
                    int brakeControlSystem = train.has("brakeControlSystem") ? GsonHelper.getAsInt(train, "brakeControlSystem") : (trainDat != null ? trainDat.brakeControlSystem() : fallback.brakeControlSystem());
                    double brakeControlSpeedKmh = train.has("brakeControlSpeedKmh") ? GsonHelper.getAsDouble(train, "brakeControlSpeedKmh") : (trainDat != null ? trainDat.brakeControlSpeedKmh() : fallback.brakeControlSpeedKmh());
                    double staticFriction = train.has("staticFriction") ? GsonHelper.getAsDouble(train, "staticFriction") : (trainDat != null ? trainDat.staticFriction() : fallback.staticFriction());
                    double rollingResistance = trainDat != null ? trainDat.rollingResistance() : (train.has("rollingResistance") ? GsonHelper.getAsDouble(train, "rollingResistance") : fallback.rollingResistance());
                    double aeroDrag = trainDat != null ? trainDat.aeroDrag() : (train.has("aeroDrag") ? GsonHelper.getAsDouble(train, "aeroDrag") : fallback.aeroDrag());
                    TrainPressureConfig pressure = parsePressure(train, trainDat != null ? trainDat.pressure() : fallback.pressure());
                    TrainMotorTable motorTable = parseMotorTable(train, trainDat != null ? trainDat.motorTable() : fallback.motorTable());
                    List<TrainAccelCurve> accelCurves = parseAccelCurves(train, trainDat != null && !trainDat.accelCurves().isEmpty() ? trainDat.accelCurves() : fallback.accelCurves());
                    TrainSuspensionConfig suspension = parseSuspension(train, fallback.suspension());
                    List<TrainSeatDefinition> seats = parseSeats(train);
                    TrainDoorConfig doors = parseDoors(train, body);
                    List<String> interiorLights = parseInteriorLights(train, body);
                    List<TrainScriptDefinition> scripts = parseScripts(train, file.getKey());
                    List<TrainCabCamera> cabCameras = parseCabCameras(train);
                    double collisionOffsetY = bodyTransform.offset().y - body.bounds().minY();
                    TrainCollisionArea collisionAreas = TrainCollisionArea.fromJson(train).translatedY(collisionOffsetY);
                    double carLengthMeters = train.has("carLength_m") ? GsonHelper.getAsDouble(train, "carLength_m") : length;
                    double carMassKg = train.has("carMass_kg") ? GsonHelper.getAsDouble(train, "carMass_kg") : mass * 1000.0;
                    double couplerFront = 10.02;
                    double couplerRear = -10.02;
                    if (train.has("couplers") && train.get("couplers").isJsonObject()) {
                        JsonObject couplers = train.getAsJsonObject("couplers");
                        if (couplers.has("front")) {
                            couplerFront = GsonHelper.getAsDouble(couplers, "front", couplerFront);
                        }

                        if (couplers.has("rear")) {
                            couplerRear = GsonHelper.getAsDouble(couplers, "rear", couplerRear);
                        }
                    }

                    double brakeForcePerKpaN = train.has("brakeForcePerKpa_N") ? GsonHelper.getAsDouble(train, "brakeForcePerKpa_N") : 0.0;
                    double brakeEfficiency = train.has("brakeEfficiency") ? GsonHelper.getAsDouble(train, "brakeEfficiency") : 1.0;
                    double maxBrakeForcePerCarN = train.has("maxBrakeForcePerCar_N") ? GsonHelper.getAsDouble(train, "maxBrakeForcePerCar_N") : 0.0;

                    double bcVolumeM3 = train.has("bcVolume_m3") ? GsonHelper.getAsDouble(train, "bcVolume_m3") : fallback.bcVolumeM3();
                    double mrVolumeM3 = train.has("mrVolume_m3") ? GsonHelper.getAsDouble(train, "mrVolume_m3") : fallback.mrVolumeM3();
                    double applyPortAreaM2 = train.has("applyPortArea_m2") ? GsonHelper.getAsDouble(train, "applyPortArea_m2") : fallback.applyPortAreaM2();
                    double releasePortAreaM2 = train.has("releasePortArea_m2") ? GsonHelper.getAsDouble(train, "releasePortArea_m2") : fallback.releasePortAreaM2();
                    double emergencyPortAreaM2 = train.has("emergencyPortArea_m2") ? GsonHelper.getAsDouble(train, "emergencyPortArea_m2") : fallback.emergencyPortAreaM2();
                    double dischargeCoeff = train.has("dischargeCoeff") ? GsonHelper.getAsDouble(train, "dischargeCoeff") : fallback.dischargeCoeff();
                    double emergencyBpDropRateKpaPerS = train.has("emergencyBpDropRateKpaPerS") ? GsonHelper.getAsDouble(train, "emergencyBpDropRateKpaPerS") : fallback.emergencyBpDropRateKpaPerS();
                    double emergencyBpAbsoluteKpa = train.has("emergencyBpAbsoluteKpa") ? GsonHelper.getAsDouble(train, "emergencyBpAbsoluteKpa") : fallback.emergencyBpAbsoluteKpa();
                    double lapDeadbandKpa = train.has("lapDeadbandKpa") ? GsonHelper.getAsDouble(train, "lapDeadbandKpa") : fallback.lapDeadbandKpa();
                    TrainAtsType atsType = fallback.atsType();
                    if (train.has("atsType")) {
                        String atsName = GsonHelper.getAsString(train, "atsType", atsType.name());
                        atsType = TrainAtsType.fromString(atsName);
                    }

                    TrainAtsPConfig atsPConfig = fallback.atsPConfig();
                    if (train.has("atsP") && train.get("atsP").isJsonObject()) {
                        JsonObject atsP = train.getAsJsonObject("atsP");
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

                    TrainElectricConfig electric = fallback.electric();
                    if (train.has("electric")) {
                        JsonElement electricElement = train.get("electric");
                        if (disablesElectric(electricElement)) {
                            electric = null;
                        } else if (electricElement.isJsonObject()) {
                            JsonObject electricData = electricElement.getAsJsonObject();
                            double lineVoltageV = GsonHelper.getAsDouble(electricData, "lineVoltage_V", electric != null ? electric.lineVoltageV() : 1500.0);
                            double motorRatedPowerKw = GsonHelper.getAsDouble(electricData, "motorRatedPower_kW", electric != null ? electric.motorRatedPowerKw() : 0.0);
                            double motorRatedCurrentA = GsonHelper.getAsDouble(electricData, "motorRatedCurrent_A", electric != null ? electric.motorRatedCurrentA() : 0.0);
                            double motorRatedSpeedRpm = GsonHelper.getAsDouble(electricData, "motorRatedSpeed_rpm", electric != null ? electric.motorRatedSpeedRpm() : 0.0);
                            double gearRatio = GsonHelper.getAsDouble(electricData, "gearRatio", electric != null ? electric.gearRatio() : 5.6);
                            double wheelRadiusM = GsonHelper.getAsDouble(electricData, "wheelRadius_m", electric != null ? electric.wheelRadiusM() : 0.43);
                            int motorCount = GsonHelper.getAsInt(electricData, "motorCount", electric != null ? electric.motorCount() : 4);
                            double currentLimitA = GsonHelper.getAsDouble(electricData, "currentLimit_A", electric != null ? electric.currentLimitA() : 0.0);
                            double currentLimitEmptyA = GsonHelper.getAsDouble(electricData, "currentLimitEmpty_A", electric != null ? electric.currentLimitEmptyA() : 0.0);
                            double currentLimitFullA = GsonHelper.getAsDouble(electricData, "currentLimitFull_A", electric != null ? electric.currentLimitFullA() : 0.0);
                            double fullLoadMassKg = GsonHelper.getAsDouble(electricData, "fullLoadMass_kg", electric != null ? electric.fullLoadMassKg() : 0.0);
                            double efficiency = GsonHelper.getAsDouble(electricData, "efficiency", electric != null ? electric.efficiency() : 0.9);
                            List<Double> notchCurrentA = electric != null ? electric.notchCurrentA() : List.of();
                            if (electricData.has("notchCurrent_A") && electricData.get("notchCurrent_A").isJsonArray()) {
                                JsonArray notchCurrent = electricData.getAsJsonArray("notchCurrent_A");
                                List<Double> values = new ArrayList<>();
                                for (JsonElement notchEl : notchCurrent) {
                                    if (notchEl != null && notchEl.isJsonPrimitive()) {
                                        double value = notchEl.getAsDouble();
                                        if (Double.isFinite(value) && value >= 0.0) {
                                            values.add(value);
                                        }
                                    }
                                }

                                notchCurrentA = values;
                            }

                            double currentRiseRateAps = GsonHelper.getAsDouble(electricData, "currentRiseRate_Aps", electric != null ? electric.currentRiseRateAps() : 0.0);
                            double currentFallRateAps = GsonHelper.getAsDouble(electricData, "currentFallRate_Aps", electric != null ? electric.currentFallRateAps() : 0.0);
                            electric = new TrainElectricConfig(
                                    lineVoltageV, motorRatedPowerKw, motorRatedCurrentA, motorRatedSpeedRpm,
                                    gearRatio, wheelRadiusM, motorCount, currentLimitA,
                                    currentLimitEmptyA, currentLimitFullA, fullLoadMassKg, efficiency,
                                    notchCurrentA, currentRiseRateAps, currentFallRateAps
                            );
                        }
                    }

                    boolean motorized = GsonHelper.getAsBoolean(train, "motorized", (electric != null && electric.isValid()) || (trainDat != null && trainDat.motorCars() > 0));
                    boolean hasPantograph = GsonHelper.getAsBoolean(train, "hasPantograph", motorized && electric != null && electric.isValid());
                    double collectorCurrentLimitA = GsonHelper.getAsDouble(train, "collectorCurrentLimit_A", hasPantograph && electric != null ? electric.currentLimitA(carMassKg, carMassKg) : 0.0);
                    boolean hasCompressor = GsonHelper.getAsBoolean(train, "hasCompressor", motorized);

                    TrainDefinition definition = new TrainDefinition(
                            trainId, displayName, bogieSpacing, frontInset, rearInset,
                            (float) length, (float) width, (float) height, (float) bogieLength,
                            (float) bogieWidth, (float) bogieHeight, (float) trackHeightOffset,
                            maxSpeedKmh, accelKmhPerSec, mass, serviceBrake,
                            emergencyBrake, powerNotches, brakeNotches, brakeType,
                            brakeControlSystem, brakeControlSpeedKmh, staticFriction, rollingResistance,
                            aeroDrag, pressure,
                            motorTable, accelCurves, soundConfigPath, doors,
                            seats, interiorLights, scripts, carLengthMeters,
                            carMassKg, couplerFront, couplerRear, brakeForcePerKpaN,
                            brakeEfficiency, maxBrakeForcePerCarN, bcVolumeM3,
                            mrVolumeM3, applyPortAreaM2, releasePortAreaM2, emergencyPortAreaM2,
                            dischargeCoeff, emergencyBpDropRateKpaPerS, emergencyBpAbsoluteKpa, lapDeadbandKpa,
                            atsType, atsPConfig, electric,
                            motorized, hasPantograph, collectorCurrentLimitA, hasCompressor,
                            suspension,
                            fallback.suspensionPivotY(), fallback.suspensionPivotZ(), cabCameras, collisionAreas
                    );

                    TrainRegistry.register(trainId, definition);
                    TrainSoundRegistry.load(manager, trainId, soundConfigPath);
                    TrainScriptRegistry.load(manager, trainId, scripts);
                }
            } catch (Exception exception) {
                Constants.LOGGER.warn("Failed to load train models from {}", file.getKey(), exception);
            }
        }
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

    private static List<TrainCabCamera> parseCabCameras(JsonObject train) {
        if (!train.has("cab_cameras") || !train.get("cab_cameras").isJsonArray()) {
            return List.of();
        }

        JsonArray cameras = train.getAsJsonArray("cab_cameras");
        if (cameras.isEmpty()) {
            return List.of();
        }

        List<TrainCabCamera> parsed = new ArrayList<>();
        for (JsonElement element : cameras) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject camera = element.getAsJsonObject();
            String id = GsonHelper.getAsString(camera, "id", "camera_" + parsed.size()).trim();
            String name = GsonHelper.getAsString(camera, "name", id).trim();
            boolean fixedPosition = camera.has("position");
            Vec3 position = readVec3(camera, "position", Vec3.ZERO);
            double[] rotation = readPair(camera, "rotation", 0.0, 0.0);
            double horizontalFreedom = GsonHelper.getAsDouble(camera, "horizontal_freedom", 80.0);
            double verticalFreedom = GsonHelper.getAsDouble(camera, "vertical_freedom", 45.0);
            double minFov = GsonHelper.getAsDouble(camera, "min_fov", 50.0);
            double maxFov = GsonHelper.getAsDouble(camera, "max_fov", 80.0);
            parsed.add(new TrainCabCamera(
                    id.isEmpty() ? "camera_" + parsed.size() : id,
                    name.isEmpty() ? id : name,
                    position,
                    fixedPosition,
                    rotation[0],
                    rotation[1],
                    horizontalFreedom,
                    verticalFreedom,
                    minFov,
                    maxFov
            ));
        }

        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static Vec3 readVec3(JsonObject object, String name, Vec3 fallback) {
        if (!object.has(name) || !object.get(name).isJsonArray()) {
            return fallback;
        }

        JsonArray array = object.getAsJsonArray(name);
        if (array.size() < 3) {
            return fallback;
        }

        return new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
    }

    private static double[] readPair(JsonObject object, String name, double first, double second) {
        if (!object.has(name) || !object.get(name).isJsonArray()) {
            return new double[]{first, second};
        }

        JsonArray array = object.getAsJsonArray(name);
        if (array.size() < 2) {
            return new double[]{first, second};
        }

        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble()};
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

    private static double resolveMass(JsonObject train, TrainDatDefinition trainDat, TrainDefinition fallback) {
        if (train.has("mass")) {
            return GsonHelper.getAsDouble(train, "mass", fallback.mass());
        }

        if (trainDat != null && trainDat.totalMass() > 0.0) {
            return trainDat.totalMass();
        }

        return fallback.mass();
    }

    private static boolean disablesElectric(JsonElement electricElement) {
        if (electricElement == null || electricElement.isJsonNull()) {
            return true;
        }

        if (!electricElement.isJsonPrimitive()) {
            return false;
        }

        String value = electricElement.getAsString();
        return "0".equals(value) || "false".equalsIgnoreCase(value) || "none".equalsIgnoreCase(value) || "null".equalsIgnoreCase(value);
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

    private static TrainDoorConfig parseDoors(JsonObject train, ObjModel model) {
        if (!train.has("doors") || !train.get("doors").isJsonObject()) {
            return new TrainDoorConfig(0.0, 0.0, 0.0, 0.0, 0.0, List.of());
        }

        JsonObject doors = train.getAsJsonObject("doors");
        double slideDistance = 0.0;
        if (doors.has("slideDistance")) {
            slideDistance = GsonHelper.getAsDouble(doors, "slideDistance");
        }

        double speedSeconds = GsonHelper.getAsDouble(doors, "speedSeconds", 0.0);
        double soundDelaySeconds = GsonHelper.getAsDouble(doors, "soundDelaySeconds", 0.0);
        double openDelaySeconds = GsonHelper.getAsDouble(doors, "openDelaySeconds", 0.0);
        double closeDelaySeconds = GsonHelper.getAsDouble(doors, "closeDelaySeconds", 0.0);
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
            if (!part.has("side")) {
                throw new JsonParseException("Door part \"" + pattern + "\" is missing required field \"side\"");
            }

            TrainDoorSide side;
            try {
                side = TrainDoorSide.fromString(GsonHelper.getAsString(part, "side"));
            } catch (IllegalArgumentException exception) {
                throw new JsonParseException("Door part \"" + pattern + "\" has invalid side", exception);
            }
            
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

    private static List<TrainScriptDefinition> parseScripts(JsonObject train, ResourceLocation trainFile) {
        if (!train.has("scripts") || !train.get("scripts").isJsonArray()) {
            return List.of();
        }

        JsonArray scripts = train.getAsJsonArray("scripts");
        if (scripts.isEmpty()) {
            return List.of();
        }

        String folder = trainFile.getPath();
        int lastSlashIndex = folder.lastIndexOf('/');
        folder = lastSlashIndex > 0 ? folder.substring(0, lastSlashIndex) : folder;
        List<TrainScriptDefinition> parsed = new ArrayList<>();
        for (JsonElement element : scripts) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject script = element.getAsJsonObject();
            String fileRaw = GsonHelper.getAsString(script, "file", "");
            if (fileRaw.isEmpty()) {
                continue;
            }

            String scriptId = GsonHelper.getAsString(script, "id", "");
            String targetRaw = GsonHelper.getAsString(script, "target", "body");
            TrainScriptTarget target = TrainScriptTarget.fromString(targetRaw);
            ResourceLocation scriptPath = JRMResources.parseScriptPath(fileRaw, trainFile.getNamespace(), folder);
            parsed.add(new TrainScriptDefinition(scriptId, scriptPath, target));
        }
        
        return parsed.isEmpty() ? List.of() : List.copyOf(parsed);
    }

    private static Set<String> parseBlendMaterials(JsonObject train, String blendSection) {
        if (!train.has("blend") || !train.get("blend").isJsonObject()) {
            return Set.of();
        }

        JsonObject blendObject = train.getAsJsonObject("blend");
        if (!blendObject.has(blendSection) || !blendObject.get(blendSection).isJsonArray()) {
            return Set.of();
        }

        JsonArray materialList = blendObject.getAsJsonArray(blendSection);
        if (materialList.isEmpty()) {
            return Set.of();
        }

        Set<String> materials = new LinkedHashSet<>();
        for (JsonElement materialElement : materialList) {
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

    public record TrainModel(ObjModel body, ObjModel bogie, ModelTransform bodyTransform, ModelTransform bogieTransform, boolean backfaceCulling, Set<String> additiveMaterials, Set<String> translucentMaterials) {}
    public record TrainModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
