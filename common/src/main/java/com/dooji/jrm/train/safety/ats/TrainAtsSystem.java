package com.dooji.jrm.train.safety.ats;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.entity.TrainSafetyState;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import net.minecraft.core.BlockPos;
import java.util.List;

public class TrainAtsSystem {
    private static final double atsEmergencyResetStopSpeedKmh = 0.5;

    public static void updateSpeedLimitAndAts(TrainEntity train, TrainBogieEntity front) {
        TrainAtsState ats = train.ats();
        int limit = 0;
        if (front != null) {
            limit = front.getSpeedLimit();
        }

        ats.setCurrentSpeedLimit(Math.max(0, limit));
        train.data().set(TrainEntityDataKeys.dataSpeedLimit, ats.getCurrentSpeedLimitValue());
        if (ScenarioTrainDriverController.isDriverEnabled(train)) {
            resetAtsState(train);
            return;
        }

        TrainAtsType atsType = train.getDefinition().atsType();
        switch (atsType) {
            case ATS_S -> updateAtsS(train, front);
            case ATS_P -> updateAtsP(train, front);
            default -> resetAtsState(train);
        }
    }

    public static void resetAtsState(TrainEntity train) {
        TrainAtsState ats = train.ats();
        ats.setAtsStateValue(TrainEntity.atsStateNone);
        ats.setAtsOverspeedTicks(0);
        setAtsEmergencyActive(train, false);
        ats.setAtsServiceBrakeActiveFlag(false);
        ats.setAtsAcknowledgedFlag(false);
        ats.setAtsResetRequestedFlag(false);
        ats.setAtsAckTicksValue(0);
        ats.setAtsPrevValid(false);
        ats.setAtsLastBeaconValid(false);
        ats.setAtsPPatternActiveFlag(false);
        ats.setAtsPPatternDistanceMValue(0.0);
        ats.setAtsPPatternTargetSpeedKmhValue(0.0);
        ats.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
        ats.setAtsPSpeedFilteredKmh(0.0);
        ats.setAtsPServiceOverspeedTicks(0);
        ats.setAtsPEmergencyOverspeedTicks(0);
        ats.setAtsPReleaseTicks(0);
        ats.setAtsPEmergencyReleaseTicks(0);
        ats.setAtsPWarningActiveFlag(false);
        syncAtsState(train);
        syncAtsPDebug(train, 0.0, 0.0);
    }

    public static void syncAtsState(TrainEntity train) {
        TrainAtsState ats = train.ats();
        if (ats.getAtsAckTicksValue() < 0) {
            ats.setAtsAckTicksValue(0);
        }

        train.data().set(TrainEntityDataKeys.dataAtsState, (byte) ats.getAtsStateValue());
        train.data().set(TrainEntityDataKeys.dataAtsAckTicks, ats.getAtsAckTicksValue());
    }

    public static void syncAtsPDebug(TrainEntity train, double servicePatternKmh, double emergencyPatternKmh) {
        TrainAtsState ats = train.ats();
        float targetSpeed = ats.isAtsPPatternActiveFlag() ? (float) ats.getAtsPPatternTargetSpeedKmhValue() : 0.0f;
        float distanceM = ats.isAtsPPatternActiveFlag() ? (float) ats.getAtsPPatternDistanceMValue() : 0.0f;
        float servicePattern = ats.isAtsPPatternActiveFlag() && Double.isFinite(servicePatternKmh) ? (float) servicePatternKmh : 0.0f;
        float emergencyPattern = ats.isAtsPPatternActiveFlag() && Double.isFinite(emergencyPatternKmh) ? (float) emergencyPatternKmh : 0.0f;
        byte source = (byte) (ats.isAtsPPatternActiveFlag() ? ats.getAtsPPatternSourceValue() : TrainEntity.atsPSourceNone);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternTargetSpeed, targetSpeed);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternDistance, distanceM);
        train.data().set(TrainEntityDataKeys.dataAtsPServicePatternSpeed, servicePattern);
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed, emergencyPattern);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternSource, source);
        train.data().set(TrainEntityDataKeys.dataAtsPServiceActive, ats.isAtsServiceBrakeActiveFlag());
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyActive, ats.isAtsEmergencyActiveFlag());
    }

    public static void updateAtsP(TrainEntity train, TrainBogieEntity front) {
        TrainAtsState ats = train.ats();
        TrainControlState control = train.control();
        boolean prevServiceBrakeActive = ats.isAtsServiceBrakeActiveFlag();
        ats.setAtsServiceBrakeActiveFlag(false);
        if (front == null) {
            resetAtsState(train);
            return;
        }

        RailAnchor railAnchor = front.getAnchor();
        if (railAnchor == null) {
            resetAtsState(train);
            return;
        }

        TrainAtsPConfig config = train.getDefinition().atsPConfig();
        boolean prevPatternActive = ats.isAtsPPatternActiveFlag();
        double prevPatternTargetSpeedKmh = ats.getAtsPPatternTargetSpeedKmhValue();
        double prevPatternDistanceM = ats.getAtsPPatternDistanceMValue();
        int prevPatternSource = ats.getAtsPPatternSourceValue();

        double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
        if (config.speedFilterTauS() > 1.0e-6) {
            double tickDeltaTimeSeconds = 1.0 / 20.0;
            double filterAlpha = tickDeltaTimeSeconds / (config.speedFilterTauS() + tickDeltaTimeSeconds);

            if (!Double.isFinite(ats.getAtsPSpeedFilteredKmh()) || ats.getAtsPSpeedFilteredKmh() <= 0.0) {
                ats.setAtsPSpeedFilteredKmh(speedAbsKmh);
            } else {
                ats.setAtsPSpeedFilteredKmh(ats.getAtsPSpeedFilteredKmh() + (speedAbsKmh - ats.getAtsPSpeedFilteredKmh()) * filterAlpha);
            }

            speedAbsKmh = ats.getAtsPSpeedFilteredKmh();
        } else {
            ats.setAtsPSpeedFilteredKmh(speedAbsKmh);
        }

        BeaconTrackState beaconTrackState = updateBeaconTrackState(train, railAnchor);
        RailSegment railSegment = beaconTrackState.railSegment();
        boolean increasingRawDistance = beaconTrackState.increasingRawDistance();

        RailBeaconRegistry.BeaconMarker crossedMarker = beaconTrackState.crossedMarker();
        boolean patternTriggeredByBeacon = false;
        if (crossedMarker != null) {
            if (!(ats.isAtsLastBeaconValid() && sameSegment(railSegment, ats.getAtsLastBeaconSegment()) && Math.abs(crossedMarker.distance() - ats.getAtsLastBeaconDistance()) <= TrainEntity.atsBeaconCrossEps)) {
                ats.setAtsLastBeaconSegment(railSegment);
                ats.setAtsLastBeaconDistance(crossedMarker.distance());
                ats.setAtsLastBeaconValid(true);
                refreshAtsPPatternFromTrack(train, config, railAnchor, increasingRawDistance);
                patternTriggeredByBeacon = true;
            }
        }

        if (ats.isAtsPPatternActiveFlag()) {
            if (ats.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSignal) {
                refreshAtsPPatternFromTrack(train, config, railAnchor, increasingRawDistance);
            } else if (ats.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSpeedLimit) {
                if (ats.getCurrentSpeedLimitValue() > 0) {
                    ats.setAtsPPatternTargetSpeedKmhValue(ats.getCurrentSpeedLimitValue());
                    ats.setAtsPPatternDistanceMValue(0.0);
                } else {
                    ats.setAtsPPatternActiveFlag(false);
                    ats.setAtsPPatternDistanceMValue(0.0);
                    ats.setAtsPPatternTargetSpeedKmhValue(0.0);
                    ats.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
                }
            }
        }

        if (ats.isAtsPPatternActiveFlag() && ats.getAtsPPatternSourceValue() != TrainEntity.atsPSourceSignal) {
            double metersTraveled = Math.abs(train.getSpeed()) * TrainEntity.atsBlockToM;
            ats.setAtsPPatternDistanceMValue(Math.max(0.0, ats.getAtsPPatternDistanceMValue() - metersTraveled));
        }

        boolean patternChanged = prevPatternActive != ats.isAtsPPatternActiveFlag() || prevPatternSource != ats.getAtsPPatternSourceValue() || Math.abs(ats.getAtsPPatternTargetSpeedKmhValue() - prevPatternTargetSpeedKmh) > 0.5 || ats.getAtsPPatternDistanceMValue() > prevPatternDistanceM + 0.5;
        if (patternChanged) {
            ats.setAtsAcknowledgedFlag(false);
            ats.setAtsPServiceOverspeedTicks(0);
            ats.setAtsPEmergencyOverspeedTicks(0);
            ats.setAtsPReleaseTicks(0);
            ats.setAtsPEmergencyReleaseTicks(0);

            if (ats.isAtsPPatternActiveFlag() && patternTriggeredByBeacon && ats.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSignal) {
                ats.setAtsPWarningActiveFlag(true);
                ats.setAtsAckTicksValue(TrainEntity.atsPAckWindowTicks);
            } else {
                ats.setAtsPWarningActiveFlag(false);
                ats.setAtsAckTicksValue(0);
            }
        }

        double servicePatternKmh = Double.POSITIVE_INFINITY;
        double emergencyPatternKmh = Double.POSITIVE_INFINITY;
        if (ats.isAtsPPatternActiveFlag()) {
            servicePatternKmh = atsPatternSpeedKmh(ats.getAtsPPatternTargetSpeedKmhValue(), config.serviceDecelKmhPerSec(), ats.getAtsPPatternDistanceMValue(), config.patternMarginM(), config.brakeDelayS(), speedAbsKmh);
            emergencyPatternKmh = atsPatternSpeedKmh(ats.getAtsPPatternTargetSpeedKmhValue(), config.emergencyDecelKmhPerSec(), ats.getAtsPPatternDistanceMValue(), config.patternMarginM(), config.brakeDelayS(), speedAbsKmh);
        }

        int serviceOverspeedTicksNeeded = Math.max(0, (int) Math.ceil(config.serviceOverspeedTimeS() * 20.0));
        int emergencyOverspeedTicksNeeded = Math.max(0, (int) Math.ceil(config.emergencyOverspeedTimeS() * 20.0));
        int serviceToEmergencyTicks = Math.max(0, (int) Math.ceil(config.serviceToEmergencyDelayS() * 20.0));
        int releaseTicksNeeded = Math.max(0, (int) Math.ceil(config.brakeReleaseDelayS() * 20.0));

        boolean stopPointReached = ats.isAtsPPatternActiveFlag() && ats.getAtsPPatternTargetSpeedKmhValue() <= 0.1 && ats.getAtsPPatternDistanceMValue() <= config.stopPointWindowM();
        if (stopPointReached && speedAbsKmh > config.stopPointSpeedKmh()) {
            setAtsEmergencyActive(train, true);
        }

        boolean serviceOverspeed = ats.isAtsPPatternActiveFlag() && speedAbsKmh > servicePatternKmh;
        if (serviceOverspeed) {
            ats.setAtsPServiceOverspeedTicks(ats.getAtsPServiceOverspeedTicks() + 1);
        } else {
            ats.setAtsPServiceOverspeedTicks(0);
        }

        boolean emergencyOverspeed = ats.isAtsPPatternActiveFlag() && speedAbsKmh > emergencyPatternKmh + config.emergencyOverspeedKmh();
        if (emergencyOverspeed) {
            ats.setAtsPEmergencyOverspeedTicks(ats.getAtsPEmergencyOverspeedTicks() + 1);
        } else {
            ats.setAtsPEmergencyOverspeedTicks(0);
        }

        if (!ats.isAtsEmergencyActiveFlag()) {
            ats.setAtsPEmergencyReleaseTicks(0);
            if (emergencyOverspeed && ats.getAtsPEmergencyOverspeedTicks() >= emergencyOverspeedTicksNeeded) {
                setAtsEmergencyActive(train, true);
            } else if (prevServiceBrakeActive && serviceOverspeed && serviceToEmergencyTicks > 0 && ats.getAtsPServiceOverspeedTicks() >= serviceToEmergencyTicks) {
                setAtsEmergencyActive(train, true);
            }
        }

        if (ats.isAtsEmergencyActiveFlag()) {
            ats.setAtsStateValue(TrainEntity.atsStatePEmergency);
            ats.setAtsPEmergencyReleaseTicks(0);
            boolean stopped = speedAbsKmh <= atsEmergencyResetStopSpeedKmh;
            boolean powerOff = control.getThrottleNotch() <= 0;

            if (ats.isAtsResetRequestedFlag() && stopped && powerOff) {
                setAtsEmergencyActive(train, false);
                ats.setAtsResetRequestedFlag(false);
                ats.setAtsPServiceOverspeedTicks(0);
                ats.setAtsPEmergencyOverspeedTicks(0);
                ats.setAtsPReleaseTicks(0);
                ats.setAtsPEmergencyReleaseTicks(0);
                ats.setAtsPWarningActiveFlag(false);
                ats.setAtsAckTicksValue(0);
                ats.setAtsAcknowledgedFlag(false);
            }

            syncAtsState(train);
            syncAtsPDebug(train, servicePatternKmh, emergencyPatternKmh);
            return;
        }

        if (!ats.isAtsPPatternActiveFlag()) {
            ats.setAtsPServiceOverspeedTicks(0);
            ats.setAtsPEmergencyOverspeedTicks(0);
            ats.setAtsPReleaseTicks(0);
            ats.setAtsStateValue(TrainEntity.atsStateNone);
            ats.setAtsPWarningActiveFlag(false);
            ats.setAtsAckTicksValue(0);
            ats.setAtsAcknowledgedFlag(false);
            syncAtsState(train);
            syncAtsPDebug(train, 0.0, 0.0);
            return;
        }

        boolean serviceNeeded = prevServiceBrakeActive;
        if (!serviceNeeded) {
            if (serviceOverspeed && ats.getAtsPServiceOverspeedTicks() >= serviceOverspeedTicksNeeded) {
                serviceNeeded = true;
            }
        } else if (!serviceOverspeed) {
            if (speedAbsKmh <= servicePatternKmh - config.releaseHysteresisKmh()) {
                ats.setAtsPReleaseTicks(ats.getAtsPReleaseTicks() + 1);
                if (releaseTicksNeeded <= 0 || ats.getAtsPReleaseTicks() >= releaseTicksNeeded) {
                    serviceNeeded = false;
                }
            } else {
                ats.setAtsPReleaseTicks(0);
            }
        } else {
            ats.setAtsPReleaseTicks(0);
        }

        ats.setAtsServiceBrakeActiveFlag(serviceNeeded);
        if (ats.isAtsPWarningActiveFlag()) {
            if (!ats.isAtsAcknowledgedFlag() && ats.getAtsAckTicksValue() > 0) {
                ats.setAtsAckTicksValue(ats.getAtsAckTicksValue() - 1);
            }

            if (ats.isAtsAcknowledgedFlag() || ats.getAtsAckTicksValue() <= 0 || ats.isAtsServiceBrakeActiveFlag()) {
                ats.setAtsPWarningActiveFlag(false);
                ats.setAtsAckTicksValue(0);
                ats.setAtsAcknowledgedFlag(false);
            }
        } else {
            ats.setAtsAckTicksValue(0);
            ats.setAtsAcknowledgedFlag(false);
        }

        boolean warningNeeded = ats.isAtsPWarningActiveFlag();
        if (ats.isAtsServiceBrakeActiveFlag()) {
            ats.setAtsStateValue(TrainEntity.atsStatePService);
        } else if (warningNeeded) {
            ats.setAtsStateValue(TrainEntity.atsStatePWarning);
        } else {
            ats.setAtsStateValue(TrainEntity.atsStateNone);
        }

        syncAtsState(train);
        syncAtsPDebug(train, servicePatternKmh, emergencyPatternKmh);
    }

    public static void updateAtsPOverspeedOnly(TrainEntity train, double speedAbsKmh) {
        TrainAtsState ats = train.ats();
        if (ats.getCurrentSpeedLimitValue() <= 0) {
            resetAtsState(train);
            return;
        }

        double overKmh = speedAbsKmh - ats.getCurrentSpeedLimitValue();
        boolean over = overKmh > TrainEntity.atsSpeedToleranceKmh;
        boolean under = speedAbsKmh <= ats.getCurrentSpeedLimitValue() - TrainEntity.atsReleaseHysteresisKmh;
        if (ats.isAtsAcknowledgedFlag()) {
            if (under) {
                ats.setAtsAcknowledgedFlag(false);
                ats.setAtsOverspeedTicks(0);
            }

            ats.setAtsStateValue(TrainEntity.atsStateNone);
            syncAtsState(train);
            return;
        }
        if (over) {
            ats.setAtsOverspeedTicks(ats.getAtsOverspeedTicks() + 1);
            if (ats.getAtsOverspeedTicks() >= TrainEntity.atsEmergencyDelayTicks) {
                setAtsEmergencyActive(train, true);
                ats.setAtsStateValue(TrainEntity.atsStateEmergency);
                ats.setAtsAcknowledgedFlag(false);
                ats.setAtsResetRequestedFlag(false);
            } else {
                ats.setAtsStateValue(TrainEntity.atsStateWarning);
            }
        } else {
            ats.setAtsOverspeedTicks(0);
            ats.setAtsStateValue(TrainEntity.atsStateNone);
        }

        syncAtsState(train);
    }

    public static double atsPatternSpeedKmh(double targetSpeedKmh, double decelKmhPerSec, double distanceM, double marginM, double brakeDelayS, double currentSpeedKmh) {
        double decelerationMetersPerSecondSquared = Math.max(0.1, decelKmhPerSec) / 3.6;
        double delayDist = (Math.max(0.0, currentSpeedKmh) / 3.6) * Math.max(0.0, brakeDelayS);
        double effectiveDistanceMeters = Math.max(0.0, distanceM - Math.max(0.0, marginM) - delayDist);
        double targetSpeedMetersPerSecond = Math.max(0.0, targetSpeedKmh) / 3.6;
        double patternSpeedMetersPerSecond = Math.sqrt(Math.max(0.0, targetSpeedMetersPerSecond * targetSpeedMetersPerSecond + 2.0 * decelerationMetersPerSecondSquared * effectiveDistanceMeters));
        return patternSpeedMetersPerSecond * 3.6;
    }

    private static void refreshAtsPPatternFromTrack(TrainEntity train, TrainAtsPConfig config, RailAnchor railAnchor, boolean increasingRawDistance) {
        TrainAtsState ats = train.ats();
        RailSignalRegistry.SignalDistance signalDistance = RailSignalRegistry.get(train.level()).findNextSignalDistance(train.level(), railAnchor, increasingRawDistance);
        if (signalDistance == null || signalDistance.aspect() == SignalAspect.GREEN) {
            if (ats.getCurrentSpeedLimitValue() > 0) {
                ats.setAtsPPatternTargetSpeedKmhValue(ats.getCurrentSpeedLimitValue());
                ats.setAtsPPatternDistanceMValue(0.0);
                ats.setAtsPPatternActiveFlag(true);
                ats.setAtsPPatternSourceValue(TrainEntity.atsPSourceSpeedLimit);
            } else {
                ats.setAtsPPatternActiveFlag(false);
                ats.setAtsPPatternDistanceMValue(0.0);
                ats.setAtsPPatternTargetSpeedKmhValue(0.0);
                ats.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
            }

            return;
        }

        ats.setAtsPPatternTargetSpeedKmhValue(signalDistance.aspect() == SignalAspect.RED ? 0.0 : config.approachSpeedKmh());
        if (ats.getCurrentSpeedLimitValue() > 0) {
            ats.setAtsPPatternTargetSpeedKmhValue(Math.min(ats.getAtsPPatternTargetSpeedKmhValue(), ats.getCurrentSpeedLimitValue()));
        }

        ats.setAtsPPatternDistanceMValue(Math.max(0.0, signalDistance.distanceMeters()));
        ats.setAtsPPatternActiveFlag(true);
        ats.setAtsPPatternSourceValue(TrainEntity.atsPSourceSignal);
    }

    public static void updateAtsS(TrainEntity train, TrainBogieEntity front) {
        TrainAtsState ats = train.ats();
        ats.setAtsServiceBrakeActiveFlag(false);
        if (ats.isAtsEmergencyActiveFlag()) {
            ats.setAtsStateValue(TrainEntity.atsStateEmergency);
            double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
            if (ats.isAtsResetRequestedFlag() && speedAbsKmh <= 0.01) {
                setAtsEmergencyActive(train, false);
                ats.setAtsResetRequestedFlag(false);
                ats.setAtsOverspeedTicks(0);
                ats.setAtsStateValue(TrainEntity.atsStateNone);
            }

            syncAtsState(train);
            return;
        }
        
        if (ats.getAtsStateValue() == TrainEntity.atsStateWarning) {
            if (ats.getAtsAckTicksValue() > 0) {
                ats.setAtsAckTicksValue(ats.getAtsAckTicksValue() - 1);
            }

            if (ats.getAtsAckTicksValue() <= 0) {
                setAtsEmergencyActive(train, true);
                ats.setAtsStateValue(TrainEntity.atsStateEmergency);
                ats.setAtsAcknowledgedFlag(false);
                ats.setAtsResetRequestedFlag(false);
            }

            syncAtsState(train);
            return;
        }

        ats.setAtsAckTicksValue(0);
        if (front == null) {
            clearAtsSNoAnchorState(train);
            return;
        }

        RailAnchor railAnchor = front.getAnchor();
        if (railAnchor == null) {
            clearAtsSNoAnchorState(train);
            return;
        }

        BeaconTrackState beaconTrackState = updateBeaconTrackState(train, railAnchor);
        RailSegment railSegment = beaconTrackState.railSegment();
        boolean increasingRawDistance = beaconTrackState.increasingRawDistance();
        RailBeaconRegistry.BeaconMarker crossedMarker = beaconTrackState.crossedMarker();
        if (crossedMarker == null) {
            syncAtsState(train);
            return;
        }

        if (ats.isAtsLastBeaconValid() && sameSegment(railSegment, ats.getAtsLastBeaconSegment()) && Math.abs(crossedMarker.distance() - ats.getAtsLastBeaconDistance()) <= TrainEntity.atsBeaconCrossEps) {
            syncAtsState(train);
            return;
        }

        ats.setAtsLastBeaconSegment(railSegment);
        ats.setAtsLastBeaconDistance(crossedMarker.distance());
        ats.setAtsLastBeaconValid(true);
        BlockPos nextSignal = RailSignalRegistry.get(train.level()).findNextSignalPos(train.level(), railAnchor, increasingRawDistance);
        if (nextSignal == null) {
            syncAtsState(train);
            return;
        }

        SignalAspect aspect = RailSignalRegistry.get(train.level()).getAspect(train.level(), nextSignal);
        if (aspect == SignalAspect.RED) {
            ats.setAtsStateValue(TrainEntity.atsStateWarning);
            ats.setAtsAckTicksValue(TrainEntity.atsSAckWindowTicks);
            ats.setAtsAcknowledgedFlag(false);
        }

        syncAtsState(train);
    }

    private static boolean sameSegment(RailSegment firstSegment, RailSegment secondSegment) {
        if (firstSegment == null || secondSegment == null) {
            return false;
        }

        return firstSegment.startPos().equals(secondSegment.startPos()) && firstSegment.endPos().equals(secondSegment.endPos());
    }

    private static void clearAtsSNoAnchorState(TrainEntity train) {
        TrainAtsState ats = train.ats();
        ats.setAtsPrevValid(false);
        ats.setAtsLastBeaconValid(false);
        ats.setAtsStateValue(TrainEntity.atsStateNone);
        ats.setAtsAckTicksValue(0);
        ats.setAtsAcknowledgedFlag(false);
        syncAtsState(train);
    }

    private static BeaconTrackState updateBeaconTrackState(TrainEntity train, RailAnchor railAnchor) {
        TrainAtsState ats = train.ats();
        TrainControlState control = train.control();
        RailSegment railSegment = railAnchor.railSegment();
        double rawDistance = railAnchor.distanceAlong();
        double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, rawDistance);
        if (ats.isAtsLastBeaconValid() && sameSegment(railSegment, ats.getAtsLastBeaconSegment())) {
            if (Math.abs(normalizedDistance - ats.getAtsLastBeaconDistance()) > TrainEntity.atsBeaconClearEps) {
                ats.setAtsLastBeaconValid(false);
            }
        }

        boolean sameSegmentAsPrevious = ats.isAtsPrevValid() && sameSegment(railSegment, ats.getAtsPrevSegment());
        boolean moved = !sameSegmentAsPrevious || Math.abs(rawDistance - ats.getAtsPrevRawDistance()) > 1.0e-4;
        RailBeaconRegistry.BeaconMarker crossedMarker = moved ? findCrossedBeaconMarker(train, railSegment, normalizedDistance, sameSegmentAsPrevious) : null;
        boolean increasingRawDistance = control.getDriveSign() >= 0;
        if (sameSegmentAsPrevious && moved) {
            increasingRawDistance = rawDistance >= ats.getAtsPrevRawDistance();
        }

        ats.setAtsPrevSegment(railSegment);
        ats.setAtsPrevRawDistance(rawDistance);
        ats.setAtsPrevNormDistance(normalizedDistance);
        ats.setAtsPrevValid(true);
        return new BeaconTrackState(railSegment, increasingRawDistance, crossedMarker);
    }

    private static RailBeaconRegistry.BeaconMarker findCrossedBeaconMarker(TrainEntity train, RailSegment railSegment, double normalizedDistance, boolean sameSegmentAsPrevious) {
        TrainAtsState ats = train.ats();
        List<RailBeaconRegistry.BeaconMarker> markers = RailBeaconRegistry.get(train.level()).getMarkersOnSegment(railSegment);
        if (markers.isEmpty()) {
            return null;
        }

        if (!sameSegmentAsPrevious) {
            for (RailBeaconRegistry.BeaconMarker marker : markers) {
                if (Math.abs(marker.distance() - normalizedDistance) <= TrainEntity.atsBeaconCrossEps) {
                    return marker;
                }
            }

            return null;
        }

        double minDistance = Math.min(normalizedDistance, ats.getAtsPrevNormDistance());
        double maxDistance = Math.max(normalizedDistance, ats.getAtsPrevNormDistance());
        RailBeaconRegistry.BeaconMarker crossedMarker = null;
        for (RailBeaconRegistry.BeaconMarker marker : markers) {
            double markerDistance = marker.distance();
            if (markerDistance + TrainEntity.atsBeaconCrossEps < minDistance || markerDistance - TrainEntity.atsBeaconCrossEps > maxDistance) {
                continue;
            }

            if (crossedMarker == null || Math.abs(markerDistance - normalizedDistance) < Math.abs(crossedMarker.distance() - normalizedDistance)) {
                crossedMarker = marker;
            }
        }

        return crossedMarker;
    }

    public static void acknowledgeAts(TrainEntity train) {
        TrainAtsState ats = train.ats();
        double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
        TrainAtsType atsType = train.getDefinition().atsType();
        if (atsType == TrainAtsType.ATS_S) {
            if (ats.getAtsStateValue() == TrainEntity.atsStateWarning) {
                ats.setAtsAckTicksValue(0);
                ats.setAtsAcknowledgedFlag(false);
                ats.setAtsStateValue(TrainEntity.atsStateNone);
            } else if (ats.getAtsStateValue() == TrainEntity.atsStateEmergency) {
                if (speedAbsKmh <= 0.2) {
                    setAtsEmergencyActive(train, false);
                    ats.setAtsOverspeedTicks(0);
                    ats.setAtsStateValue(TrainEntity.atsStateNone);
                    ats.setAtsResetRequestedFlag(false);
                } else {
                    ats.setAtsResetRequestedFlag(true);
                }
            }
        } else {
            if (ats.getAtsStateValue() == TrainEntity.atsStatePWarning || ats.getAtsStateValue() == TrainEntity.atsStateWarning) {
                ats.setAtsAcknowledgedFlag(true);
                ats.setAtsAckTicksValue(0);
            } else if (ats.getAtsStateValue() == TrainEntity.atsStatePEmergency || ats.getAtsStateValue() == TrainEntity.atsStateEmergency) {
                ats.setAtsResetRequestedFlag(true);
            }
        }

        syncAtsState(train);
    }

    private static void setAtsEmergencyActive(TrainEntity train, boolean active) {
        TrainAtsState ats = train.ats();
        ats.setAtsEmergencyActiveFlag(active);
        if (active) {
            train.safety().requestEmergencyBrake(TrainSafetyState.EmergencyBrakeSource.ATS);
        } else {
            train.safety().releaseEmergencyBrake(TrainSafetyState.EmergencyBrakeSource.ATS);
        }
    }

    private record BeaconTrackState(RailSegment railSegment, boolean increasingRawDistance, RailBeaconRegistry.BeaconMarker crossedMarker) {}
}
