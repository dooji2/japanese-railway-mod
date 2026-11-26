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
import net.minecraft.world.phys.Vec3;

final class TrainBogieClientRailState {
    private static final double minLerpStepLimit = 1.5;
    private static final double lerpStepLimitMultiplier = 1.5;
    private static final int maxRepeatedTargetPredictionTicks = 3;

    private final TrainBogieEntity bogie;

    private long lastLerpTick = Long.MIN_VALUE;
    private long railStart = Long.MIN_VALUE;
    private long railEnd = Long.MIN_VALUE;
    private RailTrace railTrace;
    private boolean railPoseInitialized;
    private boolean railPredictionAhead;
    private long railPredictionSourceStart = Long.MIN_VALUE;
    private long railPredictionSourceEnd = Long.MIN_VALUE;
    private double lerpDistance;
    private float lastSyncedRailDistance = Float.NaN;
    private long lastSyncedRailStart = Long.MIN_VALUE;
    private long lastSyncedRailEnd = Long.MIN_VALUE;
    private int repeatedSyncedRailTicks;
    private float lastAppliedYaw = Float.NaN;
    private Vec3 lastAppliedTangent;
    private double lastSyncedDelta = Double.NaN;
    private double lastSyncedStepMagnitude = Double.NaN;
    private double lastDistanceStep = Double.NaN;

    TrainBogieClientRailState(TrainBogieEntity bogie) {
        this.bogie = bogie;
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

    void reset() {
        lastLerpTick = Long.MIN_VALUE;
        railStart = Long.MIN_VALUE;
        railEnd = Long.MIN_VALUE;
        railTrace = null;
        railPoseInitialized = false;
        railPredictionAhead = false;
        railPredictionSourceStart = Long.MIN_VALUE;
        railPredictionSourceEnd = Long.MIN_VALUE;
        lerpDistance = 0.0;
        lastSyncedRailDistance = Float.NaN;
        lastSyncedRailStart = Long.MIN_VALUE;
        lastSyncedRailEnd = Long.MIN_VALUE;
        repeatedSyncedRailTicks = 0;
        lastAppliedYaw = Float.NaN;
        lastAppliedTangent = null;
        lastSyncedDelta = Double.NaN;
        lastSyncedStepMagnitude = Double.NaN;
        lastDistanceStep = Double.NaN;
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

        boolean sameSyncedRailTarget = hasSameSyncedRailTarget(start, end, syncedDistance);
        updateRepeatedSyncedRailTicks(sameSyncedRailTarget);

        if (tryAdvancePredictedRail(start, end)) {
            return;
        }

        boolean segmentChanged = railStart != start || railEnd != end;
        if (segmentChanged || railTrace == null) {
            RailSegment segment = RailSegmentIndex.createSegment(bogie.level(), BlockPos.of(start), BlockPos.of(end));
            if (segment == null) {
                return;
            }

            RailTrace newTrace = RailTrace.build(segment, RailTrace.sampleCount(segment));

            if (!railPoseInitialized) {
                lerpDistance = syncedDistance;
                railTrace = newTrace;
                railStart = start;
                railEnd = end;
                railPredictionAhead = false;
                railPoseInitialized = true;
                applyDistanceSample();
                rememberSyncedRail(start, end, syncedDistance);
                return;
            }

            if (segmentChanged) {
                if (applySegmentChange(segment, newTrace, start, end, syncedDistance)) {
                    rememberSyncedRail(start, end, syncedDistance);
                    return;
                }

                Vec3 physicalPos = bogie.position();
                RailHit hit = newTrace.nearest(physicalPos);
                lerpDistance = hit.bestDistanceAlong();
                lastDistanceStep = Double.NaN;
                lastSyncedDelta = Double.NaN;
                railPredictionAhead = false;
            }

            railTrace = newTrace;
            railStart = start;
            railEnd = end;
        }

        double clientStep = limitLerpStep(resolveDesiredStep(syncedDistance, sameSyncedRailTarget));
        advanceRailLocally(clientStep, start, end);
        snapDistanceToTarget(start, end, syncedDistance);

        applyDistanceSample();
        lastDistanceStep = clientStep;
        rememberSyncedRail(start, end, syncedDistance);
    }

    private boolean hasSameSyncedRailTarget(long start, long end, float syncedDistance) {
        return lastSyncedRailStart == start
                && lastSyncedRailEnd == end
                && !Float.isNaN(lastSyncedRailDistance)
                && Math.abs(syncedDistance - lastSyncedRailDistance) <= 1.0e-6f;
    }

    private void updateRepeatedSyncedRailTicks(boolean sameSyncedRailTarget) {
        if (sameSyncedRailTarget) {
            repeatedSyncedRailTicks++;
            return;
        }

        repeatedSyncedRailTicks = 0;
    }

    private boolean tryAdvancePredictedRail(long start, long end) {
        if (!railPredictionAhead) {
            return false;
        }

        if (railStart == start && railEnd == end) {
            railPredictionAhead = false;
            return false;
        }

        if (railPredictionSourceStart != start || railPredictionSourceEnd != end) {
            railPredictionAhead = false;
            return false;
        }

        double clientStep = predictedRailStep();
        if (Math.abs(clientStep) <= 1.0e-9 && !Double.isNaN(lastDistanceStep)) {
            clientStep = lastDistanceStep;
        }

        if (Math.abs(clientStep) <= 1.0e-9) {
            return false;
        }

        clientStep = limitLerpStep(clientStep);
        advanceRailLocally(clientStep, start, end);
        applyDistanceSample();
        lastDistanceStep = clientStep;
        return true;
    }

    private double resolveDesiredStep(float syncedDistance, boolean sameSyncedRailTarget) {
        double desiredClientStep = (syncedDistance - lerpDistance) / 3.0;
        if (!sameSyncedRailTarget || repeatedSyncedRailTicks > maxRepeatedTargetPredictionTicks) {
            return desiredClientStep;
        }

        double predictedClientStep = predictedRailStep();
        if (Math.abs(predictedClientStep) > 1.0e-9) {
            return predictedClientStep;
        }

        if (!Double.isNaN(lastDistanceStep)) {
            return lastDistanceStep;
        }

        return desiredClientStep;
    }

    private void snapDistanceToTarget(long start, long end, float syncedDistance) {
        if (!railPredictionAhead
                && railStart == start && railEnd == end
                && Math.abs(lerpDistance - syncedDistance) < 0.001) {
            lerpDistance = syncedDistance;
        }
    }

    private boolean applySegmentChange(RailSegment nextSegment, RailTrace nextTrace, long nextStart, long nextEnd, double syncedDistance) {
        if (railTrace == null) {
            return false;
        }

        RailSegment previousSegment = railTrace.railSegment();
        double previousLength = railTrace.length();
        double nextLength = nextTrace.length();
        double previousBoundary = sharedBoundaryDistance(previousSegment, nextSegment, previousLength);
        double nextBoundary = sharedBoundaryDistance(nextSegment, previousSegment, nextLength);
        if (Double.isNaN(previousBoundary) || Double.isNaN(nextBoundary)) {
            return false;
        }

        double previousClientDistance = lerpDistance;
        double previousOffset = previousOffsetFromBoundary(previousClientDistance, previousBoundary, previousLength);
        double targetOffset = nextOffsetFromBoundary(syncedDistance, nextBoundary, nextLength);
        double nextOffset = previousOffset + limitLerpStep((targetOffset - previousOffset) / 3.0);
        if (nextOffset < 0.0) {
            lerpDistance = distanceOnPreviousSegment(nextOffset, previousBoundary, previousLength);
            applyDistanceSample();
            lastDistanceStep = lerpDistance - previousClientDistance;
            return true;
        }

        railTrace = nextTrace;
        railStart = nextStart;
        railEnd = nextEnd;
        lerpDistance = distanceOnNextSegment(nextOffset, nextBoundary, nextLength);
        applyDistanceSample();
        lastDistanceStep = nextBoundary == 0.0 ? nextOffset - previousOffset : previousOffset - nextOffset;
        lastSyncedDelta = Double.NaN;
        railPredictionAhead = false;
        return true;
    }

    private void advanceRailLocally(double distanceStep, long sourceStart, long sourceEnd) {
        if (railTrace == null || Math.abs(distanceStep) <= 1.0e-9) {
            return;
        }

        RailSegment previousSegment = railTrace.railSegment();
        RailCursor predictionCursor = new RailCursor(bogie.level(), previousSegment, lerpDistance, 1.0);
        predictionCursor.move(distanceStep);
        RailSegment nextSegment = predictionCursor.segment();
        if (nextSegment == null) {
            lerpDistance += distanceStep;
            return;
        }

        if (!nextSegment.equals(previousSegment)) {
            railTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            railStart = nextSegment.startPos().asLong();
            railEnd = nextSegment.endPos().asLong();
            railPredictionAhead = railStart != sourceStart || railEnd != sourceEnd;
            if (railPredictionAhead) {
                railPredictionSourceStart = sourceStart;
                railPredictionSourceEnd = sourceEnd;
            }
        }

        lerpDistance = predictionCursor.distanceAlong();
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

    private void rememberSyncedRail(long start, long end, float syncedDistance) {
        if (!Float.isNaN(lastSyncedRailDistance)
                && lastSyncedRailStart == start
                && lastSyncedRailEnd == end) {
            lastSyncedDelta = syncedDistance - lastSyncedRailDistance;
            double syncedStepMagnitude = Math.abs(lastSyncedDelta);
            if (syncedStepMagnitude > 0.005) {
                lastSyncedStepMagnitude = syncedStepMagnitude;
            }
        } else {
            lastSyncedDelta = Double.NaN;
        }

        lastSyncedRailStart = start;
        lastSyncedRailEnd = end;
        lastSyncedRailDistance = syncedDistance;
    }

    private double limitLerpStep(double desiredStep) {
        return Mth.clamp(desiredStep, -maxLerpStep(), maxLerpStep());
    }

    private double predictedRailStep() {
        TrainEntity train = bogie.getTrain();
        double stepMagnitude = train == null ? 0.0 : Math.abs(train.getSpeed());
        if (stepMagnitude <= 0.005 && !Double.isNaN(lastSyncedStepMagnitude)) {
            stepMagnitude = lastSyncedStepMagnitude;
        }

        if (stepMagnitude <= 0.005 && !Double.isNaN(lastDistanceStep)) {
            stepMagnitude = Math.abs(lastDistanceStep);
        }

        if (stepMagnitude <= 0.005) {
            return 0.0;
        }

        double direction = 0.0;
        if (!Double.isNaN(lastSyncedDelta) && Math.abs(lastSyncedDelta) > 0.005) {
            direction = Math.signum(lastSyncedDelta);
        } else if (!Double.isNaN(lastDistanceStep) && Math.abs(lastDistanceStep) > 0.005) {
            direction = Math.signum(lastDistanceStep);
        }

        return direction * stepMagnitude;
    }

    private double maxLerpStep() {
        double observedStep = Double.isNaN(lastSyncedStepMagnitude) ? 0.0 : lastSyncedStepMagnitude;
        if (!Double.isNaN(lastDistanceStep)) {
            observedStep = Math.max(observedStep, Math.abs(lastDistanceStep));
        }

        return Math.max(minLerpStepLimit, observedStep * lerpStepLimitMultiplier);
    }

    private static double sharedBoundaryDistance(RailSegment segment, RailSegment otherSegment, double segmentLength) {
        if (sharesEndpoint(segment.startPos(), otherSegment)) {
            return 0.0;
        }

        if (sharesEndpoint(segment.endPos(), otherSegment)) {
            return segmentLength;
        }

        return Double.NaN;
    }

    private static boolean sharesEndpoint(BlockPos pos, RailSegment segment) {
        return pos.distManhattan(segment.startPos()) <= 1 || pos.distManhattan(segment.endPos()) <= 1;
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

    private static double distanceOnNextSegment(double offset, double boundary, double traceLength) {
        double distance = boundary <= traceLength * 0.5 ? offset : boundary - offset;
        return Mth.clamp(distance, 0.0, traceLength);
    }
}
