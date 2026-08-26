package com.dooji.jrm.train;

import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.walk.TrainCollisionArea;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public class TrainRuntimeProfile {
    public static CompoundTag save(TrainDefinition train) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", train.id().toString());
        tag.putString("DisplayName", train.displayName());
        tag.putDouble("BogieSpacing", train.bogieSpacing());
        tag.putDouble("FrontBogieOffset", train.frontBogieOffset());
        tag.putDouble("RearBogieOffset", train.rearBogieOffset());
        tag.putFloat("BodyLength", train.bodyLength());
        tag.putFloat("BodyWidth", train.bodyWidth());
        tag.putFloat("BodyHeight", train.bodyHeight());
        tag.putFloat("BogieLength", train.bogieLength());
        tag.putFloat("BogieWidth", train.bogieWidth());
        tag.putFloat("BogieHeight", train.bogieHeight());
        tag.putFloat("TrackHeightOffset", train.trackHeightOffset());
        tag.putDouble("MaxSpeedKmh", train.maxSpeedKmh());
        tag.putDouble("AccelerationKmhPerSec", train.accelerationKmhPerSec());
        tag.putDouble("Mass", train.mass());
        tag.putDouble("ServiceBrakeDecelKmhPerSec", train.serviceBrakeDecelKmhPerSec());
        tag.putDouble("EmergencyBrakeDecelKmhPerSec", train.emergencyBrakeDecelKmhPerSec());
        tag.putInt("PowerNotches", train.powerNotches());
        tag.putInt("BrakeNotches", train.brakeNotches());
        tag.putInt("BrakeType", train.brakeType());
        tag.putInt("BrakeControlSystem", train.brakeControlSystem());
        tag.putDouble("BrakeControlSpeedKmh", train.brakeControlSpeedKmh());
        tag.putDouble("StaticFriction", train.staticFriction());
        tag.putDouble("RollingResistance", train.rollingResistance());
        tag.putDouble("AeroDrag", train.aeroDrag());
        tag.put("Pressure", savePressure(train.pressure()));
        tag.put("MotorTable", saveMotorTable(train.motorTable()));
        tag.put("AccelCurves", saveAccelCurves(train.accelCurves()));
        tag.put("Doors", saveDoors(train.doors()));
        tag.put("Seats", saveSeats(train.seats()));
        tag.putDouble("CarLengthMeters", train.carLengthMeters());
        tag.putDouble("CarMassKg", train.carMassKg());
        tag.putDouble("CouplerFrontOffset", train.couplerFrontOffset());
        tag.putDouble("CouplerRearOffset", train.couplerRearOffset());
        tag.putDouble("BrakeForcePerKpaN", train.brakeForcePerKpaN());
        tag.putDouble("BrakeEfficiency", train.brakeEfficiency());
        tag.putDouble("MaxBrakeForcePerCarN", train.maxBrakeForcePerCarN());
        tag.putDouble("BcVolumeM3", train.bcVolumeM3());
        tag.putDouble("MrVolumeM3", train.mrVolumeM3());
        tag.putDouble("ApplyPortAreaM2", train.applyPortAreaM2());
        tag.putDouble("ReleasePortAreaM2", train.releasePortAreaM2());
        tag.putDouble("EmergencyPortAreaM2", train.emergencyPortAreaM2());
        tag.putDouble("DischargeCoeff", train.dischargeCoeff());
        tag.putDouble("EmergencyBpDropRateKpaPerS", train.emergencyBpDropRateKpaPerS());
        tag.putDouble("EmergencyBpAbsoluteKpa", train.emergencyBpAbsoluteKpa());
        tag.putDouble("LapDeadbandKpa", train.lapDeadbandKpa());
        tag.putString("AtsType", train.atsType().name());
        tag.put("Suspension", saveSuspension(train.suspension()));

        if (train.atsPConfig() != null) {
            tag.put("AtsPConfig", saveAtsPConfig(train.atsPConfig()));
        }

        tag.putBoolean("HasElectric", train.electric() != null);
        if (train.electric() != null) {
            tag.put("Electric", saveElectric(train.electric()));
        }

        tag.putBoolean("Motorized", train.motorized());
        tag.putBoolean("HasPantograph", train.hasPantograph());
        tag.putDouble("PantographZPos", train.pantographZPos());
        tag.putDouble("CollectorCurrentLimitA", train.collectorCurrentLimitA());
        tag.putBoolean("HasCompressor", train.hasCompressor());
        tag.putDouble("SuspensionPivotY", train.suspensionPivotY());
        tag.putDouble("SuspensionPivotZ", train.suspensionPivotZ());

        return tag;
    }

    public static TrainDefinition load(CompoundTag tag, TrainDefinition fallback, ResourceLocation trainId) {
        ResourceLocation id = trainId;
        if (tag.contains("Id")) {
            ResourceLocation parsed = ResourceLocation.tryParse(tag.getString("Id"));
            if (parsed != null) {
                id = parsed;
            }
        }

        TrainPressureConfig pressure = tag.contains("Pressure", Tag.TAG_COMPOUND)
                ? loadPressure(tag.getCompound("Pressure"), fallback.pressure())
                : fallback.pressure();
        TrainMotorTable motorTable = tag.contains("MotorTable", Tag.TAG_COMPOUND)
                ? loadMotorTable(tag.getCompound("MotorTable"), fallback.motorTable())
                : fallback.motorTable();
        List<TrainAccelCurve> accelCurves = tag.contains("AccelCurves", Tag.TAG_LIST)
                ? loadAccelCurves(tag.getList("AccelCurves", Tag.TAG_COMPOUND), fallback.accelCurves())
                : fallback.accelCurves();
        TrainDoorConfig doors = tag.contains("Doors", Tag.TAG_COMPOUND)
                ? loadDoors(tag.getCompound("Doors"), fallback.doors())
                : fallback.doors();
        List<TrainSeatDefinition> seats = tag.contains("Seats", Tag.TAG_LIST)
                ? loadSeats(tag.getList("Seats", Tag.TAG_COMPOUND), fallback.seats())
                : fallback.seats();
        TrainAtsPConfig atsPConfig = tag.contains("AtsPConfig", Tag.TAG_COMPOUND)
                ? loadAtsPConfig(tag.getCompound("AtsPConfig"), fallback.atsPConfig())
                : fallback.atsPConfig();
        TrainElectricConfig electric = tag.contains("HasElectric") && !tag.getBoolean("HasElectric")
                ? null
                : (tag.contains("Electric", Tag.TAG_COMPOUND)
                ? loadElectric(tag.getCompound("Electric"), fallback.electric())
                : fallback.electric());
        TrainSuspensionConfig suspension = tag.contains("Suspension", Tag.TAG_COMPOUND)
                ? loadSuspension(tag.getCompound("Suspension"), fallback.suspension())
                : fallback.suspension();

        TrainAtsType atsType = fallback.atsType();
        if (tag.contains("AtsType")) {
            atsType = TrainAtsType.fromString(tag.getString("AtsType"));
        }

        return new TrainDefinition(
                id,
                tag.contains("DisplayName") ? tag.getString("DisplayName") : fallback.displayName(),
                readDouble(tag, "BogieSpacing", fallback.bogieSpacing()),
                readDouble(tag, "FrontBogieOffset", fallback.frontBogieOffset()),
                readDouble(tag, "RearBogieOffset", fallback.rearBogieOffset()),
                readFloat(tag, "BodyLength", fallback.bodyLength()),
                readFloat(tag, "BodyWidth", fallback.bodyWidth()),
                readFloat(tag, "BodyHeight", fallback.bodyHeight()),
                readFloat(tag, "BogieLength", fallback.bogieLength()),
                readFloat(tag, "BogieWidth", fallback.bogieWidth()),
                readFloat(tag, "BogieHeight", fallback.bogieHeight()),
                readFloat(tag, "TrackHeightOffset", fallback.trackHeightOffset()),
                readDouble(tag, "MaxSpeedKmh", fallback.maxSpeedKmh()),
                readDouble(tag, "AccelerationKmhPerSec", fallback.accelerationKmhPerSec()),
                readDouble(tag, "Mass", fallback.mass()),
                readDouble(tag, "ServiceBrakeDecelKmhPerSec", fallback.serviceBrakeDecelKmhPerSec()),
                readDouble(tag, "EmergencyBrakeDecelKmhPerSec", fallback.emergencyBrakeDecelKmhPerSec()),
                readInt(tag, "PowerNotches", fallback.powerNotches()),
                readInt(tag, "BrakeNotches", fallback.brakeNotches()),
                readInt(tag, "BrakeType", fallback.brakeType()),
                readInt(tag, "BrakeControlSystem", fallback.brakeControlSystem()),
                readDouble(tag, "BrakeControlSpeedKmh", fallback.brakeControlSpeedKmh()),
                readDouble(tag, "StaticFriction", fallback.staticFriction()),
                readDouble(tag, "RollingResistance", fallback.rollingResistance()),
                readDouble(tag, "AeroDrag", fallback.aeroDrag()),
                pressure,
                motorTable,
                accelCurves,
                fallback.soundConfig(),
                doors,
                seats,
                fallback.interiorLights(),
                fallback.scripts(),
                readDouble(tag, "CarLengthMeters", fallback.carLengthMeters()),
                readDouble(tag, "CarMassKg", fallback.carMassKg()),
                readDouble(tag, "CouplerFrontOffset", fallback.couplerFrontOffset()),
                readDouble(tag, "CouplerRearOffset", fallback.couplerRearOffset()),
                readDouble(tag, "BrakeForcePerKpaN", fallback.brakeForcePerKpaN()),
                readDouble(tag, "BrakeEfficiency", fallback.brakeEfficiency()),
                readDouble(tag, "MaxBrakeForcePerCarN", fallback.maxBrakeForcePerCarN()),
                readDouble(tag, "BcVolumeM3", fallback.bcVolumeM3()),
                readDouble(tag, "MrVolumeM3", fallback.mrVolumeM3()),
                readDouble(tag, "ApplyPortAreaM2", fallback.applyPortAreaM2()),
                readDouble(tag, "ReleasePortAreaM2", fallback.releasePortAreaM2()),
                readDouble(tag, "EmergencyPortAreaM2", fallback.emergencyPortAreaM2()),
                readDouble(tag, "DischargeCoeff", fallback.dischargeCoeff()),
                readDouble(tag, "EmergencyBpDropRateKpaPerS", fallback.emergencyBpDropRateKpaPerS()),
                readDouble(tag, "EmergencyBpAbsoluteKpa", fallback.emergencyBpAbsoluteKpa()),
                readDouble(tag, "LapDeadbandKpa", fallback.lapDeadbandKpa()),
                atsType,
                atsPConfig,
                electric,
                readBoolean(tag, "Motorized", fallback.motorized()),
                readBoolean(tag, "HasPantograph", fallback.hasPantograph()),
                readDouble(tag, "PantographZPos", fallback.pantographZPos()),
                readDouble(tag, "CollectorCurrentLimitA", fallback.collectorCurrentLimitA()),
                readBoolean(tag, "HasCompressor", fallback.hasCompressor()),
                suspension,
                readDouble(tag, "SuspensionPivotY", fallback.suspensionPivotY()),
                readDouble(tag, "SuspensionPivotZ", fallback.suspensionPivotZ()),
                fallback.cabCameras(),
                fallback.collisionArea() == null ? TrainCollisionArea.EMPTY : fallback.collisionArea()
        );
    }

    private static CompoundTag saveSuspension(TrainSuspensionConfig suspension) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("MotionScale", suspension.motionScale());
        tag.putDouble("DampingScale", suspension.dampingScale());
        tag.putDouble("RollResponse", suspension.rollResponse());
        tag.putDouble("PitchResponse", suspension.pitchResponse());
        tag.putDouble("SwayResponse", suspension.swayResponse());
        tag.putDouble("HeaveResponse", suspension.heaveResponse());
        tag.putDouble("HuntingStartKmh", suspension.huntingStartKmh());
        tag.putDouble("HuntingFullKmh", suspension.huntingFullKmh());
        tag.putDouble("HuntingStrength", suspension.huntingStrength());
        tag.putDouble("ComfortSoftLimitScale", suspension.comfortSoftLimitScale());
        tag.putDouble("Responsiveness", suspension.responsiveness());
        return tag;
    }

    private static TrainSuspensionConfig loadSuspension(CompoundTag tag, TrainSuspensionConfig fallback) {
        TrainSuspensionConfig defaults = fallback != null ? fallback : TrainSuspensionConfig.defaults();
        return new TrainSuspensionConfig(
                readDouble(tag, "MotionScale", defaults.motionScale()),
                readDouble(tag, "DampingScale", defaults.dampingScale()),
                readDouble(tag, "RollResponse", defaults.rollResponse()),
                readDouble(tag, "PitchResponse", defaults.pitchResponse()),
                readDouble(tag, "SwayResponse", defaults.swayResponse()),
                readDouble(tag, "HeaveResponse", defaults.heaveResponse()),
                readDouble(tag, "HuntingStartKmh", defaults.huntingStartKmh()),
                readDouble(tag, "HuntingFullKmh", defaults.huntingFullKmh()),
                readDouble(tag, "HuntingStrength", defaults.huntingStrength()),
                readDouble(tag, "ComfortSoftLimitScale", defaults.comfortSoftLimitScale()),
                readDouble(tag, "Responsiveness", defaults.responsiveness())
        );
    }

    private static CompoundTag savePressure(TrainPressureConfig pressure) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("BrakeCylinderServiceMaxKpa", pressure.brakeCylinderServiceMaxKpa());
        tag.putDouble("BrakeCylinderEmergencyMaxKpa", pressure.brakeCylinderEmergencyMaxKpa());
        tag.putDouble("MainReservoirMinKpa", pressure.mainReservoirMinKpa());
        tag.putDouble("MainReservoirMaxKpa", pressure.mainReservoirMaxKpa());
        tag.putDouble("BrakePipeNormalKpa", pressure.brakePipeNormalKpa());
        return tag;
    }

    private static TrainPressureConfig loadPressure(CompoundTag tag, TrainPressureConfig fallback) {
        return new TrainPressureConfig(
                readDouble(tag, "BrakeCylinderServiceMaxKpa", fallback.brakeCylinderServiceMaxKpa()),
                readDouble(tag, "BrakeCylinderEmergencyMaxKpa", fallback.brakeCylinderEmergencyMaxKpa()),
                readDouble(tag, "MainReservoirMinKpa", fallback.mainReservoirMinKpa()),
                readDouble(tag, "MainReservoirMaxKpa", fallback.mainReservoirMaxKpa()),
                readDouble(tag, "BrakePipeNormalKpa", fallback.brakePipeNormalKpa())
        );
    }

    private static CompoundTag saveMotorTable(TrainMotorTable motorTable) {
        CompoundTag tag = new CompoundTag();
        tag.put("P1", saveMotorEntries(motorTable.p1()));
        tag.put("P2", saveMotorEntries(motorTable.p2()));
        tag.put("B1", saveMotorEntries(motorTable.b1()));
        tag.put("B2", saveMotorEntries(motorTable.b2()));
        return tag;
    }

    private static TrainMotorTable loadMotorTable(CompoundTag tag, TrainMotorTable fallback) {
        List<TrainMotorEntry> p1 = tag.contains("P1", Tag.TAG_LIST) ? loadMotorEntries(tag.getList("P1", Tag.TAG_COMPOUND)) : fallback.p1();
        List<TrainMotorEntry> p2 = tag.contains("P2", Tag.TAG_LIST) ? loadMotorEntries(tag.getList("P2", Tag.TAG_COMPOUND)) : fallback.p2();
        List<TrainMotorEntry> b1 = tag.contains("B1", Tag.TAG_LIST) ? loadMotorEntries(tag.getList("B1", Tag.TAG_COMPOUND)) : fallback.b1();
        List<TrainMotorEntry> b2 = tag.contains("B2", Tag.TAG_LIST) ? loadMotorEntries(tag.getList("B2", Tag.TAG_COMPOUND)) : fallback.b2();
        return new TrainMotorTable(p1, p2, b1, b2);
    }

    private static ListTag saveMotorEntries(List<TrainMotorEntry> entries) {
        ListTag list = new ListTag();
        for (TrainMotorEntry entry : entries) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("SoundIndex", entry.soundIndex());
            tag.putFloat("Pitch", entry.pitch());
            tag.putFloat("Volume", entry.volume());
            list.add(tag);
        }

        return list;
    }

    private static List<TrainMotorEntry> loadMotorEntries(ListTag list) {
        List<TrainMotorEntry> entries = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag tag = list.getCompound(index);
            entries.add(new TrainMotorEntry(tag.getInt("SoundIndex"), tag.getFloat("Pitch"), tag.getFloat("Volume")));
        }

        return List.copyOf(entries);
    }

    private static ListTag saveAccelCurves(List<TrainAccelCurve> accelCurves) {
        ListTag list = new ListTag();
        for (TrainAccelCurve accelCurve : accelCurves) {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("A0", accelCurve.a0());
            tag.putDouble("A1", accelCurve.a1());
            tag.putDouble("V1", accelCurve.v1());
            tag.putDouble("V2", accelCurve.v2());
            tag.putDouble("Exponent", accelCurve.exponent());
            list.add(tag);
        }

        return list;
    }

    private static List<TrainAccelCurve> loadAccelCurves(ListTag list, List<TrainAccelCurve> fallback) {
        if (list.isEmpty()) {
            return fallback;
        }

        List<TrainAccelCurve> accelCurves = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag tag = list.getCompound(index);
            accelCurves.add(new TrainAccelCurve(
                    tag.getDouble("A0"),
                    tag.getDouble("A1"),
                    tag.getDouble("V1"),
                    tag.getDouble("V2"),
                    tag.getDouble("Exponent")
            ));
        }

        return List.copyOf(accelCurves);
    }

    private static CompoundTag saveDoors(TrainDoorConfig doors) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("SlideDistance", doors.slideDistance());
        tag.putDouble("SpeedSeconds", doors.speedSeconds());
        tag.putDouble("SoundDelaySeconds", doors.soundDelaySeconds());
        tag.putDouble("OpenDelaySeconds", doors.openDelaySeconds());
        tag.putDouble("CloseDelaySeconds", doors.closeDelaySeconds());
        tag.put("Parts", saveDoorParts(doors.parts()));
        return tag;
    }

    private static TrainDoorConfig loadDoors(CompoundTag tag, TrainDoorConfig fallback) {
        List<TrainDoorPart> parts = tag.contains("Parts", Tag.TAG_LIST)
                ? loadDoorParts(tag.getList("Parts", Tag.TAG_COMPOUND), fallback.parts())
                : fallback.parts();
        return new TrainDoorConfig(
                readDouble(tag, "SlideDistance", fallback.slideDistance()),
                readDouble(tag, "SpeedSeconds", fallback.speedSeconds()),
                readDouble(tag, "SoundDelaySeconds", fallback.soundDelaySeconds()),
                readDouble(tag, "OpenDelaySeconds", fallback.openDelaySeconds()),
                readDouble(tag, "CloseDelaySeconds", fallback.closeDelaySeconds()),
                parts
        );
    }

    private static ListTag saveDoorParts(List<TrainDoorPart> parts) {
        ListTag list = new ListTag();
        for (TrainDoorPart part : parts) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Id", part.id());
            tag.putString("Side", part.side().name());
            tag.putString("Axis", part.axis().name());
            tag.putDouble("SlideDistance", part.slideDistance());
            tag.putDouble("Direction", part.direction());
            ListTag names = new ListTag();
            for (String name : part.parts()) {
                names.add(StringTag.valueOf(name));
            }

            tag.put("Parts", names);
            list.add(tag);
        }

        return list;
    }

    private static List<TrainDoorPart> loadDoorParts(ListTag list, List<TrainDoorPart> fallback) {
        if (list.isEmpty()) {
            return fallback;
        }

        List<TrainDoorPart> parts = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag tag = list.getCompound(index);
            String id = tag.getString("Id");
            TrainDoorSide side = TrainDoorSide.fromString(tag.getString("Side"));
            TrainDoorAxis axis = TrainDoorAxis.fromString(tag.getString("Axis"));
            double slideDistance = tag.getDouble("SlideDistance");
            double direction = tag.getDouble("Direction");
            List<String> names = new ArrayList<>();
            if (tag.contains("Parts", Tag.TAG_LIST)) {
                ListTag partTags = tag.getList("Parts", Tag.TAG_STRING);
                for (int partIndex = 0; partIndex < partTags.size(); partIndex++) {
                    names.add(partTags.getString(partIndex));
                }
            }

            parts.add(new TrainDoorPart(id, side, axis, slideDistance, direction, List.copyOf(names)));
        }

        return List.copyOf(parts);
    }

    private static ListTag saveSeats(List<TrainSeatDefinition> seats) {
        ListTag list = new ListTag();
        for (TrainSeatDefinition seat : seats) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Type", seat.type().name());
            tag.putString("Facing", seat.facing().name());
            tag.putDouble("OffsetX", seat.offsetX());
            tag.putDouble("OffsetY", seat.offsetY());
            tag.putDouble("OffsetZ", seat.offsetZ());
            list.add(tag);
        }

        return list;
    }

    private static List<TrainSeatDefinition> loadSeats(ListTag list, List<TrainSeatDefinition> fallback) {
        if (list.isEmpty()) {
            return fallback;
        }

        List<TrainSeatDefinition> seats = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            CompoundTag tag = list.getCompound(index);
            TrainSeatType type = "DRIVER".equalsIgnoreCase(tag.getString("Type")) ? TrainSeatType.DRIVER : TrainSeatType.PASSENGER;
            TrainSeatFacing facing = TrainSeatFacing.fromString(tag.getString("Facing"));
            double offsetX = tag.getDouble("OffsetX");
            double offsetY = tag.getDouble("OffsetY");
            double offsetZ = tag.getDouble("OffsetZ");
            seats.add(new TrainSeatDefinition(type, facing, offsetX, offsetY, offsetZ));
        }

        return List.copyOf(seats);
    }

    private static CompoundTag saveAtsPConfig(TrainAtsPConfig atsPConfig) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("ServiceDecelKmhPerSec", atsPConfig.serviceDecelKmhPerSec());
        tag.putDouble("EmergencyDecelKmhPerSec", atsPConfig.emergencyDecelKmhPerSec());
        tag.putDouble("PatternMarginM", atsPConfig.patternMarginM());
        tag.putDouble("WarningSpeedMarginKmh", atsPConfig.warningSpeedMarginKmh());
        tag.putDouble("BrakeDelayS", atsPConfig.brakeDelayS());
        tag.putDouble("ApproachSpeedKmh", atsPConfig.approachSpeedKmh());
        tag.putDouble("ServiceOverspeedTimeS", atsPConfig.serviceOverspeedTimeS());
        tag.putDouble("EmergencyOverspeedTimeS", atsPConfig.emergencyOverspeedTimeS());
        tag.putDouble("ReleaseHysteresisKmh", atsPConfig.releaseHysteresisKmh());
        tag.putDouble("SpeedFilterTauS", atsPConfig.speedFilterTauS());
        tag.putDouble("EmergencyOverspeedKmh", atsPConfig.emergencyOverspeedKmh());
        tag.putDouble("ServiceToEmergencyDelayS", atsPConfig.serviceToEmergencyDelayS());
        tag.putDouble("BrakeReleaseDelayS", atsPConfig.brakeReleaseDelayS());
        tag.putDouble("StopPointWindowM", atsPConfig.stopPointWindowM());
        tag.putDouble("StopPointSpeedKmh", atsPConfig.stopPointSpeedKmh());
        return tag;
    }

    private static TrainAtsPConfig loadAtsPConfig(CompoundTag tag, TrainAtsPConfig fallback) {
        return new TrainAtsPConfig(
                readDouble(tag, "ServiceDecelKmhPerSec", fallback.serviceDecelKmhPerSec()),
                readDouble(tag, "EmergencyDecelKmhPerSec", fallback.emergencyDecelKmhPerSec()),
                readDouble(tag, "PatternMarginM", fallback.patternMarginM()),
                readDouble(tag, "WarningSpeedMarginKmh", fallback.warningSpeedMarginKmh()),
                readDouble(tag, "BrakeDelayS", fallback.brakeDelayS()),
                readDouble(tag, "ApproachSpeedKmh", fallback.approachSpeedKmh()),
                readDouble(tag, "ServiceOverspeedTimeS", fallback.serviceOverspeedTimeS()),
                readDouble(tag, "EmergencyOverspeedTimeS", fallback.emergencyOverspeedTimeS()),
                readDouble(tag, "ReleaseHysteresisKmh", fallback.releaseHysteresisKmh()),
                readDouble(tag, "SpeedFilterTauS", fallback.speedFilterTauS()),
                readDouble(tag, "EmergencyOverspeedKmh", fallback.emergencyOverspeedKmh()),
                readDouble(tag, "ServiceToEmergencyDelayS", fallback.serviceToEmergencyDelayS()),
                readDouble(tag, "BrakeReleaseDelayS", fallback.brakeReleaseDelayS()),
                readDouble(tag, "StopPointWindowM", fallback.stopPointWindowM()),
                readDouble(tag, "StopPointSpeedKmh", fallback.stopPointSpeedKmh())
        );
    }

    private static CompoundTag saveElectric(TrainElectricConfig electric) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("LineVoltageV", electric.lineVoltageV());
        tag.putDouble("MotorRatedPowerKw", electric.motorRatedPowerKw());
        tag.putDouble("MotorRatedCurrentA", electric.motorRatedCurrentA());
        tag.putDouble("MotorRatedSpeedRpm", electric.motorRatedSpeedRpm());
        tag.putDouble("GearRatio", electric.gearRatio());
        tag.putDouble("WheelRadiusM", electric.wheelRadiusM());
        tag.putInt("MotorCount", electric.motorCount());
        tag.putDouble("CurrentLimitA", electric.currentLimitA());
        tag.putDouble("CurrentLimitEmptyA", electric.currentLimitEmptyA());
        tag.putDouble("CurrentLimitFullA", electric.currentLimitFullA());
        tag.putDouble("FullLoadMassKg", electric.fullLoadMassKg());
        tag.putDouble("Efficiency", electric.efficiency());
        tag.putDouble("CurrentRiseRateAps", electric.currentRiseRateAps());
        tag.putDouble("CurrentFallRateAps", electric.currentFallRateAps());
        ListTag notchCurrent = new ListTag();
        for (Double value : electric.notchCurrentA()) {
            notchCurrent.add(DoubleTag.valueOf(value));
        }

        tag.put("NotchCurrentA", notchCurrent);
        return tag;
    }

    private static TrainElectricConfig loadElectric(CompoundTag tag, TrainElectricConfig fallback) {
        List<Double> notchCurrent = fallback != null ? fallback.notchCurrentA() : List.of();
        if (tag.contains("NotchCurrentA", Tag.TAG_LIST)) {
            ListTag list = tag.getList("NotchCurrentA", Tag.TAG_DOUBLE);
            List<Double> values = new ArrayList<>();
            for (int index = 0; index < list.size(); index++) {
                values.add(list.getDouble(index));
            }
            
            notchCurrent = List.copyOf(values);
        }

        return new TrainElectricConfig(
                readDouble(tag, "LineVoltageV", fallback != null ? fallback.lineVoltageV() : 1500.0),
                readDouble(tag, "MotorRatedPowerKw", fallback != null ? fallback.motorRatedPowerKw() : 0.0),
                readDouble(tag, "MotorRatedCurrentA", fallback != null ? fallback.motorRatedCurrentA() : 0.0),
                readDouble(tag, "MotorRatedSpeedRpm", fallback != null ? fallback.motorRatedSpeedRpm() : 0.0),
                readDouble(tag, "GearRatio", fallback != null ? fallback.gearRatio() : 5.6),
                readDouble(tag, "WheelRadiusM", fallback != null ? fallback.wheelRadiusM() : 0.43),
                readInt(tag, "MotorCount", fallback != null ? fallback.motorCount() : 4),
                readDouble(tag, "CurrentLimitA", fallback != null ? fallback.currentLimitA() : 0.0),
                readDouble(tag, "CurrentLimitEmptyA", fallback != null ? fallback.currentLimitEmptyA() : 0.0),
                readDouble(tag, "CurrentLimitFullA", fallback != null ? fallback.currentLimitFullA() : 0.0),
                readDouble(tag, "FullLoadMassKg", fallback != null ? fallback.fullLoadMassKg() : 0.0),
                readDouble(tag, "Efficiency", fallback != null ? fallback.efficiency() : 0.9),
                notchCurrent,
                readDouble(tag, "CurrentRiseRateAps", fallback != null ? fallback.currentRiseRateAps() : 0.0),
                readDouble(tag, "CurrentFallRateAps", fallback != null ? fallback.currentFallRateAps() : 0.0)
        );
    }

    private static double readDouble(CompoundTag tag, String key, double fallback) {
        return tag.contains(key) ? tag.getDouble(key) : fallback;
    }

    private static float readFloat(CompoundTag tag, String key, float fallback) {
        return tag.contains(key) ? tag.getFloat(key) : fallback;
    }

    private static int readInt(CompoundTag tag, String key, int fallback) {
        return tag.contains(key) ? tag.getInt(key) : fallback;
    }

    private static boolean readBoolean(CompoundTag tag, String key, boolean fallback) {
        return tag.contains(key) ? tag.getBoolean(key) : fallback;
    }
}
