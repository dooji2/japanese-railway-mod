package com.dooji.jrm.entity;

import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.simulation.BrakeMode;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;

public class TrainEntityDataKeys {
    public static final EntityDataAccessor<Integer> frontBogieId = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> rearBogieId = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> dataSpeed = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> dataThrottle = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> dataBrakeCylinder = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> dataCompressorActive = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> dataReverser = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Boolean> dataDoorLeftTarget = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> dataDoorRightTarget = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Float> dataDoorLeftProgress = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataDoorRightProgress = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBrakePipe = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBrakePipeRef = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBrakePipeDropRate = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataMainReservoir = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataLineCurrent = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Byte> dataBcMode = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BYTE);
    public static final EntityDataAccessor<Integer> dataSpeedLimit = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Byte> dataAtsState = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BYTE);
    public static final EntityDataAccessor<Integer> dataAtsAckTicks = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> dataAtsPPatternTargetSpeed = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataAtsPPatternDistance = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataAtsPServicePatternSpeed = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataAtsPEmergencyPatternSpeed = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Byte> dataAtsPPatternSource = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BYTE);
    public static final EntityDataAccessor<Boolean> dataAtsPServiceActive = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> dataAtsPEmergencyActive = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> dataInteriorLights = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Boolean> dataPantographRaised = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Float> dataPantographProgress = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> dataLinePowered = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<String> dataTrainType = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.STRING);
    public static final EntityDataAccessor<Float> dataBodyRoll = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBodyPitch = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBodyHeave = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBodySway = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataBodyHuntYaw = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataLongAccel = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> dataLongJerk = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<String> dataConsistId = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.STRING);
    public static final EntityDataAccessor<Float> dataScenarioRemainingDistance = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> dataScenarioDwellTicksRemaining = SynchedEntityData.defineId(TrainEntity.class, EntityDataSerializers.INT);

    public static void init() {
    }

    public static void define(SynchedEntityData.Builder builder) {
        builder.define(frontBogieId, -1);
        builder.define(rearBogieId, -1);
        builder.define(dataSpeed, 0.0f);
        builder.define(dataThrottle, 0);
        builder.define(dataBrakeCylinder, 0.0f);
        builder.define(dataCompressorActive, false);
        builder.define(dataReverser, 0);
        builder.define(dataDoorLeftTarget, false);
        builder.define(dataDoorRightTarget, false);
        builder.define(dataDoorLeftProgress, 0.0f);
        builder.define(dataDoorRightProgress, 0.0f);
        builder.define(dataBrakePipe, 0.0f);
        builder.define(dataBrakePipeRef, 0.0f);
        builder.define(dataBrakePipeDropRate, 0.0f);
        builder.define(dataMainReservoir, 0.0f);
        builder.define(dataLineCurrent, 0.0f);
        builder.define(dataBcMode, (byte) BrakeMode.RELEASE.ordinal());
        builder.define(dataSpeedLimit, 0);
        builder.define(dataAtsState, (byte) TrainEntity.atsStateNone);
        builder.define(dataAtsAckTicks, 0);
        builder.define(dataAtsPPatternTargetSpeed, 0.0f);
        builder.define(dataAtsPPatternDistance, 0.0f);
        builder.define(dataAtsPServicePatternSpeed, 0.0f);
        builder.define(dataAtsPEmergencyPatternSpeed, 0.0f);
        builder.define(dataAtsPPatternSource, (byte) TrainEntity.atsPSourceNone);
        builder.define(dataAtsPServiceActive, false);
        builder.define(dataAtsPEmergencyActive, false);
        builder.define(dataInteriorLights, false);
        builder.define(dataPantographRaised, false);
        builder.define(dataPantographProgress, 0.0f);
        builder.define(dataLinePowered, false);
        builder.define(dataTrainType, TrainRegistry.defaultTrainId.toString());
        builder.define(dataBodyRoll, 0.0f);
        builder.define(dataBodyPitch, 0.0f);
        builder.define(dataBodyHeave, 0.0f);
        builder.define(dataBodySway, 0.0f);
        builder.define(dataBodyHuntYaw, 0.0f);
        builder.define(dataLongAccel, 0.0f);
        builder.define(dataLongJerk, 0.0f);
        builder.define(dataConsistId, "");
        builder.define(dataScenarioRemainingDistance, Float.POSITIVE_INFINITY);
        builder.define(dataScenarioDwellTicksRemaining, 0);
    }
}
