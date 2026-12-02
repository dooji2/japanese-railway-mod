package com.dooji.jrm.entity;

import com.dooji.jrm.mixin.MinecraftAccessor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

final class TrainBogieClientRailState {
    private static final double connectionToleranceSqr = 1.0e-4;
    private static final double minLerpStepLimit = 1.5;
    private static final double lerpStepLimitMultiplier = 1.5;
    private static final int maxRailPredictionTicks = 3;
    private static final Map<Level, Long> lastRailGameTimeByLevel = new WeakHashMap<>();

    private final TrainBogieEntity bogie;

    private long lastLerpTick = Long.MIN_VALUE;
    private long railStart = Long.MIN_VALUE;
    private long railEnd = Long.MIN_VALUE;
    private RailTrace railTrace;
    private boolean railPredictionAhead;
    private double lerpDistance;
    private RailSegment lastSyncedSegment;
    private float lastSyncedRailDistance;
    private long lastSyncedTargetUpdateTick;
    private long lastPredictionGameTime = Long.MIN_VALUE;
    private int railPredictionTicks;
    private float lastTargetDistance;
    private double lastSyncedDelta = Double.NaN;
    private double lastSyncedStepMagnitude;
    private double lastDistanceStep;
    private float lastAppliedYaw = Float.NaN;
    private Vec3 lastAppliedTangent;

    TrainBogieClientRailState(TrainBogieEntity bogie) {
        this.bogie = bogie;
    }

    static void updateRailGameTime(Level level, long gameTime) {
        lastRailGameTimeByLevel.merge(level, gameTime, Math::max);
    }

    static long clientTickCount() {
        return ((MinecraftAccessor) Minecraft.getInstance()).getClientTickCount();
    }

    boolean wasUpdatedThisTick(long tick) {
        return lastLerpTick == tick;
    }

    void tick() {
        update();
    }

    void update() {
        if (bogie.level() == null) {
            return;
        }

        long tick = clientTickCount();
        if (lastLerpTick == tick) {
            return;
        }

        lastLerpTick = tick;
        float syncedDistance = bogie.syncedRailDistance();
        if (syncedDistance < 0.0f) {
            return;
        }

        long start = bogie.syncedRailStart();
        long end = bogie.syncedRailEnd();
        if (start == 0L && end == 0L) {
            return;
        }

        long gameTime = bogie.syncedRailGameTime();
        long latestGameTime = lastRailGameTimeByLevel.getOrDefault(bogie.level(), gameTime);
        long elapsedTicks = latestGameTime - gameTime;
        boolean sameSyncedEndpoints = lastSyncedSegment != null
                && lastSyncedSegment.startPos().asLong() == start && lastSyncedSegment.endPos().asLong() == end;
        if (!sameSyncedEndpoints || syncedDistance != lastSyncedRailDistance) {
            lastSyncedTargetUpdateTick = latestGameTime;
        }

        if (lastPredictionGameTime != latestGameTime) {
            lastPredictionGameTime = latestGameTime;
            railPredictionTicks = 0;
        } else if (railPredictionTicks <= maxRailPredictionTicks) {
            railPredictionTicks++;
        }

        boolean staleRailTarget = latestGameTime - lastSyncedTargetUpdateTick > maxRailPredictionTicks;
        if (staleRailTarget) {
            railPredictionTicks = maxRailPredictionTicks + 1;
        }

        boolean segmentChanged = railTrace == null || railStart != start || railEnd != end;
        if (!staleRailTarget && tickPredictedRail(segmentChanged, sameSyncedEndpoints, syncedDistance)) {
            lastSyncedRailDistance = syncedDistance;
            return;
        }

        RailTrace syncedTrace = railTrace;
        if (segmentChanged) {
            RailSegment segment = RailSegmentIndex.createSegment(bogie.level(), BlockPos.of(start), BlockPos.of(end));
            if (segment == null) {
                return;
            }

            syncedTrace = RailTrace.cached(segment);
        }

        RailSegment syncedSegment = syncedTrace.railSegment();
        boolean sameSyncedSegment = syncedSegment.equals(lastSyncedSegment);
        if (!sameSyncedSegment) {
            lastSyncedDelta = lastSyncedSegment == null ? Double.NaN
                    : syncedDistance - sharedBoundaryDistance(syncedTrace, RailTrace.cached(lastSyncedSegment));
        } else if (syncedDistance != lastSyncedRailDistance) {
            lastSyncedDelta = syncedDistance - lastSyncedRailDistance;
            double syncedStepMagnitude = Math.abs(lastSyncedDelta);
            if (syncedStepMagnitude > 0.005) {
                lastSyncedStepMagnitude = syncedStepMagnitude;
            }
        }

        lastSyncedRailDistance = syncedDistance;
        lastSyncedSegment = syncedSegment;

        float targetDistance = syncedDistance;
        if (elapsedTicks > 0 && !staleRailTarget && Math.abs(lastSyncedDelta) > 0.005) {
            TrainEntity train = bogie.getTrain();
            double speed = train == null ? 0.0 : Math.abs(train.getSpeed());
            if (speed > 0.005) {
                targetDistance += (float) (Math.copySign(speed, lastSyncedDelta) * Math.min(elapsedTicks, maxRailPredictionTicks));
            }
        }

        boolean sameTarget = sameSyncedSegment && Math.abs(targetDistance - lastTargetDistance) <= 1.0e-6f;
        lastTargetDistance = targetDistance;
        if (sameTarget && !segmentChanged && !staleRailTarget && railPredictionTicks > maxRailPredictionTicks
                && (targetDistance - lerpDistance) * lastDistanceStep < 0.0 && canPredictRailMovement(bogie.getTrain())) {
            return;
        }

        if (segmentChanged) {
            if (railTrace == null) {
                lerpDistance = targetDistance;
                railTrace = syncedTrace;
                railStart = start;
                railEnd = end;
                railPredictionAhead = false;
                applyDistanceSample();
                return;
            }

            if (applySegmentChange(syncedTrace, targetDistance, sameTarget)) {
                return;
            }

            Vec3 physicalPos = bogie.position();
            RailHit hit = syncedTrace.nearest(physicalPos);
            lerpDistance = hit.bestDistanceAlong();
            lastDistanceStep = 0.0;
            lastSyncedDelta = Double.NaN;
            railPredictionAhead = false;

            railTrace = syncedTrace;
            railStart = start;
            railEnd = end;
        }

        double predictedStep = resolvePredictedStep(sameTarget);
        double clientStep = limitLerpStep(Math.abs(predictedStep) > 1.0e-9 ? predictedStep : (targetDistance - lerpDistance) / 3.0);
        lastDistanceStep = advanceRailLocally(clientStep);
        snapDistanceToTarget(start, end, targetDistance);

        applyDistanceSample();
    }

    private boolean tickPredictedRail(boolean segmentChanged, boolean sameSyncedEndpoints, float syncedDistance) {
        if (!railPredictionAhead || !segmentChanged || !sameSyncedEndpoints || (syncedDistance - lastSyncedRailDistance) * lastSyncedDelta < 0.0) {
            railPredictionAhead = false;
            return false;
        }

        TrainEntity train = bogie.getTrain();
        if (!canPredictRailMovement(train)) {
            railPredictionAhead = false;
            return false;
        }

        double clientStep = predictedRailStep(train);
        if (Math.abs(clientStep) <= 1.0e-9) {
            return false;
        }

        if (railPredictionTicks > maxRailPredictionTicks) {
            return true;
        }

        clientStep = limitLerpStep(clientStep);
        lastDistanceStep = advanceRailLocally(clientStep);
        applyDistanceSample();
        return true;
    }

    private double resolvePredictedStep(boolean sameTarget) {
        if (!sameTarget || railPredictionTicks > maxRailPredictionTicks) {
            return 0.0;
        }

        TrainEntity train = bogie.getTrain();
        return canPredictRailMovement(train) ? predictedRailStep(train) : 0.0;
    }

    private void snapDistanceToTarget(long start, long end, float targetDistance) {
        if (!railPredictionAhead
                && railStart == start && railEnd == end
                && Math.abs(lerpDistance - targetDistance) < 0.001) {
            lerpDistance = targetDistance;
        }
    }

    private boolean applySegmentChange(RailTrace nextTrace, double targetDistance, boolean sameTarget) {
        double previousLength = railTrace.length();
        double nextLength = nextTrace.length();
        double previousBoundary = sharedBoundaryDistance(railTrace, nextTrace);
        double nextBoundary = sharedBoundaryDistance(nextTrace, railTrace);
        if (Double.isNaN(previousBoundary) || Double.isNaN(nextBoundary)) {
            return false;
        }

        double previousClientDistance = lerpDistance;
        double previousOffset = previousOffsetFromBoundary(previousClientDistance, previousBoundary, previousLength);
        double targetOffset = nextOffsetFromBoundary(targetDistance, nextBoundary, nextLength);
        double predictedStep = Math.abs(resolvePredictedStep(sameTarget));
        double nextOffset = previousOffset + limitLerpStep(predictedStep > 1.0e-9 ? predictedStep : (targetOffset - previousOffset) / 3.0);
        if (nextOffset < 0.0) {
            lerpDistance = distanceOnPreviousSegment(nextOffset, previousBoundary, previousLength);
            applyDistanceSample();
            lastDistanceStep = lerpDistance - previousClientDistance;
            return true;
        }

        railTrace = nextTrace;
        railStart = nextTrace.railSegment().startPos().asLong();
        railEnd = nextTrace.railSegment().endPos().asLong();
        lerpDistance = nextBoundary;
        railPredictionAhead = false;
        double step = advanceRailLocally(nextBoundary == 0.0 ? nextOffset : -nextOffset);
        lastDistanceStep = Math.copySign(nextOffset - previousOffset, step);
        applyDistanceSample();
        return true;
    }

    private double advanceRailLocally(double distanceStep) {
        if (Math.abs(distanceStep) <= 1.0e-9) {
            return distanceStep;
        }

        RailSegment previousSegment = railTrace.railSegment();
        RailCursor predictionCursor = new RailCursor(bogie.level(), previousSegment, lerpDistance, 1.0);
        predictionCursor.move(distanceStep);
        RailSegment nextSegment = predictionCursor.segment();
        if (nextSegment == null) {
            lerpDistance += distanceStep;
            return distanceStep;
        }

        if (!nextSegment.equals(previousSegment)) {
            railTrace = RailTrace.cached(nextSegment);
            railStart = nextSegment.startPos().asLong();
            railEnd = nextSegment.endPos().asLong();
            railPredictionAhead = railStart != lastSyncedSegment.startPos().asLong() || railEnd != lastSyncedSegment.endPos().asLong();
        }

        lerpDistance = predictionCursor.distanceAlong();
        return distanceStep * predictionCursor.direction();
    }

    private void applyDistanceSample() {
        if (railTrace == null) {
            return;
        }

        RailSegment railSegment = railTrace.railSegment();
        bogie.setClientAnchor(railSegment, lerpDistance);
        RailGeometry.RailSample sample = railTrace.sampleAtDistance(lerpDistance, RailNodeBlockEntity.getSegmentCant(bogie.level(), railSegment));
        Vec3 pos = sample.position();
        Vec3 tangent = sample.tangent();
        if (tangent.lengthSqr() < 1e-9) {
            bogie.setPos(pos.x, pos.y, pos.z);
            return;
        }

        tangent = tangent.normalize();
        if (railStart == bogie.syncedRailStart() && railEnd == bogie.syncedRailEnd()) {
            if (bogie.syncedRailDirection() < 0.0f) {
                tangent = tangent.scale(-1.0);
            }
        } else {
            tangent = orientRenderTangent(tangent);
        }

        bogie.setRailRoll(tangent.dot(sample.tangent()) < 0.0 ? sample.rollRadians() : -sample.rollRadians());
        double tx = Math.abs(tangent.x) < 1e-4 ? 0.0 : tangent.x;
        double tz = Math.abs(tangent.z) < 1e-4 ? 0.0 : tangent.z;
        float rawYaw = (float) (-Math.atan2(tx, tz) * Mth.RAD_TO_DEG);
        float yaw = continuousYaw(rawYaw);
        float pitch = (float) (Math.atan2(tangent.y, Math.hypot(tx, tz)) * Mth.RAD_TO_DEG);

        bogie.setPos(pos.x, pos.y, pos.z);
        bogie.setYRot(yaw);
        bogie.setXRot(pitch);
        lastAppliedYaw = yaw;
        lastAppliedTangent = tangent;
    }

    private Vec3 orientRenderTangent(Vec3 sampledTangent) {
        Vec3 movementTangent = lastAppliedTangent;
        if (movementTangent == null) {
            movementTangent = currentFacingTangent();
        }

        if (movementTangent != null && sampledTangent.dot(movementTangent) < 0.0) {
            return sampledTangent.scale(-1.0);
        }

        return sampledTangent;
    }

    private Vec3 currentFacingTangent() {
        float yawRadians = bogie.getYRot() * Mth.DEG_TO_RAD;
        float pitchRadians = bogie.getXRot() * Mth.DEG_TO_RAD;
        double horizontal = Math.cos(pitchRadians);
        Vec3 tangent = new Vec3(-Math.sin(yawRadians) * horizontal, Math.sin(pitchRadians), Math.cos(yawRadians) * horizontal);
        return tangent.lengthSqr() > 1.0e-9 ? tangent.normalize() : null;
    }

    private float continuousYaw(float rawYaw) {
        float baseYaw = Float.isNaN(lastAppliedYaw) ? bogie.getYRot() : lastAppliedYaw;
        return baseYaw + Mth.wrapDegrees(rawYaw - baseYaw);
    }

    private double limitLerpStep(double desiredStep) {
        double observedStep = Math.max(lastSyncedStepMagnitude, Math.abs(lastDistanceStep));
        double maxStep = Math.max(minLerpStepLimit, observedStep * lerpStepLimitMultiplier);
        return Mth.clamp(desiredStep, -maxStep, maxStep);
    }

    private boolean canPredictRailMovement(TrainEntity train) {
        return train == null ? railPredictionTicks <= maxRailPredictionTicks : Math.abs(train.getSpeed()) > 0.005;
    }

    private double predictedRailStep(TrainEntity train) {
        double stepMagnitude = train == null ? lastSyncedStepMagnitude : Math.abs(train.getSpeed());
        if (stepMagnitude <= 0.005) {
            stepMagnitude = Math.abs(lastDistanceStep);
        }

        if (stepMagnitude <= 0.005) {
            return lastDistanceStep;
        }

        if (!railPredictionAhead && Math.abs(lastSyncedDelta) > 0.005) {
            return Math.copySign(stepMagnitude, lastSyncedDelta);
        }

        if (Math.abs(lastDistanceStep) > 0.005) {
            return Math.copySign(stepMagnitude, lastDistanceStep);
        }

        return lastDistanceStep;
    }

    private static double sharedBoundaryDistance(RailTrace trace, RailTrace otherTrace) {
        Vec3[] points = trace.points();
        Vec3[] otherPoints = otherTrace.points();
        Vec3 otherStart = otherPoints[0];
        Vec3 otherEnd = otherPoints[otherPoints.length - 1];
        Vec3 start = points[0];
        if (Math.min(start.distanceToSqr(otherStart), start.distanceToSqr(otherEnd)) <= connectionToleranceSqr) {
            return 0.0;
        }

        Vec3 end = points[points.length - 1];
        return Math.min(end.distanceToSqr(otherStart), end.distanceToSqr(otherEnd)) <= connectionToleranceSqr ? trace.length() : Double.NaN;
    }

    private static double previousOffsetFromBoundary(double distance, double boundary, double traceLength) {
        return boundary >= traceLength * 0.5 ? distance - boundary : -distance;
    }

    private static double nextOffsetFromBoundary(double distance, double boundary, double traceLength) {
        return boundary <= traceLength * 0.5 ? distance : traceLength - distance;
    }

    private static double distanceOnPreviousSegment(double offset, double boundary, double traceLength) {
        double distance = boundary >= traceLength * 0.5 ? boundary + offset : -offset;
        return Mth.clamp(distance, 0.0, traceLength);
    }
}
