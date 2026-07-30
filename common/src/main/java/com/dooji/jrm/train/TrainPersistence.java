package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainSafetyState;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.train.simulation.BrakeMode;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import com.dooji.jrm.train.script.ServerTrainScriptVars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.EnumSet;

public class TrainPersistence {
    public static void read(TrainEntity train, CompoundTag tag) {
        TrainControlState control = train.control();
        TrainBrakeState brakes = train.brakes();
        TrainAtsState ats = train.ats();
        TrainSafetyState safety = train.safety();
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
            control.setThrottleNotch(tag.getInt("ThrottleNotch"));
        }

        if (tag.contains("RailHeight")) {
            train.setRailHeight(tag.getDouble("RailHeight"));
        }

        if (tag.contains("ForwardSign")) {
            control.setForwardSignLocal(tag.getInt("ForwardSign") >= 0 ? 1 : -1);
        }

        control.setDriveSignLocal(tag.getInt("DriveSign") >= 0 ? 1 : -1);

        if (tag.contains("Reverser")) {
            control.setReverserLocal(Mth.clamp(tag.getInt("Reverser"), -1, 1));
            train.data().set(TrainEntityDataKeys.dataReverser, control.getReverser());
        }

        if (tag.contains("DoorLeftTarget")) {
            control.setDoorLeftTargetLocal(tag.getBoolean("DoorLeftTarget"));
            control.syncDoorTargetsToData();
        }

        if (tag.contains("DoorRightTarget")) {
            control.setDoorRightTargetLocal(tag.getBoolean("DoorRightTarget"));
            control.syncDoorTargetsToData();
        }

        if (tag.contains("DoorLeftProgress")) {
            control.setDoorLeftProgress(tag.getFloat("DoorLeftProgress"));
            control.syncDoorProgressToData();
        }

        if (tag.contains("DoorRightProgress")) {
            control.setDoorRightProgress(tag.getFloat("DoorRightProgress"));
            control.syncDoorProgressToData();
        }

        if (tag.contains("BrakeCylinder")) {
            brakes.setBrakeCylinderKpa(tag.getDouble("BrakeCylinder"));
        }

        if (tag.contains("MainReservoir")) {
            brakes.setMainReservoirKpa(tag.getDouble("MainReservoir"));
        }

        if (tag.contains("CompressorActive")) {
            brakes.setCompressorActive(tag.getBoolean("CompressorActive"));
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

        if (tag.contains("DoorStates")) {
            control.loadDoorStates(tag.getString("DoorStates"));
            control.syncDoorStatesToData();
        }

        if (!train.level().isClientSide) {
            train.schedulePlacementRefresh();
            train.walking().readSavedStates(tag);
        }

        if (tag.contains("InteriorLightsOn")) {
            control.setInteriorLightsOn(tag.getBoolean("InteriorLightsOn"));
        }

        if (tag.contains("HeadLightsOn")) {
            control.setHeadLightsOn(tag.getBoolean("HeadLightsOn"));
        }

        if (tag.contains("TailLightsOn")) {
            control.setTailLightsOn(tag.getBoolean("TailLightsOn"));
        }

        if (tag.contains("PantographRaised")) {
            control.setPantographRaised(tag.getBoolean("PantographRaised"));
        }

        if (tag.contains("PantographProgress")) {
            control.setPantographProgress(tag.getFloat("PantographProgress"));
        }

        ServerTrainScriptVars.read(train, tag);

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
            brakes.setBrakePipeKpa(tag.getDouble("BrakePipeKpa"));
        }

        if (tag.contains("BrakePipeRefKpa")) {
            brakes.setBrakePipeRefKpa(tag.getDouble("BrakePipeRefKpa"));
        }

        if (tag.contains("BrakePipeDropRate")) {
            brakes.setBrakePipeDropRateKpaPerSec(tag.getDouble("BrakePipeDropRate"));
        }

        if (tag.contains("BrakePipeNormalKpa")) {
            brakes.setBrakePipeNormalKpa(tag.getDouble("BrakePipeNormalKpa"));
            loadedBrakePipeNormalKpa = brakes.getBrakePipeNormalKpa();
        }

        if (tag.contains("BrakePipeLastKpa")) {
            brakes.setLastBrakePipeKpa(tag.getDouble("BrakePipeLastKpa"));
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
            BrakeMode[] modes = BrakeMode.values();
            if (mode >= 0 && mode < modes.length) {
                brakes.setBrakeCylinderMode(modes[mode]);
                train.data().set(TrainEntityDataKeys.dataBcMode, (byte) mode);
            }
        }

        if (tag.contains("AtsState")) {
            ats.setAtsStateValue(tag.getInt("AtsState"));
            train.data().set(TrainEntityDataKeys.dataAtsState, (byte) ats.getAtsStateValue());
        }

        if (tag.contains("AtsEmergency")) {
            ats.setAtsEmergencyActiveFlag(tag.getBoolean("AtsEmergency"));
        }

        if (tag.contains("AtsOverspeedTicks")) {
            ats.setAtsOverspeedTicks(tag.getInt("AtsOverspeedTicks"));
        }

        if (tag.contains("AtsAcknowledged")) {
            ats.setAtsAcknowledgedFlag(tag.getBoolean("AtsAcknowledged"));
        }

        if (tag.contains("AtsResetRequested")) {
            ats.setAtsResetRequestedFlag(tag.getBoolean("AtsResetRequested"));
        }

        if (tag.contains("AtsAckTicks")) {
            ats.setAtsAckTicksValue(tag.getInt("AtsAckTicks"));
            train.data().set(TrainEntityDataKeys.dataAtsAckTicks, ats.getAtsAckTicksValue());
        }

        if (tag.contains("CurrentSpeedLimit")) {
            ats.setCurrentSpeedLimit(tag.getInt("CurrentSpeedLimit"));
            train.data().set(TrainEntityDataKeys.dataSpeedLimit, ats.getCurrentSpeedLimitValue());
        }

        if (tag.contains("AtsServiceBrakeActive")) {
            ats.setAtsServiceBrakeActiveFlag(tag.getBoolean("AtsServiceBrakeActive"));
        }

        if (tag.contains("AtsPrevValid")) {
            ats.setAtsPrevValid(tag.getBoolean("AtsPrevValid"));
        }

        if (tag.contains("AtsPrevSegment", Tag.TAG_COMPOUND)) {
            ats.setAtsPrevSegment(loadSegment(tag.getCompound("AtsPrevSegment")));
        }

        if (tag.contains("AtsPrevRawDistance")) {
            ats.setAtsPrevRawDistance(tag.getDouble("AtsPrevRawDistance"));
        }

        if (tag.contains("AtsPrevNormDistance")) {
            ats.setAtsPrevNormDistance(tag.getDouble("AtsPrevNormDistance"));
        }

        if (tag.contains("AtsLastBeaconValid")) {
            ats.setAtsLastBeaconValid(tag.getBoolean("AtsLastBeaconValid"));
        }

        if (tag.contains("AtsLastBeaconSegment", Tag.TAG_COMPOUND)) {
            ats.setAtsLastBeaconSegment(loadSegment(tag.getCompound("AtsLastBeaconSegment")));
        }

        if (tag.contains("AtsLastBeaconDistance")) {
            ats.setAtsLastBeaconDistance(tag.getDouble("AtsLastBeaconDistance"));
        }

        if (tag.contains("AtsPPatternActive")) {
            ats.setAtsPPatternActiveFlag(tag.getBoolean("AtsPPatternActive"));
        }

        if (tag.contains("AtsPPatternDistance")) {
            ats.setAtsPPatternDistanceMValue(tag.getDouble("AtsPPatternDistance"));
        }

        if (tag.contains("AtsPPatternTargetSpeed")) {
            ats.setAtsPPatternTargetSpeedKmhValue(tag.getDouble("AtsPPatternTargetSpeed"));
        }

        if (tag.contains("AtsPPatternSource")) {
            ats.setAtsPPatternSourceValue(tag.getInt("AtsPPatternSource"));
        }

        if (tag.contains("AtsPSpeedFilteredKmh")) {
            ats.setAtsPSpeedFilteredKmh(tag.getDouble("AtsPSpeedFilteredKmh"));
        }

        if (tag.contains("AtsPServiceOverspeedTicks")) {
            ats.setAtsPServiceOverspeedTicks(tag.getInt("AtsPServiceOverspeedTicks"));
        }

        if (tag.contains("AtsPEmergencyOverspeedTicks")) {
            ats.setAtsPEmergencyOverspeedTicks(tag.getInt("AtsPEmergencyOverspeedTicks"));
        }

        if (tag.contains("AtsPReleaseTicks")) {
            ats.setAtsPReleaseTicks(tag.getInt("AtsPReleaseTicks"));
        }

        if (tag.contains("AtsPEmergencyReleaseTicks")) {
            ats.setAtsPEmergencyReleaseTicks(tag.getInt("AtsPEmergencyReleaseTicks"));
        }

        if (tag.contains("AtsPWarningActive")) {
            ats.setAtsPWarningActiveFlag(tag.getBoolean("AtsPWarningActive"));
        }

        if (tag.contains("EmergencyBrakeSources", Tag.TAG_LIST)) {
            ListTag sourceList = tag.getList("EmergencyBrakeSources", Tag.TAG_STRING);
            EnumSet<TrainSafetyState.EmergencyBrakeSource> sources = EnumSet.noneOf(TrainSafetyState.EmergencyBrakeSource.class);
            for (int i = 0; i < sourceList.size(); i++) {
                sources.add(TrainSafetyState.EmergencyBrakeSource.valueOf(sourceList.getString(i)));
            }

            safety.setEmergencyBrakeSources(sources);
        }

        if (tag.contains("LineCurrentA")) {
            control.setLineCurrentA(tag.getDouble("LineCurrentA"));
        }

        if (tag.contains("TractionCurrentA")) {
            control.setTractionCurrentA(tag.getDouble("TractionCurrentA"));
        }

        if (tag.contains("AtsPServicePatternSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPServicePatternSpeed, tag.getFloat("AtsPServicePatternSpeed"));
        }

        if (tag.contains("AtsPEmergencyPatternSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed, tag.getFloat("AtsPEmergencyPatternSpeed"));
        }

        if (tag.contains("AtsPPatternTargetSpeed")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternTargetSpeed, (float) ats.getAtsPPatternTargetSpeedKmhValue());
        }

        if (tag.contains("AtsPPatternDistance")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternDistance, (float) ats.getAtsPPatternDistanceMValue());
        }

        if (tag.contains("AtsPPatternSource")) {
            train.data().set(TrainEntityDataKeys.dataAtsPPatternSource, (byte) ats.getAtsPPatternSourceValue());
        }

        if (ats.isAtsEmergencyActiveFlag()) {
            safety.requestEmergencyBrake(TrainSafetyState.EmergencyBrakeSource.ATS);
        }

        train.data().set(TrainEntityDataKeys.dataAtsPServiceActive, ats.isAtsServiceBrakeActiveFlag());
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyActive, ats.isAtsEmergencyActiveFlag());
        train.data().set(TrainEntityDataKeys.dataEmergencyBrakeActive, safety.isEmergencyBrakeActive());
        train.data().set(TrainEntityDataKeys.dataPantographRaised, control.isPantographRaised());
        train.data().set(TrainEntityDataKeys.dataPantographProgress, control.getPantographProgress());
        train.data().set(TrainEntityDataKeys.dataLinePowered, control.isLinePowered());

        if (train.getAnchor() != null) {
            syncEntityDataFromLoadedState(train);
            train.syncBrakeState();

            if (brakePipePressurePa != null) {
                int nodes = brakePipeNodes > 0 ? brakePipeNodes : brakePipePressurePa.length;
                if (nodes == brakePipePressurePa.length) {
                    TrainDefinition def = train.getDefinition();
                    double length = Double.isFinite(brakePipeLength) ? brakePipeLength : def.bodyLength();
                    double diameter = Double.isFinite(brakePipeDiameter) ? brakePipeDiameter : 0.032;
                    BrakePipeModel restored = BrakePipeModel.fromState(length, diameter, brakePipePressurePa, brakePipeVelocity);
                    if (restored != null) {
                        brakes.setBrakePipe(restored);
                        if (brakes.getBrakePipeNormalKpa() <= 0.0) {
                            brakes.setBrakePipeNormalKpa(def.pressure().brakePipeNormalKpa());
                        }
                    }
                }
            }

            if (Double.isFinite(loadedBrakePipeNormalKpa) && loadedBrakePipeNormalKpa > 0.0) {
                brakes.setBrakePipeNormalKpa(loadedBrakePipeNormalKpa);
            }

            train.rail().ensureDistances();

            if (!train.level().isClientSide) {
                train.rail().updateFromBogies();
                train.seats().scheduleSpawn();
            }
        }
    }

    private static void syncEntityDataFromLoadedState(TrainEntity train) {
        TrainControlState control = train.control();
        TrainBrakeState brakes = train.brakes();
        train.data().set(TrainEntityDataKeys.dataSpeed, (float) train.getSpeed());
        train.data().set(TrainEntityDataKeys.dataThrottle, control.getThrottleNotch());
        train.data().set(TrainEntityDataKeys.dataBrakeCylinder, (float) brakes.getBrakeCylinderKpa());
        train.data().set(TrainEntityDataKeys.dataCompressorActive, brakes.isCompressorActive());
        train.data().set(TrainEntityDataKeys.dataReverser, control.getReverser());
        control.syncDoorTargetsToData();
        control.syncDoorProgressToData();
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) brakes.getMainReservoirKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) brakes.getBrakePipeKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) brakes.getBrakePipeRefKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) brakes.getBrakePipeDropRateKpaPerSec());
        train.data().set(TrainEntityDataKeys.dataBcMode, (byte) brakes.getBrakeCylinderMode().ordinal());
        train.data().set(TrainEntityDataKeys.dataPantographRaised, control.isPantographRaised());
        train.data().set(TrainEntityDataKeys.dataPantographProgress, control.getPantographProgress());
        train.data().set(TrainEntityDataKeys.dataLinePowered, control.isLinePowered());
        train.data().set(TrainEntityDataKeys.dataEmergencyBrakeActive, train.safety().isEmergencyBrakeActive());
    }

    public static void write(TrainEntity train, CompoundTag tag) {
        TrainControlState control = train.control();
        TrainBrakeState brakes = train.brakes();
        TrainAtsState ats = train.ats();
        TrainSafetyState safety = train.safety();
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

        if (control.getThrottleNotch() != 0) {
            tag.putInt("ThrottleNotch", control.getThrottleNotch());
        }

        if (brakes.getBrakeCylinderKpa() > 0.0) {
            tag.putDouble("BrakeCylinder", brakes.getBrakeCylinderKpa());
        }

        if (brakes.getMainReservoirKpa() > 0.0) {
            tag.putDouble("MainReservoir", brakes.getMainReservoirKpa());
        }

        if (brakes.isCompressorActive()) {
            tag.putBoolean("CompressorActive", true);
        }

        if (train.getRailHeight() != 0.0) {
            tag.putDouble("RailHeight", train.getRailHeight());
        }

        if (control.getForwardSign() != 1) {
            tag.putInt("ForwardSign", control.getForwardSign());
        }

        if (control.getDriveSign() != control.getForwardSign()) {
            tag.putInt("DriveSign", control.getDriveSign());
        }

        if (control.getReverser() != 0) {
            tag.putInt("Reverser", control.getReverser());
        }

        if (control.isDoorLeftTargetOpen()) {
            tag.putBoolean("DoorLeftTarget", true);
        }

        if (control.isDoorRightTargetOpen()) {
            tag.putBoolean("DoorRightTarget", true);
        }

        if (control.getDoorLeftProgress() > 0.0f) {
            tag.putFloat("DoorLeftProgress", control.getDoorLeftProgress());
        }

        if (control.getDoorRightProgress() > 0.0f) {
            tag.putFloat("DoorRightProgress", control.getDoorRightProgress());
        }

        String doorStates = train.data().get(TrainEntityDataKeys.dataDoorStates);
        if (!doorStates.isEmpty()) {
            tag.putString("DoorStates", doorStates);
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

        if (!train.level().isClientSide) {
            train.walking().writeSavedStates(tag);
        }

        tag.putBoolean("InteriorLightsOn", control.areInteriorLightsOn());
        tag.putBoolean("HeadLightsOn", control.areHeadLightsOn());
        tag.putBoolean("TailLightsOn", control.areTailLightsOn());
        tag.putBoolean("PantographRaised", control.isPantographRaised());
        tag.putFloat("PantographProgress", control.getPantographProgress());
        ServerTrainScriptVars.write(train, tag);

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

        if (brakes.getBrakePipeKpa() > 0.0) {
            tag.putDouble("BrakePipeKpa", brakes.getBrakePipeKpa());
        }

        if (brakes.getBrakePipeRefKpa() > 0.0) {
            tag.putDouble("BrakePipeRefKpa", brakes.getBrakePipeRefKpa());
        }

        if (brakes.getBrakePipeDropRateKpaPerSec() != 0.0) {
            tag.putDouble("BrakePipeDropRate", brakes.getBrakePipeDropRateKpaPerSec());
        }

        if (brakes.getBrakePipeNormalKpa() > 0.0) {
            tag.putDouble("BrakePipeNormalKpa", brakes.getBrakePipeNormalKpa());
        }

        if (Double.isFinite(brakes.getLastBrakePipeKpa())) {
            tag.putDouble("BrakePipeLastKpa", brakes.getLastBrakePipeKpa());
        }

        if (brakes.getBrakePipe() != null) {
            tag.putDouble("BrakePipeLength", brakes.getBrakePipe().lengthMeters());
            tag.putDouble("BrakePipeDiameter", brakes.getBrakePipe().diameterMeters());
            tag.putInt("BrakePipeNodes", brakes.getBrakePipe().nodes());
            tag.put("BrakePipePressurePa", writeDoubleList(brakes.getBrakePipe().pressurePaSnapshot()));
            tag.put("BrakePipeVelocity", writeDoubleList(brakes.getBrakePipe().velocitySnapshot()));
        }

        if (brakes.getBrakeCylinderMode() != BrakeMode.RELEASE) {
            tag.putInt("BrakeCylinderMode", brakes.getBrakeCylinderMode().ordinal());
        }

        if (ats.getAtsStateValue() != TrainEntity.atsStateNone) {
            tag.putInt("AtsState", ats.getAtsStateValue());
        }

        if (safety.isEmergencyBrakeActive()) {
            ListTag sourceList = new ListTag();
            for (TrainSafetyState.EmergencyBrakeSource source : safety.emergencyBrakeSources()) {
                sourceList.add(StringTag.valueOf(source.name()));
            }

            tag.put("EmergencyBrakeSources", sourceList);
        }

        if (ats.isAtsEmergencyActiveFlag()) {
            tag.putBoolean("AtsEmergency", true);
        }

        if (ats.getAtsOverspeedTicks() != 0) {
            tag.putInt("AtsOverspeedTicks", ats.getAtsOverspeedTicks());
        }

        if (ats.isAtsAcknowledgedFlag()) {
            tag.putBoolean("AtsAcknowledged", true);
        }

        if (ats.isAtsResetRequestedFlag()) {
            tag.putBoolean("AtsResetRequested", true);
        }

        if (ats.getAtsAckTicksValue() != 0) {
            tag.putInt("AtsAckTicks", ats.getAtsAckTicksValue());
        }

        if (ats.getCurrentSpeedLimitValue() > 0) {
            tag.putInt("CurrentSpeedLimit", ats.getCurrentSpeedLimitValue());
        }

        if (ats.isAtsServiceBrakeActiveFlag()) {
            tag.putBoolean("AtsServiceBrakeActive", true);
        }

        if (ats.isAtsPrevValid()) {
            tag.putBoolean("AtsPrevValid", true);
            CompoundTag prevSeg = saveSegment(ats.getAtsPrevSegment());
            if (prevSeg != null) {
                tag.put("AtsPrevSegment", prevSeg);
            }
            tag.putDouble("AtsPrevRawDistance", ats.getAtsPrevRawDistance());
            tag.putDouble("AtsPrevNormDistance", ats.getAtsPrevNormDistance());
        }

        if (ats.isAtsLastBeaconValid()) {
            tag.putBoolean("AtsLastBeaconValid", true);
            CompoundTag lastSeg = saveSegment(ats.getAtsLastBeaconSegment());
            if (lastSeg != null) {
                tag.put("AtsLastBeaconSegment", lastSeg);
            }
            tag.putDouble("AtsLastBeaconDistance", ats.getAtsLastBeaconDistance());
        }

        if (ats.isAtsPPatternActiveFlag()) {
            tag.putBoolean("AtsPPatternActive", true);
            tag.putDouble("AtsPPatternDistance", ats.getAtsPPatternDistanceMValue());
            tag.putDouble("AtsPPatternTargetSpeed", ats.getAtsPPatternTargetSpeedKmhValue());
            tag.putInt("AtsPPatternSource", ats.getAtsPPatternSourceValue());
        }

        if (Double.isFinite(ats.getAtsPSpeedFilteredKmh()) && ats.getAtsPSpeedFilteredKmh() != 0.0) {
            tag.putDouble("AtsPSpeedFilteredKmh", ats.getAtsPSpeedFilteredKmh());
        }

        if (ats.getAtsPServiceOverspeedTicks() != 0) {
            tag.putInt("AtsPServiceOverspeedTicks", ats.getAtsPServiceOverspeedTicks());
        }

        if (ats.getAtsPEmergencyOverspeedTicks() != 0) {
            tag.putInt("AtsPEmergencyOverspeedTicks", ats.getAtsPEmergencyOverspeedTicks());
        }

        if (ats.getAtsPReleaseTicks() != 0) {
            tag.putInt("AtsPReleaseTicks", ats.getAtsPReleaseTicks());
        }

        if (ats.getAtsPEmergencyReleaseTicks() != 0) {
            tag.putInt("AtsPEmergencyReleaseTicks", ats.getAtsPEmergencyReleaseTicks());
        }

        if (ats.isAtsPWarningActiveFlag()) {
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

        if (control.getLineCurrentA() != 0.0) {
            tag.putDouble("LineCurrentA", control.getLineCurrentA());
        }

        if (control.getTractionCurrentA() != 0.0) {
            tag.putDouble("TractionCurrentA", control.getTractionCurrentA());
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
