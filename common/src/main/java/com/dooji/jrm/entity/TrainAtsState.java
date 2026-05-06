package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.train.safety.ats.TrainAtsSystem;

public final class TrainAtsState {
    private final TrainEntity train;

    private int currentSpeedLimit;
    private int atsState;
    private int atsOverspeedTicks;
    private boolean atsEmergencyActive;
    private boolean atsServiceBrakeActive;
    private boolean atsAcknowledged;
    private boolean atsResetRequested;
    private int atsAckTicks;
    private RailSegment atsPrevSegment;
    private double atsPrevRawDistance;
    private double atsPrevNormDistance;
    private boolean atsPrevValid;
    private RailSegment atsLastBeaconSegment;
    private double atsLastBeaconDistance;
    private boolean atsLastBeaconValid;
    private boolean atsPPatternActive;
    private double atsPPatternDistanceM;
    private double atsPPatternTargetSpeedKmh;
    private int atsPPatternSource;
    private double atsPSpeedFilteredKmh;
    private int atsPServiceOverspeedTicks;
    private int atsPEmergencyOverspeedTicks;
    private int atsPReleaseTicks;
    private int atsPEmergencyReleaseTicks;
    private boolean atsPWarningActive;

    public TrainAtsState(TrainEntity train) {
        this.train = train;
    }

    private boolean isClientSide() {
        return train.level() != null && train.level().isClientSide;
    }

    public void acknowledge() {
        TrainAtsSystem.acknowledgeAts(train);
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

    public double getAtsPEmergencyPatternSpeedKmh() {
        return train.data().get(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed);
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

    public int getAtsOverspeedTicks() {
        return atsOverspeedTicks;
    }

    public void setAtsOverspeedTicks(int ticks) {
        atsOverspeedTicks = ticks;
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

    public boolean isAtsResetRequestedFlag() {
        return atsResetRequested;
    }

    public void setAtsResetRequestedFlag(boolean resetRequested) {
        atsResetRequested = resetRequested;
    }

    public int getAtsAckTicksValue() {
        return atsAckTicks;
    }

    public void setAtsAckTicksValue(int ticks) {
        atsAckTicks = ticks;
    }

    public RailSegment getAtsPrevSegment() {
        return atsPrevSegment;
    }

    public void setAtsPrevSegment(RailSegment railSegment) {
        atsPrevSegment = railSegment;
    }

    public double getAtsPrevRawDistance() {
        return atsPrevRawDistance;
    }

    public void setAtsPrevRawDistance(double distance) {
        atsPrevRawDistance = distance;
    }

    public double getAtsPrevNormDistance() {
        return atsPrevNormDistance;
    }

    public void setAtsPrevNormDistance(double distance) {
        atsPrevNormDistance = distance;
    }

    public boolean isAtsPrevValid() {
        return atsPrevValid;
    }

    public void setAtsPrevValid(boolean valid) {
        atsPrevValid = valid;
    }

    public RailSegment getAtsLastBeaconSegment() {
        return atsLastBeaconSegment;
    }

    public void setAtsLastBeaconSegment(RailSegment railSegment) {
        atsLastBeaconSegment = railSegment;
    }

    public double getAtsLastBeaconDistance() {
        return atsLastBeaconDistance;
    }

    public void setAtsLastBeaconDistance(double distance) {
        atsLastBeaconDistance = distance;
    }

    public boolean isAtsLastBeaconValid() {
        return atsLastBeaconValid;
    }

    public void setAtsLastBeaconValid(boolean valid) {
        atsLastBeaconValid = valid;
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

    public double getAtsPSpeedFilteredKmh() {
        return atsPSpeedFilteredKmh;
    }

    public void setAtsPSpeedFilteredKmh(double speedKmh) {
        atsPSpeedFilteredKmh = speedKmh;
    }

    public int getAtsPServiceOverspeedTicks() {
        return atsPServiceOverspeedTicks;
    }

    public void setAtsPServiceOverspeedTicks(int ticks) {
        atsPServiceOverspeedTicks = ticks;
    }

    public int getAtsPEmergencyOverspeedTicks() {
        return atsPEmergencyOverspeedTicks;
    }

    public void setAtsPEmergencyOverspeedTicks(int ticks) {
        atsPEmergencyOverspeedTicks = ticks;
    }

    public int getAtsPReleaseTicks() {
        return atsPReleaseTicks;
    }

    public void setAtsPReleaseTicks(int ticks) {
        atsPReleaseTicks = ticks;
    }

    public int getAtsPEmergencyReleaseTicks() {
        return atsPEmergencyReleaseTicks;
    }

    public void setAtsPEmergencyReleaseTicks(int ticks) {
        atsPEmergencyReleaseTicks = ticks;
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

    public double getAtsAcknowledgeRemainingSec() {
        int ticks = isClientSide() ? train.data().get(TrainEntityDataKeys.dataAtsAckTicks) : atsAckTicks;
        return Math.max(0, ticks) / 20.0;
    }
}
