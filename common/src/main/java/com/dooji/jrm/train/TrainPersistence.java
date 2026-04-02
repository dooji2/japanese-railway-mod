package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.train.simulation.BrakeCylinderState;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class TrainPersistence {
    public static void read(TrainEntity train, CompoundTag tag) {
        double brakePipeLength = Double.NaN;
        double brakePipeDiameter = Double.NaN;
        int brakePipeNodes = -1;
        double[] brakePipePressurePa = null;
        double[] brakePipeVelocity = null;
        double loadedBrakePipeNormalKpa = Double.NaN;

        if (tag.contains("Rail")) {
            train.setAnchorLocal(RailAnchor.load(tag.getCompound("Rail")));
        }

        if (tag.contains("FrontDist")) {
            train.setFrontDistance(tag.getDouble("FrontDist"));
        }

        if (tag.contains("RearDist")) {
            train.setRearDistance(tag.getDouble("RearDist"));
        }

        if (tag.contains("Speed")) {
            train.setSpeed(tag.getDouble("Speed"));
        }

        if (tag.contains("ThrottleNotch")) {
            train.setThrottleNotch(tag.getInt("ThrottleNotch"));
        }

        if (tag.contains("RailHeight")) {
            train.setRailHeight(tag.getDouble("RailHeight"));
        }

        if (tag.contains("ForwardSign")) {
            train.setForwardSignLocal(tag.getInt("ForwardSign") >= 0 ? 1 : -1);
        }

        if (tag.contains("DriveSign")) {
            train.setDriveSignLocal(tag.getInt("DriveSign") >= 0 ? 1 : -1);
        } else {
            train.setDriveSignLocal(train.getForwardSign());
        }

        if (tag.contains("Reverser")) {
            train.setReverserLocal(Mth.clamp(tag.getInt("Reverser"), -1, 1));
            train.data().set(TrainEntityDataKeys.dataReverser, train.getReverser());
        }

        if (tag.contains("DoorLeftTarget")) {
            train.setDoorLeftTargetLocal(tag.getBoolean("DoorLeftTarget"));
            train.syncDoorTargetsToData();
        }

        if (tag.contains("DoorRightTarget")) {
            train.setDoorRightTargetLocal(tag.getBoolean("DoorRightTarget"));
            train.syncDoorTargetsToData();
        }

        if (tag.contains("DoorLeftProgress")) {
            train.setDoorLeftProgress(tag.getFloat("DoorLeftProgress"));
            train.syncDoorProgressToData();
        }

        if (tag.contains("DoorRightProgress")) {
            train.setDoorRightProgress(tag.getFloat("DoorRightProgress"));
            train.syncDoorProgressToData();
        }

        if (tag.contains("BrakeCylinder")) {
            train.setBrakeCylinderKpa(tag.getDouble("BrakeCylinder"));
        }

        if (tag.contains("MainReservoir")) {
            train.setMainReservoirKpa(tag.getDouble("MainReservoir"));
        }

        if (tag.contains("CompressorActive")) {
            train.setCompressorActive(tag.getBoolean("CompressorActive"));
        }

        if (tag.contains("TrainType")) {
            ResourceLocation trainTypeId = ResourceLocation.tryParse(tag.getString("TrainType"));
            if (trainTypeId != null) {
                train.setTrainTypeLocal(trainTypeId);
            }
        }

        double couplerFrontOffsetOverride = tag.contains("CouplerFrontOffsetOverride") ? tag.getDouble("CouplerFrontOffsetOverride") : Double.NaN;
        double couplerRearOffsetOverride = tag.contains("CouplerRearOffsetOverride") ? tag.getDouble("CouplerRearOffsetOverride") : Double.NaN;
        train.setCouplerOffsets(couplerFrontOffsetOverride, couplerRearOffsetOverride);

        train.data().set(TrainEntityDataKeys.dataTrainType, train.getTrainType().toString());

        if (tag.contains("RuntimeProfile", Tag.TAG_COMPOUND)) {
            TrainDefinition fallbackDefinition = TrainRegistry.get(train.getTrainType());
            TrainDefinition runtimeDefinition = TrainRuntimeProfile.load(tag.getCompound("RuntimeProfile"), fallbackDefinition, train.getTrainType());
            if (runtimeDefinition.id().equals(train.getTrainType())) {
                train.setRuntimeDefinition(runtimeDefinition);
            } else {
                train.clearRuntimeDefinition();
            }
        } else {
            train.clearRuntimeDefinition();
        }

        if (tag.contains("InteriorLightsOn")) {
            train.setInteriorLightsOn(tag.getBoolean("InteriorLightsOn"));
        }

        if (tag.contains("PantographRaised")) {
            train.setPantographRaised(tag.getBoolean("PantographRaised"));
        }

        if (tag.contains("PantographProgress")) {
            train.setPantographProgress(tag.getFloat("PantographProgress"));
        }

        if (tag.hasUUID("FrontBogie")) {
            train.setFrontBogieUuid(tag.getUUID("FrontBogie"));
        }

        if (tag.hasUUID("RearBogie")) {
            train.setRearBogieUuid(tag.getUUID("RearBogie"));
        }

        if (tag.hasUUID("ConsistId")) {
            train.setConsistId(tag.getUUID("ConsistId"));
        }

        if (tag.hasUUID("ConsistLead")) {
            int consistSize = tag.contains("ConsistSize") ? tag.getInt("ConsistSize") : 1;
            boolean consistInverted = tag.contains("ConsistInverted") && tag.getBoolean("ConsistInverted");
            train.setPendingConsist(tag.getUUID("ConsistLead"), tag.getInt("ConsistIndex"), consistSize, consistInverted);
        }

        if (tag.contains("BrakePipeKpa")) {
            train.setBrakePipeKpa(tag.getDouble("BrakePipeKpa"));
        }

        if (tag.contains("BrakePipeRefKpa")) {
            train.setBrakePipeRefKpa(tag.getDouble("BrakePipeRefKpa"));
        }

        if (tag.contains("BrakePipeDropRate")) {
            train.setBrakePipeDropRateKpaPerSec(tag.getDouble("BrakePipeDropRate"));
        }

        if (tag.contains("BrakePipeNormalKpa")) {
            train.setBrakePipeNormalKpa(tag.getDouble("BrakePipeNormalKpa"));
            loadedBrakePipeNormalKpa = train.getBrakePipeNormalKpa();
        }

        if (tag.contains("BrakePipeLastKpa")) {
            train.setLastBrakePipeKpa(tag.getDouble("BrakePipeLastKpa"));
        }

        if (tag.contains("BrakePipeLength")) {
            brakePipeLength = tag.getDouble("BrakePipeLength");
        }

        if (tag.contains("BrakePipeDiameter")) {
            brakePipeDiameter = tag.getDouble("BrakePipeDiameter");
        }

        if (tag.contains("BrakePipeNodes")) {
            brakePipeNodes = tag.getInt("BrakePipeNodes");
        }

        if (tag.contains("BrakePipePressurePa", Tag.TAG_LIST)) {
            brakePipePressurePa = readDoubleList(tag, "BrakePipePressurePa");
        }

        if (tag.contains("BrakePipeVelocity", Tag.TAG_LIST)) {
            brakePipeVelocity = readDoubleList(tag, "BrakePipeVelocity");
        }

        if (tag.contains("BrakeCylinderMode")) {
            int mode = tag.getInt("BrakeCylinderMode");
            BrakeCylinderState.Mode[] modes = BrakeCylinderState.Mode.values();
            if (mode >= 0 && mode < modes.length) {
                train.setBrakeCylinderMode(modes[mode]);
                train.data().set(TrainEntityDataKeys.dataBcMode, (byte) mode);
            }
        }

        if (tag.contains("AtsState")) {
            train.setAtsStateValue(tag.getInt("AtsState"));
            train.data().set(TrainEntityDataKeys.dataAtsState, (byte) train.getAtsStateValue());
        }

        if (tag.contains("AtsEmergency")) {
            train.setAtsEmergencyActiveFlag(tag.getBoolean("AtsEmergency"));
        }

        if (tag.contains("AtsOverspeedTicks")) {
            train.setAtsOverspeedTicks(tag.getInt("AtsOverspeedTicks"));
        }

        if (tag.contains("AtsAcknowledged")) {
            train.setAtsAcknowledgedFlag(tag.getBoolean("AtsAcknowledged"));
        }

        if (tag.contains("AtsResetRequested")) {
            train.setAtsResetRequestedFlag(tag.getBoolean("AtsResetRequested"));
        }

        if (tag.contains("AtsAckTicks")) {
            train.setAtsAckTicksValue(tag.getInt("AtsAckTicks"));
            train.data().set(TrainEntityDataKeys.dataAtsAckTicks, train.getAtsAckTicksValue());
        }

        if (tag.contains("CurrentSpeedLimit")) {
            train.setCurrentSpeedLimit(tag.getInt("CurrentSpeedLimit"));
            train.data().set(TrainEntityDataKeys.dataSpeedLimit, train.getCurrentSpeedLimitValue());
        }

        if (tag.contains("AtsServiceBrakeActive")) {
            train.setAtsServiceBrakeActiveFlag(tag.getBoolean("AtsServiceBrakeActive"));
        }

        if (tag.contains("AtsPrevValid")) {
            train.setAtsPrevValid(tag.getBoolean("AtsPrevValid"));
        }

        if (tag.contains("AtsPrevSegment", Tag.TAG_COMPOUND)) {
            train.setAtsPrevSegment(loadSegment(tag.getCompound("AtsPrevSegment")));
        }

        if (tag.contains("AtsPrevRawDistance")) {
            train.setAtsPrevRawDistance(tag.getDouble("AtsPrevRawDistance"));
        }

        if (tag.contains("AtsPrevNormDistance")) {
            train.setAtsPrevNormDistance(tag.getDouble("AtsPrevNormDistance"));
        }

        if (tag.contains("AtsLastBeaconValid")) {
            train.setAtsLastBeaconValid(tag.getBoolean("AtsLastBeaconValid"));
        }

        if (tag.contains("AtsLastBeaconSegment", Tag.TAG_COMPOUND)) {
            train.setAtsLastBeaconSegment(loadSegment(tag.getCompound("AtsLastBeaconSegment")));
        }

        if (tag.contains("AtsLastBeaconDistance")) {
            train.setAtsLastBeaconDistance(tag.getDouble("AtsLastBeaconDistance"));
        }

        if (tag.contains("AtsPPatternActive")) {
            train.setAtsPPatternActiveFlag(tag.getBoolean("AtsPPatternActive"));
        }

        if (tag.contains("AtsPPatternDistance")) {
            train.setAtsPPatternDistanceMValue(tag.getDouble("AtsPPatternDistance"));
        }

        if (tag.contains("AtsPPatternTargetSpeed")) {
            train.setAtsPPatternTargetSpeedKmhValue(tag.getDouble("AtsPPatternTargetSpeed"));
        }

        if (tag.contains("AtsPPatternSource")) {
            train.setAtsPPatternSourceValue(tag.getInt("AtsPPatternSource"));
        }

        if (tag.contains("AtsPSpeedFilteredKmh")) {
            train.setAtsPSpeedFilteredKmh(tag.getDouble("AtsPSpeedFilteredKmh"));
        }

        if (tag.contains("AtsPServiceOverspeedTicks")) {
            train.setAtsPServiceOverspeedTicks(tag.getInt("AtsPServiceOverspeedTicks"));
        }

        if (tag.contains("AtsPEmergencyOverspeedTicks")) {
            train.setAtsPEmergencyOverspeedTicks(tag.getInt("AtsPEmergencyOverspeedTicks"));
        }

        if (tag.contains("AtsPReleaseTicks")) {
            train.setAtsPReleaseTicks(tag.getInt("AtsPReleaseTicks"));
        }

        if (tag.contains("AtsPEmergencyReleaseTicks")) {
            train.setAtsPEmergencyReleaseTicks(tag.getInt("AtsPEmergencyReleaseTicks"));
        }

        if (tag.contains("AtsPWarningActive")) {
            train.setAtsPWarningActiveFlag(tag.getBoolean("AtsPWarningActive"));
        }

        if (tag.contains("LineCurrentA")) {
            train.setLineCurrentA(tag.getDouble("LineCurrentA"));
        }

        if (tag.contains("TractionCurrentA")) {
            train.setTractionCurrentA(tag.getDouble("TractionCurrentA"));
        }

        if (tag.contains("AtsPServicePatternSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPServicePatternSpeed, tag.getFloat("AtsPServicePatternSpeed"));
        }

        if (tag.contains("AtsPEmergencyPatternSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed, tag.getFloat("AtsPEmergencyPatternSpeed"));
        }

        if (tag.contains("AtsPPatternTargetSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternTargetSpeed, (float) train.getAtsPPatternTargetSpeedKmhValue());
        }

        if (tag.contains("AtsPPatternDistance")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternDistance, (float) train.getAtsPPatternDistanceMValue());
        }

        if (tag.contains("AtsPPatternSource")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternSource, (byte) train.getAtsPPatternSourceValue());
        }

        train.data().set(TrainEntityDataKeys.dataAtsPServiceActive, train.isAtsServiceBrakeActiveFlag());
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyActive, train.isAtsEmergencyActiveFlag());
        train.data().set(TrainEntityDataKeys.dataPantographRaised, train.isPantographRaised());
        train.data().set(TrainEntityDataKeys.dataPantographProgress, train.getPantographProgress());
        train.data().set(TrainEntityDataKeys.dataLinePowered, train.isLinePowered());

        if (train.getAnchor() != null) {
            syncEntityDataFromLoadedState(train);
            train.updateSpeedSettings();

            if (brakePipePressurePa != null) {
                int nodes = brakePipeNodes > 0 ? brakePipeNodes : brakePipePressurePa.length;
                if (nodes == brakePipePressurePa.length) {
                    TrainDefinition trainDefinition = train.getDefinition();
                    double length = Double.isFinite(brakePipeLength) ? brakePipeLength : trainDefinition.bodyLength();
                    double diameter = Double.isFinite(brakePipeDiameter) ? brakePipeDiameter : 0.032;
                    BrakePipeModel restored = BrakePipeModel.fromState(length, diameter, brakePipePressurePa, brakePipeVelocity);
                    if (restored != null) {
                        train.setBrakePipe(restored);
                        if (train.getBrakePipeNormalKpa() <= 0.0) {
                            train.setBrakePipeNormalKpa(trainDefinition.pressure().brakePipeNormalKpa());
                        }
                    }
                }
            }

            if (Double.isFinite(loadedBrakePipeNormalKpa) && loadedBrakePipeNormalKpa > 0.0) {
                train.setBrakePipeNormalKpa(loadedBrakePipeNormalKpa);
            }

            train.ensureDistances();

            if (!train.level().isClientSide) {
                train.updateFromBogies();
                train.scheduleSeatSpawn();
            }
        }
    }

    private static void syncEntityDataFromLoadedState(TrainEntity train) {
        train.data().set(TrainEntityDataKeys.dataSpeed, (float) train.getSpeed());
        train.data().set(TrainEntityDataKeys.dataThrottle, train.getThrottleNotch());
        train.data().set(TrainEntityDataKeys.dataBrakeCylinder, (float) train.getBrakeCylinderKpa());
        train.data().set(TrainEntityDataKeys.dataCompressorActive, train.isCompressorActive());
        train.data().set(TrainEntityDataKeys.dataReverser, train.getReverser());
        train.syncDoorTargetsToData();
        train.syncDoorProgressToData();
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) train.getMainReservoirKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) train.getBrakePipeKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) train.getBrakePipeRefKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) train.getBrakePipeDropRateKpaPerSec());
        train.data().set(TrainEntityDataKeys.dataBcMode, (byte) train.getBrakeCylinderMode().ordinal());
        train.data().set(TrainEntityDataKeys.dataPantographRaised, train.isPantographRaised());
        train.data().set(TrainEntityDataKeys.dataPantographProgress, train.getPantographProgress());
        train.data().set(TrainEntityDataKeys.dataLinePowered, train.isLinePowered());
    }

    public static void write(TrainEntity train, CompoundTag tag) {
        if (train.getAnchor() != null) {
            CompoundTag rail = new CompoundTag();
            train.getAnchor().save(rail);
            tag.put("Rail", rail);
        }

        if (!Double.isNaN(train.getFrontDistance())) {
            tag.putDouble("FrontDist", train.getFrontDistance());
        }

        if (!Double.isNaN(train.getRearDistance())) {
            tag.putDouble("RearDist", train.getRearDistance());
        }

        if (train.getSpeed() != 0.0) {
            tag.putDouble("Speed", train.getSpeed());
        }

        if (train.getThrottleNotch() != 0) {
            tag.putInt("ThrottleNotch", train.getThrottleNotch());
        }

        if (train.getBrakeCylinderKpa() > 0.0) {
            tag.putDouble("BrakeCylinder", train.getBrakeCylinderKpa());
        }

        if (train.getMainReservoirKpa() > 0.0) {
            tag.putDouble("MainReservoir", train.getMainReservoirKpa());
        }

        if (train.isCompressorActive()) {
            tag.putBoolean("CompressorActive", true);
        }

        if (train.getRailHeight() != 0.0) {
            tag.putDouble("RailHeight", train.getRailHeight());
        }

        if (train.getForwardSign() != 1) {
            tag.putInt("ForwardSign", train.getForwardSign());
        }

        if (train.getDriveSign() != train.getForwardSign()) {
            tag.putInt("DriveSign", train.getDriveSign());
        }

        if (train.getReverser() != 0) {
            tag.putInt("Reverser", train.getReverser());
        }

        if (train.isDoorLeftTargetOpen()) {
            tag.putBoolean("DoorLeftTarget", true);
        }

        if (train.isDoorRightTargetOpen()) {
            tag.putBoolean("DoorRightTarget", true);
        }

        if (train.getDoorLeftProgress() > 0.0f) {
            tag.putFloat("DoorLeftProgress", train.getDoorLeftProgress());
        }

        if (train.getDoorRightProgress() > 0.0f) {
            tag.putFloat("DoorRightProgress", train.getDoorRightProgress());
        }

        if (train.getTrainType() != null) {
            tag.putString("TrainType", train.getTrainType().toString());
        }

        if (Double.isFinite(train.getCouplerFrontOffsetOverride())) {
            tag.putDouble("CouplerFrontOffsetOverride", train.getCouplerFrontOffsetOverride());
        }

        if (Double.isFinite(train.getCouplerRearOffsetOverride())) {
            tag.putDouble("CouplerRearOffsetOverride", train.getCouplerRearOffsetOverride());
        }

        TrainDefinition runtimeDefinition = train.getRuntimeDefinition();
        if (runtimeDefinition != null) {
            tag.put("RuntimeProfile", TrainRuntimeProfile.save(runtimeDefinition));
        }

        tag.putBoolean("InteriorLightsOn", train.areInteriorLightsOn());
        tag.putBoolean("PantographRaised", train.isPantographRaised());
        tag.putFloat("PantographProgress", train.getPantographProgress());

        if (train.getFrontBogieUuid() != null) {
            tag.putUUID("FrontBogie", train.getFrontBogieUuid());
        }

        if (train.getRearBogieUuid() != null) {
            tag.putUUID("RearBogie", train.getRearBogieUuid());
        }

        if (train.getConsistId() != null) {
            tag.putUUID("ConsistId", train.getConsistId());
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist != null) {
            TrainEntity lead = consist.lead();
            int index = consist.indexOf(train);
            if (lead != null && index >= 0) {
                tag.putUUID("ConsistLead", lead.getUUID());
                tag.putInt("ConsistIndex", index);
                tag.putInt("ConsistSize", consist.cars().size());
                tag.putBoolean("ConsistInverted", consist.entries().get(index).inverted());
            }
        }

        if (train.getBrakePipeKpa() > 0.0) {
            tag.putDouble("BrakePipeKpa", train.getBrakePipeKpa());
        }

        if (train.getBrakePipeRefKpa() > 0.0) {
            tag.putDouble("BrakePipeRefKpa", train.getBrakePipeRefKpa());
        }

        if (train.getBrakePipeDropRateKpaPerSec() != 0.0) {
            tag.putDouble("BrakePipeDropRate", train.getBrakePipeDropRateKpaPerSec());
        }

        if (train.getBrakePipeNormalKpa() > 0.0) {
            tag.putDouble("BrakePipeNormalKpa", train.getBrakePipeNormalKpa());
        }

        if (Double.isFinite(train.getLastBrakePipeKpa())) {
            tag.putDouble("BrakePipeLastKpa", train.getLastBrakePipeKpa());
        }

        if (train.getBrakePipe() != null) {
            tag.putDouble("BrakePipeLength", train.getBrakePipe().lengthMeters());
            tag.putDouble("BrakePipeDiameter", train.getBrakePipe().diameterMeters());
            tag.putInt("BrakePipeNodes", train.getBrakePipe().nodes());
            tag.put("BrakePipePressurePa", writeDoubleList(train.getBrakePipe().pressurePaSnapshot()));
            tag.put("BrakePipeVelocity", writeDoubleList(train.getBrakePipe().velocitySnapshot()));
        }

        if (train.getBrakeCylinderMode() != BrakeCylinderState.Mode.RELEASE) {
            tag.putInt("BrakeCylinderMode", train.getBrakeCylinderMode().ordinal());
        }

        if (train.getAtsStateValue() != TrainEntity.atsStateNone) {
            tag.putInt("AtsState", train.getAtsStateValue());
        }

        if (train.isAtsEmergencyActiveFlag()) {
            tag.putBoolean("AtsEmergency", true);
        }

        if (train.getAtsOverspeedTicks() != 0) {
            tag.putInt("AtsOverspeedTicks", train.getAtsOverspeedTicks());
        }

        if (train.isAtsAcknowledgedFlag()) {
            tag.putBoolean("AtsAcknowledged", true);
        }

        if (train.isAtsResetRequestedFlag()) {
            tag.putBoolean("AtsResetRequested", true);
        }

        if (train.getAtsAckTicksValue() != 0) {
            tag.putInt("AtsAckTicks", train.getAtsAckTicksValue());
        }

        if (train.getCurrentSpeedLimitValue() > 0) {
            tag.putInt("CurrentSpeedLimit", train.getCurrentSpeedLimitValue());
        }

        if (train.isAtsServiceBrakeActiveFlag()) {
            tag.putBoolean("AtsServiceBrakeActive", true);
        }

        if (train.isAtsPrevValid()) {
            tag.putBoolean("AtsPrevValid", true);
            CompoundTag prevSeg = saveSegment(train.getAtsPrevSegment());
            if (prevSeg != null) {
                tag.put("AtsPrevSegment", prevSeg);
            }
            tag.putDouble("AtsPrevRawDistance", train.getAtsPrevRawDistance());
            tag.putDouble("AtsPrevNormDistance", train.getAtsPrevNormDistance());
        }

        if (train.isAtsLastBeaconValid()) {
            tag.putBoolean("AtsLastBeaconValid", true);
            CompoundTag lastSeg = saveSegment(train.getAtsLastBeaconSegment());
            if (lastSeg != null) {
                tag.put("AtsLastBeaconSegment", lastSeg);
            }
            tag.putDouble("AtsLastBeaconDistance", train.getAtsLastBeaconDistance());
        }

        if (train.isAtsPPatternActiveFlag()) {
            tag.putBoolean("AtsPPatternActive", true);
            tag.putDouble("AtsPPatternDistance", train.getAtsPPatternDistanceMValue());
            tag.putDouble("AtsPPatternTargetSpeed", train.getAtsPPatternTargetSpeedKmhValue());
            tag.putInt("AtsPPatternSource", train.getAtsPPatternSourceValue());
        }

        if (Double.isFinite(train.getAtsPSpeedFilteredKmh()) && train.getAtsPSpeedFilteredKmh() != 0.0) {
            tag.putDouble("AtsPSpeedFilteredKmh", train.getAtsPSpeedFilteredKmh());
        }

        if (train.getAtsPServiceOverspeedTicks() != 0) {
            tag.putInt("AtsPServiceOverspeedTicks", train.getAtsPServiceOverspeedTicks());
        }

        if (train.getAtsPEmergencyOverspeedTicks() != 0) {
            tag.putInt("AtsPEmergencyOverspeedTicks", train.getAtsPEmergencyOverspeedTicks());
        }

        if (train.getAtsPReleaseTicks() != 0) {
            tag.putInt("AtsPReleaseTicks", train.getAtsPReleaseTicks());
        }

        if (train.getAtsPEmergencyReleaseTicks() != 0) {
            tag.putInt("AtsPEmergencyReleaseTicks", train.getAtsPEmergencyReleaseTicks());
        }

        if (train.isAtsPWarningActiveFlag()) {
            tag.putBoolean("AtsPWarningActive", true);
        }

        float servicePattern = train.data().get(TrainEntityDataKeys.dataAtsPServicePatternSpeed);
        if (servicePattern != 0.0f) {
            tag.putFloat("AtsPServicePatternSpeed", servicePattern);
        }

        float emergencyPattern = train.data().get(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed);
        if (emergencyPattern != 0.0f) {
            tag.putFloat("AtsPEmergencyPatternSpeed", emergencyPattern);
        }

        if (train.getLineCurrentA() != 0.0) {
            tag.putDouble("LineCurrentA", train.getLineCurrentA());
        }

        if (train.getTractionCurrentA() != 0.0) {
            tag.putDouble("TractionCurrentA", train.getTractionCurrentA());
        }
    }

    private static CompoundTag saveSegment(RailSegment railSegment) {
        if (railSegment == null) {
            return null;
        }

        CompoundTag tag = new CompoundTag();
        tag.putLong("Start", railSegment.startPos().asLong());
        tag.putLong("End", railSegment.endPos().asLong());
        Direction startDir = railSegment.startFacing();
        Direction endDir = railSegment.endFacing();
        tag.putString("StartDir", startDir != null ? startDir.getName() : "north");
        tag.putString("EndDir", endDir != null ? endDir.getName() : "north");
        return tag;
    }

    private static RailSegment loadSegment(CompoundTag tag) {
        if (tag == null || !tag.contains("Start") || !tag.contains("End")) {
            return null;
        }

        BlockPos start = BlockPos.of(tag.getLong("Start"));
        BlockPos end = BlockPos.of(tag.getLong("End"));
        Direction startDir = Direction.byName(tag.getString("StartDir"));
        Direction endDir = Direction.byName(tag.getString("EndDir"));

        if (startDir == null) {
            startDir = Direction.NORTH;
        }

        if (endDir == null) {
            endDir = Direction.NORTH;
        }

        return new RailSegment(start, end, startDir, endDir);
    }

    private static ListTag writeDoubleList(double[] values) {
        ListTag valueList = new ListTag();
        if (values == null) {
            return valueList;
        }

        for (double value : values) {
            valueList.add(DoubleTag.valueOf(value));
        }

        return valueList;
    }

    private static double[] readDoubleList(CompoundTag tag, String tagKey) {
        ListTag valueList = tag.getList(tagKey, Tag.TAG_DOUBLE);
        int size = valueList.size();
        double[] values = new double[size];
        for (int i = 0; i < size; i++) {
            values[i] = valueList.getDouble(i);
        }
        
        return values;
    }
}
