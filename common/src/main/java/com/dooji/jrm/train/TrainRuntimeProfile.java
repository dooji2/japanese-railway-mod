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
import com.dooji.jrm.train.simulation.BrakeSystemType;
import com.dooji.jrm.train.simulation.TrainBrakeCylinderConfig;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public class TrainRuntimeProfile {
    public static CompoundTag save(TrainDefinition trainDefinition) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", trainDefinition.id().toString());
        tag.putDouble("BogieSpacing", trainDefinition.bogieSpacing());
        tag.putDouble("FrontBogieOffset", trainDefinition.frontBogieOffset());
        tag.putDouble("RearBogieOffset", trainDefinition.rearBogieOffset());
        tag.putFloat("BodyLength", trainDefinition.bodyLength());
        tag.putFloat("BodyWidth", trainDefinition.bodyWidth());
        tag.putFloat("BodyHeight", trainDefinition.bodyHeight());
        tag.putFloat("BogieLength", trainDefinition.bogieLength());
        tag.putFloat("BogieWidth", trainDefinition.bogieWidth());
        tag.putFloat("BogieHeight", trainDefinition.bogieHeight());
        tag.putFloat("BogieOffsetY", trainDefinition.bogieOffsetY());
        tag.putFloat("RailOffset", trainDefinition.railOffset());
        tag.putDouble("MaxSpeedKmh", trainDefinition.maxSpeedKmh());
        tag.putDouble("AccelerationKmhPerSec", trainDefinition.accelerationKmhPerSec());
        tag.putDouble("Weight", trainDefinition.weight());
        tag.putDouble("ServiceBrakeDecelKmhPerSec", trainDefinition.serviceBrakeDecelKmhPerSec());
        tag.putDouble("EmergencyBrakeDecelKmhPerSec", trainDefinition.emergencyBrakeDecelKmhPerSec());
        tag.putInt("PowerNotches", trainDefinition.powerNotches());
        tag.putInt("BrakeNotches", trainDefinition.brakeNotches());
        tag.putDouble("RollingResistance", trainDefinition.rollingResistance());
        tag.putDouble("AeroDrag", trainDefinition.aeroDrag());
        tag.put("Pressure", savePressure(trainDefinition.pressure()));
        tag.put("Move", saveMove(trainDefinition.move()));
        tag.put("BrakeCylinder", saveBrakeCylinder(trainDefinition.brakeCylinder()));
        tag.put("MotorTable", saveMotorTable(trainDefinition.motorTable()));
        tag.put("AccelCurves", saveAccelCurves(trainDefinition.accelCurves()));
        tag.put("Doors", saveDoors(trainDefinition.doors()));
        tag.put("Seats", saveSeats(trainDefinition.seats()));
        tag.putDouble("CarLengthMeters", trainDefinition.carLengthMeters());
        tag.putDouble("CarMassKg", trainDefinition.carMassKg());
        tag.putDouble("CouplerFrontOffset", trainDefinition.couplerFrontOffset());
        tag.putDouble("CouplerRearOffset", trainDefinition.couplerRearOffset());
        tag.putDouble("BrakeForcePerKpaN", trainDefinition.brakeForcePerKpaN());
        tag.putDouble("BrakeEfficiency", trainDefinition.brakeEfficiency());
        tag.putDouble("MaxBrakeForcePerCarN", trainDefinition.maxBrakeForcePerCarN());
        tag.putString("BrakeSystemType", trainDefinition.brakeSystemType().name());
        tag.putDouble("BcVolumeM3", trainDefinition.bcVolumeM3());
        tag.putDouble("MrVolumeM3", trainDefinition.mrVolumeM3());
        tag.putDouble("ApplyPortAreaM2", trainDefinition.applyPortAreaM2());
        tag.putDouble("ReleasePortAreaM2", trainDefinition.releasePortAreaM2());
        tag.putDouble("EmergencyPortAreaM2", trainDefinition.emergencyPortAreaM2());
        tag.putDouble("DischargeCoeff", trainDefinition.dischargeCoeff());
        tag.putDouble("EmergencyBpDropRateKpaPerS", trainDefinition.emergencyBpDropRateKpaPerS());
        tag.putDouble("EmergencyBpAbsoluteKpa", trainDefinition.emergencyBpAbsoluteKpa());
        tag.putDouble("LapDeadbandKpa", trainDefinition.lapDeadbandKpa());
        tag.putString("AtsType", trainDefinition.atsType().name());
        tag.put("Suspension", saveSuspension(trainDefinition.suspension()));

        if (trainDefinition.atsPConfig() != null) {
            tag.put("AtsPConfig", saveAtsPConfig(trainDefinition.atsPConfig()));
        }

        if (trainDefinition.electric() != null) {
            tag.put("Electric", saveElectric(trainDefinition.electric()));
        }

        tag.putBoolean("Motorized", trainDefinition.motorized());
        tag.putBoolean("HasPantograph", trainDefinition.hasPantograph());
        tag.putDouble("CollectorCurrentLimitA", trainDefinition.collectorCurrentLimitA());
        tag.putBoolean("HasCompressor", trainDefinition.hasCompressor());
        tag.putDouble("SuspensionPivotY", trainDefinition.suspensionPivotY());
        tag.putDouble("SuspensionPivotZ", trainDefinition.suspensionPivotZ());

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
        TrainMoveConfig move = tag.contains("Move", Tag.TAG_COMPOUND)
                ? loadMove(tag.getCompound("Move"), fallback.move())
                : fallback.move();
        TrainBrakeCylinderConfig brakeCylinder = tag.contains("BrakeCylinder", Tag.TAG_COMPOUND)
                ? loadBrakeCylinder(tag.getCompound("BrakeCylinder"), fallback.brakeCylinder())
                : fallback.brakeCylinder();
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
        TrainElectricConfig electric = tag.contains("Electric", Tag.TAG_COMPOUND)
                ? loadElectric(tag.getCompound("Electric"), fallback.electric())
                : fallback.electric();
        TrainSuspensionConfig suspension = tag.contains("Suspension", Tag.TAG_COMPOUND)
                ? loadSuspension(tag.getCompound("Suspension"), fallback.suspension())
                : fallback.suspension();

        BrakeSystemType brakeSystemType = fallback.brakeSystemType();
        if (tag.contains("BrakeSystemType")) {
            try {
                brakeSystemType = BrakeSystemType.valueOf(tag.getString("BrakeSystemType"));
            } catch (Exception ignoredException) {
                brakeSystemType = fallback.brakeSystemType();
            }
        }

        TrainAtsType atsType = fallback.atsType();
        if (tag.contains("AtsType")) {
            atsType = TrainAtsType.fromString(tag.getString("AtsType"));
        }

        return new TrainDefinition(
                id,
                readDouble(tag, "BogieSpacing", fallback.bogieSpacing()),
                readDouble(tag, "FrontBogieOffset", fallback.frontBogieOffset()),
                readDouble(tag, "RearBogieOffset", fallback.rearBogieOffset()),
                readFloat(tag, "BodyLength", fallback.bodyLength()),
                readFloat(tag, "BodyWidth", fallback.bodyWidth()),
                readFloat(tag, "BodyHeight", fallback.bodyHeight()),
                readFloat(tag, "BogieLength", fallback.bogieLength()),
                readFloat(tag, "BogieWidth", fallback.bogieWidth()),
                readFloat(tag, "BogieHeight", fallback.bogieHeight()),
                readFloat(tag, "BogieOffsetY", fallback.bogieOffsetY()),
                readFloat(tag, "RailOffset", fallback.railOffset()),
                readDouble(tag, "MaxSpeedKmh", fallback.maxSpeedKmh()),
                readDouble(tag, "AccelerationKmhPerSec", fallback.accelerationKmhPerSec()),
                readDouble(tag, "Weight", fallback.weight()),
                readDouble(tag, "ServiceBrakeDecelKmhPerSec", fallback.serviceBrakeDecelKmhPerSec()),
                readDouble(tag, "EmergencyBrakeDecelKmhPerSec", fallback.emergencyBrakeDecelKmhPerSec()),
                readInt(tag, "PowerNotches", fallback.powerNotches()),
                readInt(tag, "BrakeNotches", fallback.brakeNotches()),
                readDouble(tag, "RollingResistance", fallback.rollingResistance()),
                readDouble(tag, "AeroDrag", fallback.aeroDrag()),
                pressure,
                move,
                brakeCylinder,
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
                brakeSystemType,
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
                readDouble(tag, "CollectorCurrentLimitA", fallback.collectorCurrentLimitA()),
                readBoolean(tag, "HasCompressor", fallback.hasCompressor()),
                suspension,
                readDouble(tag, "SuspensionPivotY", fallback.suspensionPivotY()),
                readDouble(tag, "SuspensionPivotZ", fallback.suspensionPivotZ())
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

    private static CompoundTag saveMove(TrainMoveConfig move) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("BrakeCylinderUpRateKpaPerSec", move.brakeCylinderUpRateKpaPerSec());
        tag.putDouble("BrakeCylinderDownRateKpaPerSec", move.brakeCylinderDownRateKpaPerSec());
        return tag;
    }

    private static TrainMoveConfig loadMove(CompoundTag tag, TrainMoveConfig fallback) {
        return new TrainMoveConfig(
                readDouble(tag, "BrakeCylinderUpRateKpaPerSec", fallback.brakeCylinderUpRateKpaPerSec()),
                readDouble(tag, "BrakeCylinderDownRateKpaPerSec", fallback.brakeCylinderDownRateKpaPerSec())
        );
    }

    private static CompoundTag saveBrakeCylinder(TrainBrakeCylinderConfig brakeCylinder) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("BcVolumeM3", brakeCylinder.bcVolumeM3());
        tag.putDouble("ServiceApplyTauS", brakeCylinder.serviceApplyTauS());
        tag.putDouble("ServiceReleaseTauS", brakeCylinder.serviceReleaseTauS());
        tag.putDouble("EmergencyMultiplier", brakeCylinder.emergencyMultiplier());
        tag.putDouble("ApplyDeadbandKPa", brakeCylinder.applyDeadbandKPa());
        tag.putDouble("ReleaseDeadbandKPa", brakeCylinder.releaseDeadbandKPa());
        tag.putDouble("EmergencyDropRateKPaPerS", brakeCylinder.emergencyDropRateKPaPerS());
        tag.putDouble("FullServiceReductionKPa", brakeCylinder.fullServiceReductionKPa());
        tag.putDouble("BcMaxKPa", brakeCylinder.bcMaxKPa());
        return tag;
    }

    private static TrainBrakeCylinderConfig loadBrakeCylinder(CompoundTag tag, TrainBrakeCylinderConfig fallback) {
        return new TrainBrakeCylinderConfig(
                readDouble(tag, "BcVolumeM3", fallback.bcVolumeM3()),
                readDouble(tag, "ServiceApplyTauS", fallback.serviceApplyTauS()),
                readDouble(tag, "ServiceReleaseTauS", fallback.serviceReleaseTauS()),
                readDouble(tag, "EmergencyMultiplier", fallback.emergencyMultiplier()),
                readDouble(tag, "ApplyDeadbandKPa", fallback.applyDeadbandKPa()),
                readDouble(tag, "ReleaseDeadbandKPa", fallback.releaseDeadbandKPa()),
                readDouble(tag, "EmergencyDropRateKPaPerS", fallback.emergencyDropRateKPaPerS()),
                readDouble(tag, "FullServiceReductionKPa", fallback.fullServiceReductionKPa()),
                readDouble(tag, "BcMaxKPa", fallback.bcMaxKPa())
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
            tag.putString("Side", part.side().name());
            tag.putString("Axis", part.axis().name());
            tag.putDouble("SlideDistance", part.slideDistance());
            tag.putInt("PairSize", part.pairSize());
            tag.putDouble("Direction", part.direction());
            ListTag materials = new ListTag();
            for (String material : part.materials()) {
                materials.add(StringTag.valueOf(material));
            }

            tag.put("Materials", materials);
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
            TrainDoorSide side = TrainDoorSide.fromString(tag.getString("Side"));
            TrainDoorAxis axis = TrainDoorAxis.fromString(tag.getString("Axis"));
            double slideDistance = tag.getDouble("SlideDistance");
            int pairSize = tag.getInt("PairSize");
            double direction = tag.getDouble("Direction");
            List<String> materials = new ArrayList<>();
            if (tag.contains("Materials", Tag.TAG_LIST)) {
                ListTag materialTags = tag.getList("Materials", Tag.TAG_STRING);
                for (int materialIndex = 0; materialIndex < materialTags.size(); materialIndex++) {
                    materials.add(materialTags.getString(materialIndex));
                }
            }

            parts.add(new TrainDoorPart(side, axis, slideDistance, pairSize, direction, List.copyOf(materials)));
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
            notchCurrent.add(net.minecraft.nbt.DoubleTag.valueOf(value));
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
