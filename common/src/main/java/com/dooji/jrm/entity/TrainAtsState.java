package com.dooji.jrm.entity;

import com.dooji.jrm.train.safety.ats.TrainAtsSystem;
import net.minecraft.core.BlockPos;

public final class TrainAtsState {
    private final TrainEntity train;

    private int currentSpeedLimit;
    private int atsState;
    private boolean atsEmergencyActive;
    private boolean atsServiceBrakeActive;
    private boolean atsAcknowledged;
    private int atsAckTicks;
    private boolean atsPPatternActive;
    private double atsPPatternDistanceM;
    private double atsPPatternTargetSpeedKmh;
    private int atsPPatternSource;
    private int atsPReleaseTicks;
    private boolean atsPWarningActive;
    private int atsPDriveSign;
    private BlockPos atsPSignalPos;
    private double atsPSignalDistanceM = Double.NaN;
    private int atsPSpeedLimitKmh;
    private int atsPNextSpeedLimitKmh;
    private double atsPNextSpeedLimitDistanceM = Double.NaN;

    public TrainAtsState(TrainEntity train) {
        this.train = train;
    }

    private boolean isClientSide() {
        return train.level() != null && train.level().isClientSide;
    }

    public void acknowledge() {
        TrainAtsSystem.acknowledgeAts(train, false);
    }

    public int getCurrentSpeedLimit() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataSpeedLimit) : currentSpeedLimit;
    }

    public int getAtsState() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataAtsState) : atsState;
    }

    public double getAtsPPatternTargetSpeedKmh() {
        return train.data().get(TrainEntityDataKeys.dataAtsPPatternTargetSpeed);
    }

    public double getAtsPPatternDistanceM() {
        return train.data().get(TrainEntityDataKeys.dataAtsPPatternDistance);
    }

    public double getAtsPServicePatternSpeedKmh() {
        return train.data().get(TrainEntityDataKeys.dataAtsPServicePatternSpeed);
    }

    public int getAtsPPatternSource() {
        return train.data().get(TrainEntityDataKeys.dataAtsPPatternSource);
    }

    public int getCurrentSpeedLimitValue() {
        return currentSpeedLimit;
    }

    public void setCurrentSpeedLimit(int speedLimit) {
        currentSpeedLimit = speedLimit;
    }

    public int getAtsStateValue() {
        return atsState;
    }

    public void setAtsStateValue(int state) {
        atsState = state;
    }

    public boolean isAtsEmergencyActiveFlag() {
        return atsEmergencyActive;
    }

    public void setAtsEmergencyActiveFlag(boolean active) {
        atsEmergencyActive = active;
    }

    public boolean isAtsServiceBrakeActiveFlag() {
        return atsServiceBrakeActive;
    }

    public void setAtsServiceBrakeActiveFlag(boolean active) {
        atsServiceBrakeActive = active;
    }

    public boolean isAtsAcknowledgedFlag() {
        return atsAcknowledged;
    }

    public void setAtsAcknowledgedFlag(boolean acknowledged) {
        atsAcknowledged = acknowledged;
    }

    public int getAtsAckTicksValue() {
        return atsAckTicks;
    }

    public void setAtsAckTicksValue(int ticks) {
        atsAckTicks = ticks;
    }

    public boolean isAtsPPatternActiveFlag() {
        return atsPPatternActive;
    }

    public void setAtsPPatternActiveFlag(boolean active) {
        atsPPatternActive = active;
    }

    public double getAtsPPatternDistanceMValue() {
        return atsPPatternDistanceM;
    }

    public void setAtsPPatternDistanceMValue(double distanceMeters) {
        atsPPatternDistanceM = distanceMeters;
    }

    public double getAtsPPatternTargetSpeedKmhValue() {
        return atsPPatternTargetSpeedKmh;
    }

    public void setAtsPPatternTargetSpeedKmhValue(double speedKmh) {
        atsPPatternTargetSpeedKmh = speedKmh;
    }

    public int getAtsPPatternSourceValue() {
        return atsPPatternSource;
    }

    public void setAtsPPatternSourceValue(int source) {
        atsPPatternSource = source;
    }

    public int getAtsPReleaseTicks() {
        return atsPReleaseTicks;
    }

    public void setAtsPReleaseTicks(int ticks) {
        atsPReleaseTicks = ticks;
    }

    public boolean isAtsPWarningActiveFlag() {
        return atsPWarningActive;
    }

    public void setAtsPWarningActiveFlag(boolean active) {
        atsPWarningActive = active;
    }

    public boolean isAtsPServiceBrakeActive() {
        return train.data().get(TrainEntityDataKeys.dataAtsPServiceActive);
    }

    public boolean isAtsPEmergencyActive() {
        return train.data().get(TrainEntityDataKeys.dataAtsPEmergencyActive);
    }

    public int getAtsPDriveSign() {
        return atsPDriveSign;
    }

    public void setAtsPDriveSign(int driveSign) {
        atsPDriveSign = driveSign;
    }

    public BlockPos getAtsPSignalPos() {
        return atsPSignalPos;
    }

    public void setAtsPSignal(BlockPos signalPos, double distanceMeters) {
        atsPSignalPos = signalPos;
        atsPSignalDistanceM = distanceMeters;
    }

    public double getAtsPSignalDistanceM() {
        return atsPSignalDistanceM;
    }

    public void setAtsPSignalDistanceM(double distanceMeters) {
        atsPSignalDistanceM = distanceMeters;
    }

    public int getAtsPSpeedLimitKmh() {
        return atsPSpeedLimitKmh;
    }

    public void setAtsPSpeedLimitKmh(int speedLimitKmh) {
        atsPSpeedLimitKmh = speedLimitKmh;
    }

    public int getAtsPNextSpeedLimitKmh() {
        return atsPNextSpeedLimitKmh;
    }

    public double getAtsPNextSpeedLimitDistanceM() {
        return atsPNextSpeedLimitDistanceM;
    }

    public void setAtsPNextSpeedLimit(int speedLimitKmh, double distanceMeters) {
        atsPNextSpeedLimitKmh = speedLimitKmh;
        atsPNextSpeedLimitDistanceM = distanceMeters;
    }

    public double getAtsAcknowledgeRemainingSec() {
        int ticks = isClientSide() ? train.data().get(TrainEntityDataKeys.dataAtsAckTicks) : atsAckTicks;
        return Math.max(0, ticks) / 20.0;
    }
}
