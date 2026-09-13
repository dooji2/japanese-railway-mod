package com.dooji.jrm.train.safety.ats;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.entity.TrainSafetyState;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.speed.SpeedLimitMarker;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.List;

public class TrainAtsSystem {
    private static final double atsEmergencyResetStopSpeedKmh = 0.01;
    private static final double atsBeaconRangeM = 1000.0;
    private static final double epsilon = 1.0e-8;

    public static void updateSpeedLimitAndAts(TrainEntity train, TrainBogieEntity front) {
        TrainAtsState ats = train.ats();
        int limit = front != null ? front.getSpeedLimit() : 0;
        ats.setCurrentSpeedLimit(Math.max(0, limit));
        train.data().set(TrainEntityDataKeys.dataSpeedLimit, ats.getCurrentSpeedLimitValue());
        TrainAtsType atsType = train.getDefinition().atsType();
        switch (atsType) {
            case ATS_S -> updateAtsS(train);
            case ATS_P -> updateAtsP(train);
        }
    }

    public static void syncAtsState(TrainEntity train) {
        TrainAtsState ats = train.ats();
        if (ats.getAtsAckTicksValue() < 0) {
            ats.setAtsAckTicksValue(0);
        }

        train.data().set(TrainEntityDataKeys.dataAtsState, (byte) ats.getAtsStateValue());
        train.data().set(TrainEntityDataKeys.dataAtsAckTicks, ats.getAtsAckTicksValue());
    }

    private static void syncAtsPDebug(TrainEntity train, double servicePatternKmh) {
        TrainAtsState ats = train.ats();
        float targetSpeed = ats.isAtsPPatternActiveFlag() ? (float) ats.getAtsPPatternTargetSpeedKmhValue() : 0.0f;
        float distanceM = ats.isAtsPPatternActiveFlag() ? (float) ats.getAtsPPatternDistanceMValue() : 0.0f;
        float servicePattern = ats.isAtsPPatternActiveFlag() && Double.isFinite(servicePatternKmh) ? (float) servicePatternKmh : 0.0f;
        byte source = (byte) (ats.isAtsPPatternActiveFlag() ? ats.getAtsPPatternSourceValue() : TrainEntity.atsPSourceNone);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternTargetSpeed, targetSpeed);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternDistance, distanceM);
        train.data().set(TrainEntityDataKeys.dataAtsPServicePatternSpeed, servicePattern);
        train.data().set(TrainEntityDataKeys.dataAtsPPatternSource, source);
        train.data().set(TrainEntityDataKeys.dataAtsPServiceActive, ats.isAtsServiceBrakeActiveFlag());
        train.data().set(TrainEntityDataKeys.dataAtsPEmergencyActive, ats.isAtsEmergencyActiveFlag());
    }

    private static void updateAtsP(TrainEntity train) {
        TrainAtsState ats = train.ats();
        int driveSign = train.control().getDriveSign();
        if (ats.getAtsPDriveSign() != driveSign) {
            ats.setAtsPSignal(null, Double.NaN);
            ats.setAtsPSpeedLimitKmh(0);
            ats.setAtsPNextSpeedLimit(0, Double.NaN);
            ats.setAtsPReleaseTicks(0);
            ats.setAtsServiceBrakeActiveFlag(false);
            ats.setAtsPDriveSign(driveSign);
        }

        TrainAtsPConfig config = train.getDefinition().atsPConfig();
        double speedKmh = Math.abs(train.getSpeed() * 72.0);
        double signalDistance = ats.getAtsPSignalDistanceM();
        BlockPos signalPos = ats.getAtsPSignalPos();
        boolean stopped = speedKmh <= atsEmergencyResetStopSpeedKmh;
        if (stopped && signalPos != null && signalDistance >= 0.0 && Double.isFinite(signalDistance)
                && train.level() instanceof ServerLevel level && (level.getGameTime() + train.getId()) % 20L == 0L) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(signalPos.getX() >> 4, signalPos.getZ() >> 4);
            if (chunk != null && chunk.getBlockState(signalPos).getBlock() instanceof ObjSignalBlock
                    && RailSignalRegistry.get(level).getAspect(level, signalPos) != SignalAspect.RED) {
                signalDistance = Double.NaN;
                ats.setAtsPSignal(null, signalDistance);
            }
        }

        double nextSpeedLimitDistance = ats.getAtsPNextSpeedLimitDistanceM();
        int speedLimit = ats.getAtsPSpeedLimitKmh();
        int nextSpeedLimit = ats.getAtsPNextSpeedLimitKmh();
        double patternSpeedKmh = speedLimit > 0 ? speedLimit : Double.POSITIVE_INFINITY;
        double patternDistanceM = 0.0;
        double targetSpeedKmh = speedLimit;
        int patternSource = speedLimit > 0 ? TrainEntity.atsPSourceSpeedLimit : TrainEntity.atsPSourceNone;

        if (Double.isFinite(nextSpeedLimitDistance) && nextSpeedLimit > 0) {
            double nextPatternSpeedKmh = atsPatternSpeedKmh(nextSpeedLimit, config.serviceDecelKmhPerSec(), nextSpeedLimitDistance, config.patternMarginM(), config.brakeDelayS(), speedKmh);
            if (nextPatternSpeedKmh < patternSpeedKmh) {
                patternSpeedKmh = nextPatternSpeedKmh;
                patternDistanceM = nextSpeedLimitDistance;
                targetSpeedKmh = nextSpeedLimit;
                patternSource = TrainEntity.atsPSourceSpeedLimit;
            }
        }

        if (Double.isFinite(signalDistance)) {
            double signalPatternSpeedKmh = atsPatternSpeedKmh(0.0, config.serviceDecelKmhPerSec(), signalDistance, config.patternMarginM(), config.brakeDelayS(), speedKmh);
            if (signalPatternSpeedKmh <= patternSpeedKmh) {
                patternSpeedKmh = signalPatternSpeedKmh;
                patternDistanceM = signalDistance;
                targetSpeedKmh = 0.0;
                patternSource = TrainEntity.atsPSourceSignal;
            }
        }

        boolean patternActive = patternSource != TrainEntity.atsPSourceNone;
        ats.setAtsPPatternActiveFlag(patternActive);
        ats.setAtsPPatternDistanceMValue(Math.max(0.0, patternDistanceM));
        ats.setAtsPPatternTargetSpeedKmhValue(targetSpeedKmh);
        ats.setAtsPPatternSourceValue(patternSource);
        ats.setAtsAcknowledgedFlag(false);
        ats.setAtsAckTicksValue(0);

        boolean serviceBrake = ats.isAtsServiceBrakeActiveFlag();
        if (ats.isAtsEmergencyActiveFlag() || !patternActive) {
            serviceBrake = false;
            ats.setAtsPReleaseTicks(0);
        } else if (speedKmh > patternSpeedKmh || (patternSource == TrainEntity.atsPSourceSignal && signalDistance < 0.0)) {
            serviceBrake = true;
            ats.setAtsPReleaseTicks(0);
        } else if (serviceBrake && speedKmh <= Math.max(0.0, patternSpeedKmh - config.releaseHysteresisKmh())) {
            if (patternSource != TrainEntity.atsPSourceSignal || patternSpeedKmh > 0.0) {
                ats.setAtsPReleaseTicks(ats.getAtsPReleaseTicks() + 1);
                serviceBrake = ats.getAtsPReleaseTicks() < Math.ceil(config.brakeReleaseDelayS() * 20.0);
            }
        } else {
            ats.setAtsPReleaseTicks(0);
        }

        boolean warning = patternActive && !ats.isAtsEmergencyActiveFlag() && speedKmh > 0.0
                && speedKmh >= patternSpeedKmh - config.warningSpeedMarginKmh();
        ats.setAtsPWarningActiveFlag(warning);
        ats.setAtsServiceBrakeActiveFlag(serviceBrake);
        if (ats.isAtsEmergencyActiveFlag()) {
            ats.setAtsStateValue(TrainEntity.atsStatePEmergency);
        } else if (serviceBrake) {
            ats.setAtsStateValue(TrainEntity.atsStatePService);
        } else {
            ats.setAtsStateValue(warning ? TrainEntity.atsStatePWarning : TrainEntity.atsStateNone);
        }

        syncAtsState(train);
        syncAtsPDebug(train, patternSpeedKmh);
    }

    private static double atsPatternSpeedKmh(double targetSpeedKmh, double decelKmhPerSec, double distanceM, double marginM, double brakeDelayS, double currentSpeedKmh) {
        double decelerationMetersPerSecondSquared = Math.max(0.1, decelKmhPerSec) / 3.6;
        double delayDist = (Math.max(0.0, currentSpeedKmh) / 3.6) * Math.max(0.0, brakeDelayS);
        double effectiveDistanceMeters = Math.max(0.0, distanceM - Math.max(0.0, marginM) - delayDist);
        double targetSpeedMetersPerSecond = Math.max(0.0, targetSpeedKmh) / 3.6;
        double patternSpeedMetersPerSecond = Math.sqrt(Math.max(0.0, targetSpeedMetersPerSecond * targetSpeedMetersPerSecond + 2.0 * decelerationMetersPerSecondSquared * effectiveDistanceMeters));
        return patternSpeedMetersPerSecond * 3.6;
    }

    private static void updateAtsS(TrainEntity train) {
        TrainAtsState ats = train.ats();
        ats.setAtsServiceBrakeActiveFlag(false);
        if (ats.isAtsEmergencyActiveFlag()) {
            ats.setAtsStateValue(TrainEntity.atsStateEmergency);
        } else if (ats.getAtsStateValue() == TrainEntity.atsStateWarning) {
            ats.setAtsAckTicksValue(Math.max(0, ats.getAtsAckTicksValue() - 1));
            if (ats.getAtsAckTicksValue() == 0) {
                setAtsEmergencyActive(train, true);
                ats.setAtsStateValue(TrainEntity.atsStateEmergency);
                ats.setAtsAcknowledgedFlag(false);
            }
        }

        syncAtsState(train);
    }

    public static void onRailTravel(TrainEntity train, RailSegment railSegment, double fromDistance, double toDistance, boolean enteredSegment, boolean forwardTravel) {
        TrainAtsType atsType = train.getDefinition().atsType();
        if (!forwardTravel) {
            if (atsType == TrainAtsType.ATS_P) {
                advanceAtsPPatterns(train.ats(), -Math.abs(toDistance - fromDistance));
            }

            return;
        }

        List<RailBeaconRegistry.BeaconMarker> markers = RailBeaconRegistry.get(train.level()).getMarkersOnSegment(railSegment);
        if (markers.isEmpty()) {
            if (atsType == TrainAtsType.ATS_P) {
                advanceAtsPPatterns(train.ats(), Math.abs(toDistance - fromDistance));
            }

            return;
        }

        double length = RailTrace.cached(railSegment).length();
        boolean increasingRawDistance = toDistance > fromDistance;
        boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(railSegment, increasingRawDistance);
        boolean flipped = RailSegmentRegistry.isFlipped(railSegment);
        double from = flipped ? length - fromDistance : fromDistance;
        double to = flipped ? length - toDistance : toDistance;
        double previousDistance = from;
        for (int index = 0; index < markers.size(); index++) {
            RailBeaconRegistry.BeaconMarker marker = markers.get(forwardNormalized ? index : markers.size() - index - 1);
            double distance = marker.distance();
            double fromDelta = forwardNormalized ? distance - from : from - distance;
            double toDelta = forwardNormalized ? to - distance : distance - to;
            if ((enteredSegment ? fromDelta < -epsilon : fromDelta <= epsilon) || toDelta < -epsilon) {
                continue;
            }

            if (atsType == TrainAtsType.ATS_P) {
                advanceAtsPPatterns(train.ats(), Math.abs(distance - previousDistance));
            }

            double rawDistance = RailSegmentRegistry.denormalizeDistance(railSegment, distance, length);
            RailAnchor railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), rawDistance);
            passBeacon(train, atsType, marker, railAnchor, increasingRawDistance, forwardNormalized);
            previousDistance = distance;
        }

        if (atsType == TrainAtsType.ATS_P) {
            advanceAtsPPatterns(train.ats(), Math.abs(to - previousDistance));
        }
    }

    private static void advanceAtsPPatterns(TrainAtsState ats, double distanceMeters) {
        if (Double.isFinite(ats.getAtsPSignalDistanceM())) {
            ats.setAtsPSignalDistanceM(ats.getAtsPSignalDistanceM() - distanceMeters);
        }

        if (Double.isFinite(ats.getAtsPNextSpeedLimitDistanceM())) {
            double remaining = ats.getAtsPNextSpeedLimitDistanceM() - distanceMeters;
            if (remaining <= epsilon) {
                ats.setAtsPSpeedLimitKmh(ats.getAtsPNextSpeedLimitKmh());
                ats.setAtsPNextSpeedLimit(0, Double.NaN);
            } else {
                ats.setAtsPNextSpeedLimit(ats.getAtsPNextSpeedLimitKmh(), remaining);
            }
        }
    }

    private static void passBeacon(TrainEntity train, TrainAtsType atsType, RailBeaconRegistry.BeaconMarker marker, RailAnchor railAnchor, boolean increasingRawDistance, boolean forwardNormalized) {
        if (!(train.level() instanceof ServerLevel level)) {
            return;
        }

        BlockPos beaconPos = marker.blockPos();
        LevelChunk chunk = level.getChunkSource().getChunkNow(beaconPos.getX() >> 4, beaconPos.getZ() >> 4);
        if (chunk == null) {
            return;
        }

        Block block = chunk.getBlockState(beaconPos).getBlock();
        TrainAtsState ats = train.ats();
        if (atsType == TrainAtsType.ATS_S) {
            if (block != JRMBlocks.atsSBeacon || ats.isAtsEmergencyActiveFlag() || ats.getAtsStateValue() == TrainEntity.atsStateWarning) {
                return;
            }
        } else {
            if (block != JRMBlocks.atsPBeacon && block != JRMBlocks.atsPStopBeacon) {
                return;
            }

            if (!(level.getBlockEntity(beaconPos) instanceof ObjModelBlockEntity beacon)) {
                return;
            }

            int direction = RailSegmentRegistry.computeSignDirection(railAnchor.railSegment(), railAnchor.distanceAlong(), beacon.getPlacementYaw());
            if ((direction == SpeedLimitMarker.directionForward) != forwardNormalized) {
                return;
            }
        }

        RailSignalRegistry signals = RailSignalRegistry.get(level);
        RailSignalRegistry.SignalPathDistance signal = signals.findNextSignalPathDistance(level, railAnchor, increasingRawDistance, atsBeaconRangeM);
        boolean red = signal != null && signals.getAspect(level, signal.signPos()) == SignalAspect.RED;
        if (block == JRMBlocks.atsSBeacon) {
            if (red) {
                ats.setAtsStateValue(TrainEntity.atsStateWarning);
                ats.setAtsAckTicksValue(TrainEntity.atsSAckWindowTicks);
                ats.setAtsAcknowledgedFlag(false);
                syncAtsState(train);
            }

            return;
        }

        if (block == JRMBlocks.atsPStopBeacon) {
            if (red) {
                setAtsEmergencyActive(train, true);
                ats.setAtsStateValue(TrainEntity.atsStatePEmergency);
                syncAtsState(train);
            }

            return;
        }

        if (signal != null) {
            ats.setAtsPSignal(red ? signal.signPos() : null, red ? signal.distanceMeters() : Double.NaN);
        }

        List<RailSegmentRegistry.SpeedLimitDistance> limits = RailSegmentRegistry.get(level).findUpcomingSpeedLimits(level, railAnchor, increasingRawDistance, 1, atsBeaconRangeM);
        if (!limits.isEmpty()) {
            RailSegmentRegistry.SpeedLimitDistance limit = limits.getFirst();
            if (!Double.isFinite(ats.getAtsPNextSpeedLimitDistanceM()) || limit.distanceMeters() <= ats.getAtsPNextSpeedLimitDistanceM() + epsilon) {
                ats.setAtsPNextSpeedLimit(limit.speedLimit(), limit.distanceMeters());
                advanceAtsPPatterns(ats, 0.0);
            }
        }
    }

    public static void acknowledgeAts(TrainEntity train, boolean fromCab) {
        TrainAtsState ats = train.ats();
        int notch = train.control().getThrottleNotch();
        double speedKmh = Math.abs(train.getSpeed() * 72.0);
        if (ats.isAtsEmergencyActiveFlag()) {
            if (speedKmh <= atsEmergencyResetStopSpeedKmh && notch <= 0) {
                setAtsEmergencyActive(train, false);
                ats.setAtsStateValue(TrainEntity.atsStateNone);
            }
        } else if (train.getDefinition().atsType() == TrainAtsType.ATS_S && ats.getAtsStateValue() == TrainEntity.atsStateWarning && notch < 0) {
            ats.setAtsAckTicksValue(0);
            ats.setAtsAcknowledgedFlag(true);
            ats.setAtsStateValue(TrainEntity.atsStateSAcknowledged);
        } else if (ats.getAtsStateValue() == TrainEntity.atsStateSAcknowledged && speedKmh <= atsEmergencyResetStopSpeedKmh) {
            ats.setAtsAcknowledgedFlag(false);
            ats.setAtsStateValue(TrainEntity.atsStateNone);
        } else if (fromCab && notch < 0 && speedKmh <= atsEmergencyResetStopSpeedKmh
                && train.getDefinition().atsType() == TrainAtsType.ATS_P && ats.getAtsPSignalPos() != null) {
            double signalDistance = ats.getAtsPSignalDistanceM();
            if (Double.isFinite(signalDistance) && signalDistance < 0.0) {
                ats.setAtsPSignal(null, Double.NaN);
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
}
