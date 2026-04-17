package com.dooji.jrm.train.safety.ats;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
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
        int limit = 0;
        if (front != null) {
            limit = front.getSpeedLimit();
        }

        train.setCurrentSpeedLimit(Math.max(0, limit));
        train.data().set(TrainEntityDataKeys.dataSpeedLimit, train.getCurrentSpeedLimitValue());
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
        train.setAtsStateValue(TrainEntity.atsStateNone);
        train.setAtsOverspeedTicks(0);
        train.setAtsEmergencyActiveFlag(false);
        train.setAtsServiceBrakeActiveFlag(false);
        train.setAtsAcknowledgedFlag(false);
        train.setAtsResetRequestedFlag(false);
        train.setAtsAckTicksValue(0);
        train.setAtsPrevValid(false);
        train.setAtsLastBeaconValid(false);
        train.setAtsPPatternActiveFlag(false);
        train.setAtsPPatternDistanceMValue(0.0);
        train.setAtsPPatternTargetSpeedKmhValue(0.0);
        train.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
        train.setAtsPSpeedFilteredKmh(0.0);
        train.setAtsPServiceOverspeedTicks(0);
        train.setAtsPEmergencyOverspeedTicks(0);
        train.setAtsPReleaseTicks(0);
        train.setAtsPEmergencyReleaseTicks(0);
        train.setAtsPWarningActiveFlag(false);
        syncAtsState(train);
        syncAtsPDebug(train, 0.0, 0.0);
    }

    public static void syncAtsState(TrainEntity train) {
        if (train.getAtsAckTicksValue() < 0) {
            train.setAtsAckTicksValue(0);
        }

        train.data().set(TrainEntityDataKeys.dataAtsState, (byte) train.getAtsStateValue());
        train.data().set(TrainEntityDataKeys.dataAtsAckTicks, train.getAtsAckTicksValue());
    }

    public static void syncAtsPDebug(TrainEntity train, double servicePatternKmh, double emergencyPatternKmh) {
        float targetSpeed = train.isAtsPPatternActiveFlag() ? (float) train.getAtsPPatternTargetSpeedKmhValue() : 0.0f;
        float distanceM = train.isAtsPPatternActiveFlag() ? (float) train.getAtsPPatternDistanceMValue() : 0.0f;
        float servicePattern = train.isAtsPPatternActiveFlag() && Double.isFinite(servicePatternKmh) ? (float) servicePatternKmh : 0.0f;
        float emergencyPattern = train.isAtsPPatternActiveFlag() && Double.isFinite(emergencyPatternKmh) ? (float) emergencyPatternKmh : 0.0f;
        byte source = (byte) (train.isAtsPPatternActiveFlag() ? train.getAtsPPatternSourceValue() : TrainEntity.atsPSourceNone);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternTargetSpeed, targetSpeed);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternDistance, distanceM);
        train.data().set(TrainEntityDataKeys.dataAtsPServicePatternSpeed, servicePattern);
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed, emergencyPattern);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternSource, source);
        train.data().set(TrainEntityDataKeys.dataAtsPServiceActive, train.isAtsServiceBrakeActiveFlag());
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyActive, train.isAtsEmergencyActiveFlag());
    }

    public static void updateAtsP(TrainEntity train, TrainBogieEntity front) {
        boolean prevServiceBrakeActive = train.isAtsServiceBrakeActiveFlag();
        train.setAtsServiceBrakeActiveFlag(false);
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
        boolean prevPatternActive = train.isAtsPPatternActiveFlag();
        double prevPatternTargetSpeedKmh = train.getAtsPPatternTargetSpeedKmhValue();
        double prevPatternDistanceM = train.getAtsPPatternDistanceMValue();
        int prevPatternSource = train.getAtsPPatternSourceValue();

        double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
        if (config.speedFilterTauS() > 1.0e-6) {
            double tickDeltaTimeSeconds = 1.0 / 20.0;
            double filterAlpha = tickDeltaTimeSeconds / (config.speedFilterTauS() + tickDeltaTimeSeconds);

            if (!Double.isFinite(train.getAtsPSpeedFilteredKmh()) || train.getAtsPSpeedFilteredKmh() <= 0.0) {
                train.setAtsPSpeedFilteredKmh(speedAbsKmh);
            } else {
                train.setAtsPSpeedFilteredKmh(train.getAtsPSpeedFilteredKmh() + (speedAbsKmh - train.getAtsPSpeedFilteredKmh()) * filterAlpha);
            }

            speedAbsKmh = train.getAtsPSpeedFilteredKmh();
        } else {
            train.setAtsPSpeedFilteredKmh(speedAbsKmh);
        }

        BeaconTrackState beaconTrackState = updateBeaconTrackState(train, railAnchor);
        RailSegment railSegment = beaconTrackState.railSegment();
        boolean increasingRawDistance = beaconTrackState.increasingRawDistance();

        RailBeaconRegistry.BeaconMarker crossedMarker = beaconTrackState.crossedMarker();
        boolean patternTriggeredByBeacon = false;
        if (crossedMarker != null) {
            if (!(train.isAtsLastBeaconValid() && sameSegment(railSegment, train.getAtsLastBeaconSegment()) && Math.abs(crossedMarker.distance() - train.getAtsLastBeaconDistance()) <= TrainEntity.atsBeaconCrossEps)) {
                train.setAtsLastBeaconSegment(railSegment);
                train.setAtsLastBeaconDistance(crossedMarker.distance());
                train.setAtsLastBeaconValid(true);
                refreshAtsPPatternFromTrack(train, config, railAnchor, increasingRawDistance);
                patternTriggeredByBeacon = true;
            }
        }

        if (train.isAtsPPatternActiveFlag()) {
            if (train.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSignal) {
                refreshAtsPPatternFromTrack(train, config, railAnchor, increasingRawDistance);
            } else if (train.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSpeedLimit) {
                if (train.getCurrentSpeedLimitValue() > 0) {
                    train.setAtsPPatternTargetSpeedKmhValue(train.getCurrentSpeedLimitValue());
                    train.setAtsPPatternDistanceMValue(0.0);
                } else {
                    train.setAtsPPatternActiveFlag(false);
                    train.setAtsPPatternDistanceMValue(0.0);
                    train.setAtsPPatternTargetSpeedKmhValue(0.0);
                    train.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
                }
            }
        }

        if (train.isAtsPPatternActiveFlag() && train.getAtsPPatternSourceValue() != TrainEntity.atsPSourceSignal) {
            double metersTraveled = Math.abs(train.getSpeed()) * TrainEntity.atsBlockToM;
            train.setAtsPPatternDistanceMValue(Math.max(0.0, train.getAtsPPatternDistanceMValue() - metersTraveled));
        }

        boolean patternChanged = prevPatternActive != train.isAtsPPatternActiveFlag() || prevPatternSource != train.getAtsPPatternSourceValue() || Math.abs(train.getAtsPPatternTargetSpeedKmhValue() - prevPatternTargetSpeedKmh) > 0.5 || train.getAtsPPatternDistanceMValue() > prevPatternDistanceM + 0.5;
        if (patternChanged) {
            train.setAtsAcknowledgedFlag(false);
            train.setAtsPServiceOverspeedTicks(0);
            train.setAtsPEmergencyOverspeedTicks(0);
            train.setAtsPReleaseTicks(0);
            train.setAtsPEmergencyReleaseTicks(0);

            if (train.isAtsPPatternActiveFlag() && patternTriggeredByBeacon && train.getAtsPPatternSourceValue() == TrainEntity.atsPSourceSignal) {
                train.setAtsPWarningActiveFlag(true);
                train.setAtsAckTicksValue(TrainEntity.atsPAckWindowTicks);
            } else {
                train.setAtsPWarningActiveFlag(false);
                train.setAtsAckTicksValue(0);
            }
        }

        double servicePatternKmh = Double.POSITIVE_INFINITY;
        double emergencyPatternKmh = Double.POSITIVE_INFINITY;
        if (train.isAtsPPatternActiveFlag()) {
            servicePatternKmh = atsPatternSpeedKmh(train.getAtsPPatternTargetSpeedKmhValue(), config.serviceDecelKmhPerSec(), train.getAtsPPatternDistanceMValue(), config.patternMarginM(), config.brakeDelayS(), speedAbsKmh);
            emergencyPatternKmh = atsPatternSpeedKmh(train.getAtsPPatternTargetSpeedKmhValue(), config.emergencyDecelKmhPerSec(), train.getAtsPPatternDistanceMValue(), config.patternMarginM(), config.brakeDelayS(), speedAbsKmh);
        }

        int serviceOverspeedTicksNeeded = Math.max(0, (int) Math.ceil(config.serviceOverspeedTimeS() * 20.0));
        int emergencyOverspeedTicksNeeded = Math.max(0, (int) Math.ceil(config.emergencyOverspeedTimeS() * 20.0));
        int serviceToEmergencyTicks = Math.max(0, (int) Math.ceil(config.serviceToEmergencyDelayS() * 20.0));
        int releaseTicksNeeded = Math.max(0, (int) Math.ceil(config.brakeReleaseDelayS() * 20.0));

        boolean stopPointReached = train.isAtsPPatternActiveFlag() && train.getAtsPPatternTargetSpeedKmhValue() <= 0.1 && train.getAtsPPatternDistanceMValue() <= config.stopPointWindowM();
        if (stopPointReached && speedAbsKmh > config.stopPointSpeedKmh()) {
            train.setAtsEmergencyActiveFlag(true);
        }

        boolean serviceOverspeed = train.isAtsPPatternActiveFlag() && speedAbsKmh > servicePatternKmh;
        if (serviceOverspeed) {
            train.setAtsPServiceOverspeedTicks(train.getAtsPServiceOverspeedTicks() + 1);
        } else {
            train.setAtsPServiceOverspeedTicks(0);
        }

        boolean emergencyOverspeed = train.isAtsPPatternActiveFlag() && speedAbsKmh > emergencyPatternKmh + config.emergencyOverspeedKmh();
        if (emergencyOverspeed) {
            train.setAtsPEmergencyOverspeedTicks(train.getAtsPEmergencyOverspeedTicks() + 1);
        } else {
            train.setAtsPEmergencyOverspeedTicks(0);
        }

        if (!train.isAtsEmergencyActiveFlag()) {
            train.setAtsPEmergencyReleaseTicks(0);
            if (emergencyOverspeed && train.getAtsPEmergencyOverspeedTicks() >= emergencyOverspeedTicksNeeded) {
                train.setAtsEmergencyActiveFlag(true);
            } else if (prevServiceBrakeActive && serviceOverspeed && serviceToEmergencyTicks > 0 && train.getAtsPServiceOverspeedTicks() >= serviceToEmergencyTicks) {
                train.setAtsEmergencyActiveFlag(true);
            }
        }

        if (train.isAtsEmergencyActiveFlag()) {
            train.setAtsStateValue(TrainEntity.atsStatePEmergency);
            train.setAtsPEmergencyReleaseTicks(0);
            boolean stopped = speedAbsKmh <= atsEmergencyResetStopSpeedKmh;
            boolean powerOff = train.getThrottleNotch() <= 0;

            if (train.isAtsResetRequestedFlag() && stopped && powerOff) {
                train.setAtsEmergencyActiveFlag(false);
                train.setAtsResetRequestedFlag(false);
                train.setAtsPServiceOverspeedTicks(0);
                train.setAtsPEmergencyOverspeedTicks(0);
                train.setAtsPReleaseTicks(0);
                train.setAtsPEmergencyReleaseTicks(0);
                train.setAtsPWarningActiveFlag(false);
                train.setAtsAckTicksValue(0);
                train.setAtsAcknowledgedFlag(false);
            }

            syncAtsState(train);
            syncAtsPDebug(train, servicePatternKmh, emergencyPatternKmh);
            return;
        }

        if (!train.isAtsPPatternActiveFlag()) {
            train.setAtsPServiceOverspeedTicks(0);
            train.setAtsPEmergencyOverspeedTicks(0);
            train.setAtsPReleaseTicks(0);
            train.setAtsStateValue(TrainEntity.atsStateNone);
            train.setAtsPWarningActiveFlag(false);
            train.setAtsAckTicksValue(0);
            train.setAtsAcknowledgedFlag(false);
            syncAtsState(train);
            syncAtsPDebug(train, 0.0, 0.0);
            return;
        }

        boolean serviceNeeded = prevServiceBrakeActive;
        if (!serviceNeeded) {
            if (serviceOverspeed && train.getAtsPServiceOverspeedTicks() >= serviceOverspeedTicksNeeded) {
                serviceNeeded = true;
            }
        } else if (!serviceOverspeed) {
            if (speedAbsKmh <= servicePatternKmh - config.releaseHysteresisKmh()) {
                train.setAtsPReleaseTicks(train.getAtsPReleaseTicks() + 1);
                if (releaseTicksNeeded <= 0 || train.getAtsPReleaseTicks() >= releaseTicksNeeded) {
                    serviceNeeded = false;
                }
            } else {
                train.setAtsPReleaseTicks(0);
            }
        } else {
            train.setAtsPReleaseTicks(0);
        }

        train.setAtsServiceBrakeActiveFlag(serviceNeeded);
        if (train.isAtsPWarningActiveFlag()) {
            if (!train.isAtsAcknowledgedFlag() && train.getAtsAckTicksValue() > 0) {
                train.setAtsAckTicksValue(train.getAtsAckTicksValue() - 1);
            }

            if (train.isAtsAcknowledgedFlag() || train.getAtsAckTicksValue() <= 0 || train.isAtsServiceBrakeActiveFlag()) {
                train.setAtsPWarningActiveFlag(false);
                train.setAtsAckTicksValue(0);
                train.setAtsAcknowledgedFlag(false);
            }
        } else {
            train.setAtsAckTicksValue(0);
            train.setAtsAcknowledgedFlag(false);
        }

        boolean warningNeeded = train.isAtsPWarningActiveFlag();
        if (train.isAtsServiceBrakeActiveFlag()) {
            train.setAtsStateValue(TrainEntity.atsStatePService);
        } else if (warningNeeded) {
            train.setAtsStateValue(TrainEntity.atsStatePWarning);
        } else {
            train.setAtsStateValue(TrainEntity.atsStateNone);
        }

        syncAtsState(train);
        syncAtsPDebug(train, servicePatternKmh, emergencyPatternKmh);
    }

    public static void updateAtsPOverspeedOnly(TrainEntity train, double speedAbsKmh) {
        if (train.getCurrentSpeedLimitValue() <= 0) {
            resetAtsState(train);
            return;
        }

        double overKmh = speedAbsKmh - train.getCurrentSpeedLimitValue();
        boolean over = overKmh > TrainEntity.atsSpeedToleranceKmh;
        boolean under = speedAbsKmh <= train.getCurrentSpeedLimitValue() - TrainEntity.atsReleaseHysteresisKmh;
        if (train.isAtsAcknowledgedFlag()) {
            if (under) {
                train.setAtsAcknowledgedFlag(false);
                train.setAtsOverspeedTicks(0);
            }

            train.setAtsStateValue(TrainEntity.atsStateNone);
            syncAtsState(train);
            return;
        }
        if (over) {
            train.setAtsOverspeedTicks(train.getAtsOverspeedTicks() + 1);
            if (train.getAtsOverspeedTicks() >= TrainEntity.atsEmergencyDelayTicks) {
                train.setAtsEmergencyActiveFlag(true);
                train.setAtsStateValue(TrainEntity.atsStateEmergency);
                train.setAtsAcknowledgedFlag(false);
                train.setAtsResetRequestedFlag(false);
            } else {
                train.setAtsStateValue(TrainEntity.atsStateWarning);
            }
        } else {
            train.setAtsOverspeedTicks(0);
            train.setAtsStateValue(TrainEntity.atsStateNone);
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
        RailSignalRegistry.SignalDistance signalDistance = RailSignalRegistry.get(train.level()).findNextSignalDistance(train.level(), railAnchor, increasingRawDistance);
        if (signalDistance == null || signalDistance.aspect() == SignalAspect.GREEN) {
            if (train.getCurrentSpeedLimitValue() > 0) {
                train.setAtsPPatternTargetSpeedKmhValue(train.getCurrentSpeedLimitValue());
                train.setAtsPPatternDistanceMValue(0.0);
                train.setAtsPPatternActiveFlag(true);
                train.setAtsPPatternSourceValue(TrainEntity.atsPSourceSpeedLimit);
            } else {
                train.setAtsPPatternActiveFlag(false);
                train.setAtsPPatternDistanceMValue(0.0);
                train.setAtsPPatternTargetSpeedKmhValue(0.0);
                train.setAtsPPatternSourceValue(TrainEntity.atsPSourceNone);
            }

            return;
        }

        train.setAtsPPatternTargetSpeedKmhValue(signalDistance.aspect() == SignalAspect.RED ? 0.0 : config.approachSpeedKmh());
        if (train.getCurrentSpeedLimitValue() > 0) {
            train.setAtsPPatternTargetSpeedKmhValue(Math.min(train.getAtsPPatternTargetSpeedKmhValue(), train.getCurrentSpeedLimitValue()));
        }

        train.setAtsPPatternDistanceMValue(Math.max(0.0, signalDistance.distanceMeters()));
        train.setAtsPPatternActiveFlag(true);
        train.setAtsPPatternSourceValue(TrainEntity.atsPSourceSignal);
    }

    public static void updateAtsS(TrainEntity train, TrainBogieEntity front) {
        train.setAtsServiceBrakeActiveFlag(false);
        if (train.isAtsEmergencyActiveFlag()) {
            train.setAtsStateValue(TrainEntity.atsStateEmergency);
            double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
            if (train.isAtsResetRequestedFlag() && speedAbsKmh <= 0.01) {
                train.setAtsEmergencyActiveFlag(false);
                train.setAtsResetRequestedFlag(false);
                train.setAtsOverspeedTicks(0);
                train.setAtsStateValue(TrainEntity.atsStateNone);
            }

            syncAtsState(train);
            return;
        }
        
        if (train.getAtsStateValue() == TrainEntity.atsStateWarning) {
            if (train.getAtsAckTicksValue() > 0) {
                train.setAtsAckTicksValue(train.getAtsAckTicksValue() - 1);
            }

            if (train.getAtsAckTicksValue() <= 0) {
                train.setAtsEmergencyActiveFlag(true);
                train.setAtsStateValue(TrainEntity.atsStateEmergency);
                train.setAtsAcknowledgedFlag(false);
                train.setAtsResetRequestedFlag(false);
            }

            syncAtsState(train);
            return;
        }

        train.setAtsAckTicksValue(0);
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

        if (train.isAtsLastBeaconValid() && sameSegment(railSegment, train.getAtsLastBeaconSegment()) && Math.abs(crossedMarker.distance() - train.getAtsLastBeaconDistance()) <= TrainEntity.atsBeaconCrossEps) {
            syncAtsState(train);
            return;
        }

        train.setAtsLastBeaconSegment(railSegment);
        train.setAtsLastBeaconDistance(crossedMarker.distance());
        train.setAtsLastBeaconValid(true);
        BlockPos nextSignal = RailSignalRegistry.get(train.level()).findNextSignalPos(train.level(), railAnchor, increasingRawDistance);
        if (nextSignal == null) {
            syncAtsState(train);
            return;
        }

        SignalAspect aspect = RailSignalRegistry.get(train.level()).getAspect(train.level(), nextSignal);
        if (aspect == SignalAspect.RED) {
            train.setAtsStateValue(TrainEntity.atsStateWarning);
            train.setAtsAckTicksValue(TrainEntity.atsSAckWindowTicks);
            train.setAtsAcknowledgedFlag(false);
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
        train.setAtsPrevValid(false);
        train.setAtsLastBeaconValid(false);
        train.setAtsStateValue(TrainEntity.atsStateNone);
        train.setAtsAckTicksValue(0);
        train.setAtsAcknowledgedFlag(false);
        syncAtsState(train);
    }

    private static BeaconTrackState updateBeaconTrackState(TrainEntity train, RailAnchor railAnchor) {
        RailSegment railSegment = railAnchor.railSegment();
        double rawDistance = railAnchor.distanceAlong();
        double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, rawDistance);
        if (train.isAtsLastBeaconValid() && sameSegment(railSegment, train.getAtsLastBeaconSegment())) {
            if (Math.abs(normalizedDistance - train.getAtsLastBeaconDistance()) > TrainEntity.atsBeaconClearEps) {
                train.setAtsLastBeaconValid(false);
            }
        }

        boolean sameSegmentAsPrevious = train.isAtsPrevValid() && sameSegment(railSegment, train.getAtsPrevSegment());
        boolean moved = !sameSegmentAsPrevious || Math.abs(rawDistance - train.getAtsPrevRawDistance()) > 1.0e-4;
        RailBeaconRegistry.BeaconMarker crossedMarker = moved ? findCrossedBeaconMarker(train, railSegment, normalizedDistance, sameSegmentAsPrevious) : null;
        boolean increasingRawDistance = train.getDriveSign() >= 0;
        if (sameSegmentAsPrevious && moved) {
            increasingRawDistance = rawDistance >= train.getAtsPrevRawDistance();
        }

        train.setAtsPrevSegment(railSegment);
        train.setAtsPrevRawDistance(rawDistance);
        train.setAtsPrevNormDistance(normalizedDistance);
        train.setAtsPrevValid(true);
        return new BeaconTrackState(railSegment, increasingRawDistance, crossedMarker);
    }

    private static RailBeaconRegistry.BeaconMarker findCrossedBeaconMarker(TrainEntity train, RailSegment railSegment, double normalizedDistance, boolean sameSegmentAsPrevious) {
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

        double minDistance = Math.min(normalizedDistance, train.getAtsPrevNormDistance());
        double maxDistance = Math.max(normalizedDistance, train.getAtsPrevNormDistance());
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
        if (train.level().isClientSide) {
            return;
        }

        double speedAbsKmh = Math.abs(train.getSpeed() * 72.0);
        TrainAtsType atsType = train.getDefinition().atsType();
        if (atsType == TrainAtsType.ATS_S) {
            if (train.getAtsStateValue() == TrainEntity.atsStateWarning) {
                train.setAtsAckTicksValue(0);
                train.setAtsAcknowledgedFlag(false);
                train.setAtsStateValue(TrainEntity.atsStateNone);
            } else if (train.getAtsStateValue() == TrainEntity.atsStateEmergency) {
                if (speedAbsKmh <= 0.2) {
                    train.setAtsEmergencyActiveFlag(false);
                    train.setAtsOverspeedTicks(0);
                    train.setAtsStateValue(TrainEntity.atsStateNone);
                    train.setAtsResetRequestedFlag(false);
                } else {
                    train.setAtsResetRequestedFlag(true);
                }
            }
        } else {
            if (train.getAtsStateValue() == TrainEntity.atsStatePWarning || train.getAtsStateValue() == TrainEntity.atsStateWarning) {
                train.setAtsAcknowledgedFlag(true);
                train.setAtsAckTicksValue(0);
            } else if (train.getAtsStateValue() == TrainEntity.atsStatePEmergency || train.getAtsStateValue() == TrainEntity.atsStateEmergency) {
                train.setAtsResetRequestedFlag(true);
            }
        }
        
        syncAtsState(train);
    }

    private record BeaconTrackState(RailSegment railSegment, boolean increasingRawDistance, RailBeaconRegistry.BeaconMarker crossedMarker) {}
}
