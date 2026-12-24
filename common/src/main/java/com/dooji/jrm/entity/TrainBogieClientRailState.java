package com.dooji.jrm.entity;

import com.dooji.jrm.mixin.MinecraftAccessor;
import com.dooji.jrm.rail.RailAnchor;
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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

final class TrainBogieClientRailState {
    private static final double connectionToleranceSqr = 1.0e-4;
    private static final double lerpTicks = 3.0;
    private static final double minLerpStepLimit = 1.5;
    private static final double lerpStepLimitMultiplier = 1.5;
    private static final int maxRailPredictionTicks = 3;
    private static final Map<Level, PredictionState> predictionByLevel = new WeakHashMap<>();

    private final TrainBogieEntity bogie;
    private final Deque<SyncedSample> samples = new ArrayDeque<>();

    private long lastLerpTick = Long.MIN_VALUE;
    private long railStart = Long.MIN_VALUE;
    private long railEnd = Long.MIN_VALUE;
    private RailTrace railTrace;
    private boolean railPredictionAhead;
    private double lerpDistance;
    private RailSegment lastSyncedSegment;
    private float lastSyncedRailDistance;
    private long lastSyncedTargetUpdateTick;
    private boolean railPredictionStale;
    private float lastTargetDistance;
    private double lastSyncedDelta = Double.NaN;
    private double lastSyncedStepMagnitude;
    private double lastDistanceStep;
    private float lastAppliedYaw = Float.NaN;
    private Vec3 lastAppliedTangent;

    TrainBogieClientRailState(TrainBogieEntity bogie) {
        this.bogie = bogie;
    }

    void updateRailGameTime(long gameTime) {
        RailAnchor anchor = bogie.syncedRailAnchor();
        if (anchor != null) {
            float syncedStep = bogie.syncedRailStep();
            float movementDistance = bogie.syncedRailMovementDistance();
            if ((samples.isEmpty() || gameTime - samples.getLast().time() > maxRailPredictionTicks)
                    && (Math.abs(syncedStep) <= 0.005 || !samples.isEmpty() && movementDistance == syncedStep)) {
                samples.clear();
            } else {
                if (samples.size() >= 32) {
                    samples.remove();
                }

                samples.add(new SyncedSample(gameTime, anchor, movementDistance));
            }
        }

        PredictionState prediction = predictionByLevel.computeIfAbsent(bogie.level(), key -> new PredictionState(gameTime));
        prediction.gameTime = Math.max(prediction.gameTime, gameTime);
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
        PredictionState prediction = predictionByLevel.computeIfAbsent(bogie.level(), key -> new PredictionState(gameTime));
        double syncedStep = bogie.syncedRailStep();
        boolean moving = Math.abs(syncedStep) > 0.005;
        prediction.tick(tick, moving);
        long latestGameTime = prediction.gameTime;
        long elapsedTicks = latestGameTime - gameTime;
        boolean sameSyncedEndpoints = lastSyncedSegment != null
                && lastSyncedSegment.startPos().asLong() == start && lastSyncedSegment.endPos().asLong() == end;
        if (!sameSyncedEndpoints || syncedDistance != lastSyncedRailDistance) {
            lastSyncedTargetUpdateTick = latestGameTime;
        }

        boolean staleRailTarget = latestGameTime - lastSyncedTargetUpdateTick > maxRailPredictionTicks;
        boolean holdPrediction = prediction.lerpDelay < 0.0 && prediction.lerpStepTicks == 0.0;
        railPredictionStale = staleRailTarget || prediction.predictionTicks > maxRailPredictionTicks;

        boolean segmentChanged = railTrace == null || railStart != start || railEnd != end;
        double sampleTime = latestGameTime - prediction.lerpDelay;
        boolean hasSample = railTrace != null && !samples.isEmpty() && sampleTime <= samples.getLast().time();
        if (!hasSample && !staleRailTarget && tickPredictedRail(segmentChanged, sameSyncedEndpoints, syncedDistance, holdPrediction)) {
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
        if (!sameSyncedSegment || syncedDistance != lastSyncedRailDistance) {
            lastSyncedDelta = sameSyncedSegment ? syncedDistance - lastSyncedRailDistance : syncedSegmentDelta(syncedTrace, syncedDistance);
            if (Double.isNaN(lastSyncedDelta)) {
                lastSyncedDelta = syncedStep;
            }

            double syncedStepMagnitude = Math.abs(lastSyncedDelta);
            if (syncedStepMagnitude > 0.005 && (sameSyncedSegment || moving)) {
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
                double step = moving ? syncedStep : Math.copySign(speed, lastSyncedDelta);
                targetDistance += (float) (step * Math.min(elapsedTicks, maxRailPredictionTicks));
            }
        }

        boolean sameTarget = sameSyncedSegment && Math.abs(targetDistance - lastTargetDistance) <= 1.0e-6f;
        lastTargetDistance = targetDistance;

        if (hasSample) {
            applySyncedSample(sampleTime, prediction.lerpStepTicks);
            return;
        }

        if (sameTarget && !segmentChanged && railPredictionStale
                && (targetDistance - lerpDistance) * lastDistanceStep < 0.0 && canPredictRailMovement(bogie.getTrain())) {
            return;
        }

        if (holdPrediction && !staleRailTarget && !segmentChanged && moving
                && (targetDistance - lerpDistance) * syncedStep <= 0.0 && canPredictRailMovement(bogie.getTrain())) {
            return;
        }

        boolean canAlign = moving && elapsedTicks <= maxRailPredictionTicks;
        boolean alignRailPose = canAlign && prediction.lerpDelay > maxRailPredictionTicks;
        if (segmentChanged) {
            if (railTrace == null) {
                double step = canAlign ? syncedStep : 0.0;
                double movementTicks = canAlign ? bogie.syncedRailMovementDistance() / step : 0.0;
                double delay = Math.min(prediction.lerpDelay, movementTicks * (lerpTicks - 1.0) / lerpTicks);
                double offsetTicks = canAlign ? elapsedTicks - delay : 0.0;
                double previousOffsetTicks = Math.max(-movementTicks, offsetTicks - prediction.lerpStepTicks);
                setRailPose(syncedTrace, syncedDistance, previousOffsetTicks, step);
                bogie.resetClientOldPose();
                if (previousOffsetTicks == offsetTicks) {
                    return;
                }

                setRailPose(syncedTrace, syncedDistance, offsetTicks, step);
                return;
            }

            if (applySegmentChange(syncedTrace, targetDistance, sameTarget && !holdPrediction, alignRailPose)) {
                return;
            }

            alignRailPose = false;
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

        double predictedStep = resolvePredictedStep(sameTarget && !holdPrediction);
        double clientStep = Math.abs(predictedStep) > 1.0e-9 ? predictedStep : (targetDistance - lerpDistance) / lerpTicks;
        lastDistanceStep = advanceRailLocally(alignRailPose ? clientStep : limitLerpStep(clientStep));
        snapDistanceToTarget(start, end, targetDistance);

        applyDistanceSample();
    }

    private void applySyncedSample(double sampleTime, double stepTicks) {
        SyncedSample previous = null;
        SyncedSample sample = null;
        for (SyncedSample next : samples) {
            if (next.time() >= sampleTime) {
                sample = next;
                break;
            }

            previous = next;
        }

        if (previous == null) {
            previous = new SyncedSample(sampleTime - stepTicks, bogie.getAnchor(), Float.NaN);
        }

        double ticks = sample.time() - previous.time();
        if (ticks <= 0.0) {
            return;
        }

        double alpha = (sampleTime - previous.time()) / ticks;
        RailTrace previousTrace = RailTrace.cached(previous.anchor().railSegment());
        RailTrace trace = RailTrace.cached(sample.anchor().railSegment());
        double previousDistance = previous.anchor().distanceAlong();
        double nextDistance = sample.anchor().distanceAlong();
        double distance;
        double step;
        if (previousTrace == trace) {
            distance = Mth.lerp(alpha, previousDistance, nextDistance);
            step = nextDistance - previousDistance;
        } else {
            double previousBoundary = sharedBoundaryDistance(previousTrace, trace);
            double nextBoundary = sharedBoundaryDistance(trace, previousTrace);
            if (Double.isNaN(previousBoundary) || Double.isNaN(nextBoundary)) {
                double movementDistance = Math.abs(sample.movementDistance()) - Math.abs(previous.movementDistance());
                if (Double.isNaN(movementDistance) || movementDistance <= 0.0) {
                    return;
                }

                step = Math.copySign(movementDistance, sample.movementDistance());
                RailCursor cursor = new RailCursor(bogie.level(), trace.railSegment(), nextDistance, 1.0);
                double travelled = cursor.move(-step);
                double offset = previousDistance - cursor.distanceAlong();
                if (!previousTrace.railSegment().equals(cursor.segment()) || offset * offset > connectionToleranceSqr) {
                    return;
                }

                step = -travelled - offset * cursor.direction();
                cursor = new RailCursor(bogie.level(), trace.railSegment(), nextDistance, 1.0);
                cursor.move(-step * (1.0 - alpha));
                trace = RailTrace.cached(cursor.segment());
                distance = cursor.distanceAlong();
                step *= cursor.direction();
            } else {
                double previousOffset = previousOffsetFromBoundary(previousDistance, previousBoundary, previousTrace.length());
                double nextOffset = nextOffsetFromBoundary(nextDistance, nextBoundary, trace.length());
                double offset = Mth.lerp(alpha, previousOffset, nextOffset);
                step = nextOffset - previousOffset;
                if (offset < 0.0) {
                    trace = previousTrace;
                    distance = distanceOnPreviousSegment(offset, previousBoundary, previousTrace.length());
                    step = previousBoundary == 0.0 ? -step : step;
                } else {
                    distance = nextBoundary == 0.0 ? offset : trace.length() - offset;
                    step = nextBoundary == 0.0 ? step : -step;
                }
            }
        }

        step = railTrace == trace ? distance - lerpDistance : step / ticks;
        setRailPose(trace, distance, 0.0, step);
    }

    private void setRailPose(RailTrace trace, double distance, double offsetTicks, double step) {
        railTrace = trace;
        railStart = trace.railSegment().startPos().asLong();
        railEnd = trace.railSegment().endPos().asLong();
        lerpDistance = distance;
        railPredictionAhead = false;
        lastDistanceStep = step;
        if (Math.abs(offsetTicks) > 1.0e-9) {
            lastDistanceStep = advanceRailLocally(offsetTicks * step) / offsetTicks;
            if (offsetTicks < 0.0) {
                railPredictionAhead = false;
            }
        }

        applyDistanceSample();
    }

    private double syncedSegmentDelta(RailTrace trace, double distance) {
        if (lastSyncedSegment == null) {
            return Double.NaN;
        }

        RailTrace previousTrace = RailTrace.cached(lastSyncedSegment);
        double previousBoundary = sharedBoundaryDistance(previousTrace, trace);
        double nextBoundary = sharedBoundaryDistance(trace, previousTrace);
        if (Double.isNaN(previousBoundary) || Double.isNaN(nextBoundary)) {
            return Double.NaN;
        }

        double previousOffset = previousOffsetFromBoundary(lastSyncedRailDistance, previousBoundary, previousTrace.length());
        double nextOffset = nextOffsetFromBoundary(distance, nextBoundary, trace.length());
        return Math.copySign(nextOffset - previousOffset, nextBoundary == 0.0 ? 1.0 : -1.0);
    }

    private boolean tickPredictedRail(boolean segmentChanged, boolean sameSyncedEndpoints, float syncedDistance, boolean holdPrediction) {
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

        if (railPredictionStale || holdPrediction) {
            return true;
        }

        clientStep = limitLerpStep(clientStep);
        lastDistanceStep = advanceRailLocally(clientStep);
        applyDistanceSample();
        return true;
    }

    private double resolvePredictedStep(boolean sameTarget) {
        if (!sameTarget || railPredictionStale) {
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

    private boolean applySegmentChange(RailTrace nextTrace, double targetDistance, boolean sameTarget, boolean alignRailPose) {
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
        double clientStep = predictedStep > 1.0e-9 ? predictedStep : (targetOffset - previousOffset) / lerpTicks;
        double nextOffset = previousOffset + (alignRailPose ? clientStep : limitLerpStep(clientStep));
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
        double travelled = predictionCursor.move(distanceStep);
        while (!predictionCursor.isBlocked() && Math.abs(distanceStep - travelled) > 1e-6) {
            double step = predictionCursor.move(distanceStep - travelled);
            travelled += step;
            if (Math.abs(step) <= 1e-6) {
                break;
            }
        }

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
        return travelled * predictionCursor.direction();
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
        return train == null ? !railPredictionStale && Math.abs(bogie.syncedRailStep()) > 0.005 : Math.abs(train.getSpeed()) > 0.005;
    }

    private double predictedRailStep(TrainEntity train) {
        double step = bogie.syncedRailStep();
        double stepMagnitude = Math.abs(step);
        if (!railPredictionAhead && stepMagnitude > 0.005) {
            return step;
        }

        if (stepMagnitude <= 0.005) {
            stepMagnitude = Math.abs(train.getSpeed());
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

    private static final class PredictionState {
        private long gameTime;
        private long lastGameTime;
        private long lastClientTick = Long.MIN_VALUE;
        private int predictionTicks;
        private double lerpDelay;
        private double lerpStepTicks;
        private boolean hasMovingBogies;

        private PredictionState(long gameTime) {
            this.gameTime = gameTime;
        }

        private void tick(long tick, boolean moving) {
            if (lastClientTick == tick) {
                hasMovingBogies |= moving;
                return;
            }

            long elapsedTicks = gameTime - lastGameTime;
            lerpStepTicks = 0.0;
            if (lastClientTick != tick - 1) {
                lerpDelay = 0.0;
                predictionTicks = 0;
            } else if (elapsedTicks > 0) {
                lerpDelay = elapsedTicks > maxRailPredictionTicks + 1 && !hasMovingBogies ? 1.0 : lerpDelay + elapsedTicks;
                lerpStepTicks = lerpDelay / lerpTicks;
                predictionTicks = 0;
            } else {
                if (predictionTicks < maxRailPredictionTicks && lerpDelay >= 0.0) {
                    lerpStepTicks = 1.0;
                } else if (lerpDelay > 0.0) {
                    lerpStepTicks = lerpDelay / lerpTicks;
                }

                if (predictionTicks <= maxRailPredictionTicks) {
                    predictionTicks++;
                }
            }

            lerpDelay -= lerpStepTicks;
            if (Math.abs(lerpDelay) < 1.0e-3) {
                lerpDelay = 0.0;
            }

            hasMovingBogies = moving;
            lastGameTime = gameTime;
            lastClientTick = tick;
        }
    }

    private record SyncedSample(double time, RailAnchor anchor, float movementDistance) {}
}
