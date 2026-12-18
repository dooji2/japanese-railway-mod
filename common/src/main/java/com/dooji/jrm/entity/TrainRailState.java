package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.safety.ats.TrainAtsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class TrainRailState {
    private final TrainEntity train;

    record CouplerPose(Vec3 position, Vec3 axis) {}

    TrainRailState(TrainEntity train) {
        this.train = train;
    }

    public RailAnchor frontBogieAnchor() {
        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        return front != null ? front.getAnchor() : null;
    }

    void updateTrainTypePlacement(TrainDefinition previousDefinition) {
        TrainDefinition definitionBeforeChange = previousDefinition != null ? previousDefinition : train.getDefinition();

        if (!train.level().isClientSide) {
            TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
            TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
            RailAnchor frontAnchor = front != null ? front.getAnchor() : null;
            RailAnchor rearAnchor = rear != null ? rear.getAnchor() : null;
            if (front != null) {
                front.setTrainType(train.getTrainType());
            }

            if (rear != null) {
                rear.setTrainType(train.getTrainType());
            }

            if (frontAnchor != null && rearAnchor != null) {
                double frontDelta = train.getDefinition().resolvedFrontOffset() - definitionBeforeChange.resolvedFrontOffset();
                double rearDelta = train.getDefinition().resolvedRearOffset() - definitionBeforeChange.resolvedRearOffset();
                if (Math.abs(frontDelta) > 1.0e-6 || Math.abs(rearDelta) > 1.0e-6) {
                    Vec3 bodyAxis = front.position().subtract(rear.position());
                    if (bodyAxis.lengthSqr() <= 1.0e-9) {
                        bodyAxis = train.getRailDirection();
                    }

                    if (bodyAxis.lengthSqr() > 1.0e-9) {
                        Vec3 axis = bodyAxis.normalize();
                        moveBogie(front, frontDelta, axis);
                        moveBogie(rear, rearDelta, axis);
                    }
                }

                updateFromBogies(front, rear);
                if (train.hasSpawnedSeats()) {
                    double range = Math.max(definitionBeforeChange.bodyLength(), train.getDefinition().bodyLength());
                    train.discardOwnedSeats(range);
                }

                return;
            }

            RailSegment sourceSegment = null;
            double centerDistance = Double.NaN;
            int orientationSign = train.control().getForwardSign() >= 0 ? 1 : -1;
            if (train.getAnchor() != null) {
                sourceSegment = train.getAnchor().railSegment();
                centerDistance = train.getAnchor().distanceAlong();
            } else if (frontAnchor != null) {
                sourceSegment = frontAnchor.railSegment();
            } else if (rearAnchor != null) {
                sourceSegment = rearAnchor.railSegment();
            }

            if (Double.isNaN(train.getFrontDistance()) || Double.isNaN(train.getRearDistance())) {
                ensureDistances();
            }

            if (Double.isNaN(centerDistance) && !Double.isNaN(train.getFrontDistance()) && !Double.isNaN(train.getRearDistance())) {
                centerDistance = TrainBodyPose.centerPosition(train.getFrontDistance(), train.getRearDistance(), definitionBeforeChange.bodyCenterProgress());
            }

            RailTrace railTrace = sourceSegment != null ? RailTrace.build(sourceSegment, RailTrace.sampleCount(sourceSegment)) : ensureRailTrace();

            if (!Double.isNaN(centerDistance) && railTrace != null && front != null && rear != null) {
                TrainDefinition def = train.getDefinition();
                train.setFrontDistance(centerDistance + def.resolvedFrontOffset() * orientationSign);
                train.setRearDistance(centerDistance + def.resolvedRearOffset() * orientationSign);
                clampDistances(railTrace);

                RailSegment railSegment = railTrace.railSegment();
                front.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), train.getFrontDistance()));
                rear.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), train.getRearDistance()));

                initializePlacement(railTrace, train.getFrontDistance(), train.getRearDistance());
                double nextCenterDistance = TrainBodyPose.centerPosition(train.getFrontDistance(), train.getRearDistance(), def.bodyCenterProgress());
                train.setAnchorLocal(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), nextCenterDistance));
            } else {
                train.setFrontDistance(Double.NaN);
                train.setRearDistance(Double.NaN);
                ensureDistances();
            }

            if (front != null || rear != null || train.hasSpawnedSeats()) {
                double range = Math.max(definitionBeforeChange.bodyLength(), train.getDefinition().bodyLength());
                train.discardOwnedSeats(range);
            }
        } else {
            train.setFrontDistance(Double.NaN);
            train.setRearDistance(Double.NaN);
            ensureDistances();
        }
    }

    private void moveBogie(TrainBogieEntity bogie, double projectedDistance, Vec3 axis) {
        if (Math.abs(projectedDistance) <= 1.0e-6 || axis.lengthSqr() <= 1.0e-9) {
            return;
        }

        double magnitude = Math.abs(projectedDistance);
        double sampleStep = Math.min(0.25, magnitude);
        double plusProjection = projectedBogieShift(bogie, sampleStep, axis);
        double minusProjection = projectedBogieShift(bogie, -sampleStep, axis);
        double chosenDelta = chooseProjectedShift(projectedDistance, plusProjection, minusProjection);

        if (Math.abs(chosenDelta) <= 1.0e-6) {
            return;
        }

        bogie.advance(chosenDelta, null, false);
    }

    private double chooseProjectedShift(double projectedDistance, double plusProjection, double minusProjection) {
        double magnitude = Math.abs(projectedDistance);
        double targetSign = Math.signum(projectedDistance);
        if (Math.signum(plusProjection) == targetSign && Math.signum(minusProjection) != targetSign) {
            return magnitude;
        }

        if (Math.signum(minusProjection) == targetSign && Math.signum(plusProjection) != targetSign) {
            return -magnitude;
        }

        if (Math.abs(plusProjection) >= Math.abs(minusProjection)) {
            return Math.copySign(magnitude, plusProjection);
        }

        return Math.copySign(magnitude, minusProjection);
    }

    private double projectedBogieShift(TrainBogieEntity bogie, double distanceDelta, Vec3 axis) {
        RailAnchor anchor = bogie.getAnchor();
        if (anchor == null) {
            return 0.0;
        }

        Vec3 currentPosition = anchor.position(train.level());

        RailCursor cursor = new RailCursor(train.level(), anchor.railSegment(), anchor.distanceAlong(), bogie.getRailMotionDirection());
        cursor.move(distanceDelta);
        Vec3 shiftedPosition = cursor.toAnchor().position(train.level());

        return shiftedPosition.subtract(currentPosition).dot(axis);
    }

    public boolean spawnBogies(RailAnchor frontAnchor, RailAnchor rearAnchor) {
        TrainBogieEntity front = createBogie(frontAnchor, 1.0, 1.0, true);
        TrainBogieEntity rear = createBogie(rearAnchor, 1.0, 1.0, false);

        boolean okFront = train.level().addFreshEntity(front);
        boolean okRear = train.level().addFreshEntity(rear);
        if (!okFront || !okRear) {
            if (okFront) {
                front.discard();
            }

            if (okRear) {
                rear.discard();
            }

            return false;
        }

        train.setFrontBogieUuid(front.getUUID());
        train.setRearBogieUuid(rear.getUUID());
        train.setMissingBogieRecoveryTicks(0);
        train.syncBogieEntityIds(front, rear);
        updateFromBogies(front, rear);
        return true;
    }

    private TrainBogieEntity createBogie(RailAnchor anchor, double travelDirection, double motionDirection, boolean front) {
        TrainBogieEntity bogie = new TrainBogieEntity(JRMEntities.trainBogie, train.level());
        bogie.setTrainType(train.getTrainType());
        bogie.setTrainId(train.getUUID());
        bogie.setRailHeight(train.getRailHeight());
        bogie.setIsFront(front);
        bogie.setAnchor(anchor, travelDirection, motionDirection);
        return bogie;
    }

    public void ensureDistances() {
        RailAnchor railAnchor = train.getAnchor();
        if (railAnchor == null) {
            return;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return;
        }

        if (Double.isNaN(train.getFrontDistance()) || Double.isNaN(train.getRearDistance())) {
            double length = railTrace.length();
            double center = Mth.clamp(railAnchor.distanceAlong(), 0.0, length);
            int forwardSign = train.control().getForwardSign();
            train.setFrontDistance(center + train.getDefinition().resolvedFrontOffset() * forwardSign);
            train.setRearDistance(center + train.getDefinition().resolvedRearOffset() * forwardSign);
        }

        clampDistances(railTrace);
    }

    public void updateFromBogies() {
        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        if (front != null && rear != null) {
            updateFromBogies(front, rear);
        }
    }

    void updateFromBogies(TrainBogieEntity front, TrainBogieEntity rear) {
        Vec3 frontPos = front.position();
        Vec3 rearPos = rear.position();
        Vec3 directionVector = frontPos.subtract(rearPos);
        if (directionVector.lengthSqr() < 1e-9) {
            directionVector = front.getTangent();
        }

        double centerProgress = train.getBodyCenterProgress();
        Vec3 bodyPosition = TrainBodyPose.centerPosition(frontPos, rearPos, centerProgress);
        Vec3 averageTangent = front.getTangent().add(rear.getTangent()).scale(0.5);
        train.applyPose(bodyPosition, directionVector, averageTangent);
        if (!train.level().isClientSide) {
            float syncedProgress = (float) centerProgress;
            if (train.data().get(TrainEntityDataKeys.dataBodyCenterProgress) != syncedProgress) {
                train.data().set(TrainEntityDataKeys.dataBodyCenterProgress, syncedProgress);
            }

            updateAnchorFromBogies(front, rear, bodyPosition);
        }
    }

    public void initializePlacement(RailTrace railTrace, double frontDist, double rearDist) {
        if (railTrace == null) {
            return;
        }

        train.setFrontDistance(frontDist);
        train.setRearDistance(rearDist);
        clampDistances(railTrace);

        RailSegment railSegment = railTrace.railSegment();
        RailGeometry.RailCant cant = RailNodeBlockEntity.getSegmentCant(train.level(), railSegment);
        RailGeometry.RailSample frontSample = railTrace.sampleAtDistance(train.getFrontDistance(), cant);
        RailGeometry.RailSample rearSample = railTrace.sampleAtDistance(train.getRearDistance(), cant);
        Vec3 frontPos = frontSample.position();
        Vec3 rearPos = rearSample.position();
        Vec3 directionVector = frontPos.subtract(rearPos);
        Vec3 averageTangent = frontSample.tangent().add(rearSample.tangent()).scale(0.5);
        Vec3 bodyPosition = TrainBodyPose.centerPosition(frontPos, rearPos, train.getBodyCenterProgress());
        train.applyPose(bodyPosition, directionVector, averageTangent);
    }

    boolean hasBlockedBogies() {
        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        return (front != null && front.isBlocked()) || (rear != null && rear.isBlocked());
    }

    public void discardBogies() {
        removeBogie(train.getFrontBogieUuid());
        removeBogie(train.getRearBogieUuid());
        train.setFrontBogieUuid(null);
        train.setRearBogieUuid(null);
        train.setMissingBogieRecoveryTicks(0);
    }

    public void shiftAlongRail(double distanceDelta, boolean driving) {
        shiftAlongRail(distanceDelta, driving, true);
    }

    private void shiftAlongRail(double distanceDelta, boolean driving, boolean trackMovement) {
        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        if (front == null || rear == null) {
            return;
        }

        if (driving) {
            advanceBogies(front, rear, distanceDelta);
        } else {
            front.advance(distanceDelta, null, trackMovement);
            rear.advance(distanceDelta, null, trackMovement);
        }

        updateFromBogies(front, rear);
    }

    void advanceBogies(TrainBogieEntity front, TrainBogieEntity rear, double distanceDelta) {
        int driveSign = train.control().getDriveSign();
        boolean useFrontBogie = driveSign == train.control().getForwardSign();
        boolean forwardTravel = distanceDelta * driveSign > 0.0;
        RailCursor.RailMovement railMovement = Math.abs(distanceDelta) > 1.0e-6
                ? (segment, from, to, entered) -> TrainAtsSystem.onRailTravel(train, segment, from, to, entered, forwardTravel)
                : null;
        front.advance(distanceDelta, useFrontBogie ? railMovement : null, true);
        rear.advance(distanceDelta, useFrontBogie ? null : railMovement, true);
    }

    public void shiftAlongRailProjected(double projectedDistance, TrainCouplerEnd couplerEnd, Vec3 worldDirection, boolean trackMovement) {
        if (Math.abs(projectedDistance) <= 1.0e-6 || worldDirection == null || worldDirection.lengthSqr() <= 1.0e-9) {
            return;
        }

        Vec3 axis = worldDirection.normalize();
        double magnitude = Math.abs(projectedDistance);
        double sampleStep = Math.min(0.25, magnitude);
        double plusProjection = projectedShiftAfter(sampleStep, couplerEnd, axis);
        double minusProjection = projectedShiftAfter(-sampleStep, couplerEnd, axis);
        double chosenDelta = chooseProjectedShift(projectedDistance, plusProjection, minusProjection);

        if (Math.abs(chosenDelta) <= 1.0e-6) {
            return;
        }

        shiftAlongRail(chosenDelta, false, trackMovement);
    }

    public int driveSignTowardPoint(TrainCouplerEnd couplerEnd, Vec3 targetPoint) {
        if (couplerEnd == null || targetPoint == null) {
            return 0;
        }

        Vec3 couplerPosition = couplerPosition(couplerEnd);
        Vec3 toTarget = targetPoint.subtract(couplerPosition);
        if (toTarget.lengthSqr() <= 1.0e-9) {
            return 0;
        }

        Vec3 axis = toTarget.normalize();
        double sampleStep = 0.25;
        double plusProjection = projectedShiftAfter(sampleStep, couplerEnd, axis);
        double minusProjection = projectedShiftAfter(-sampleStep, couplerEnd, axis);
        if (Math.abs(plusProjection) <= 1.0e-9 && Math.abs(minusProjection) <= 1.0e-9) {
            return 0;
        }

        return plusProjection >= minusProjection ? 1 : -1;
    }

    public Vec3 couplerPosition(TrainCouplerEnd couplerEnd) {
        return couplerPose(train.position(), train.getRailDirection(), couplerEnd).position();
    }

    public Vec3 couplerAxis(TrainCouplerEnd couplerEnd) {
        return couplerPose(train.position(), train.getRailDirection(), couplerEnd).axis();
    }

    void recoverBogies(TrainBogieEntity front, TrainBogieEntity rear) {
        if (!(train.level() instanceof ServerLevel level) || train.getAnchor() == null) {
            return;
        }

        if (front == null) {
            front = recoverBogie(level, rear, true);
        }

        if (rear == null) {
            rear = recoverBogie(level, front, false);
        }

        if (front != null && rear != null) {
            train.setMissingBogieRecoveryTicks(0);
            train.syncBogieEntityIds(front, rear);
            updateFromBogies(front, rear);
        }
    }

    private TrainBogieEntity recoverBogie(ServerLevel level, TrainBogieEntity other, boolean front) {
        RailAnchor anchor = other != null ? other.getAnchor() : train.getAnchor();
        if (anchor == null) {
            return null;
        }

        RailSegment railSegment = anchor.railSegment();
        TrainDefinition def = train.getDefinition();
        double frontOffset = def.resolvedFrontOffset();
        double rearOffset = def.resolvedRearOffset();
        int forwardSign = train.control().getForwardSign();
        double motionDirection;
        double travelSign;
        double distance = front ? frontOffset : rearOffset;
        if (other != null) {
            motionDirection = other.getRailMotionDirection();
            travelSign = other.getRailTravelDirection() * motionDirection;
            distance -= front ? rearOffset : frontOffset;
        } else {
            Vec3 tangent = RailTrace.cached(railSegment).sampleAtDistance(anchor.distanceAlong()).tangent();
            Vec3 axis = Vec3.directionFromRotation(0.0f, train.getYRot());
            motionDirection = tangent.dot(axis) >= 0.0 ? forwardSign : -forwardSign;
            travelSign = train.control().getDriveSign();
        }

        RailCursor cursor = new RailCursor(level, railSegment, anchor.distanceAlong(), motionDirection);
        distance *= forwardSign;
        double travelled = cursor.move(distance);
        if (Math.abs(distance - travelled) > 1.0e-6) {
            return null;
        }

        RailAnchor nextAnchor = cursor.toAnchor();
        Vec3 position = nextAnchor.position(level);
        if (!level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(position)))) {
            return null;
        }

        TrainBogieEntity bogie = createBogie(nextAnchor, travelSign * cursor.direction(), cursor.direction(), front);
        UUID bogieId = front ? train.getFrontBogieUuid() : train.getRearBogieUuid();
        if (bogieId != null) {
            bogie.setUUID(bogieId);
        }

        if (!level.addFreshEntity(bogie)) {
            return null;
        }

        if (front) {
            train.setFrontBogieUuid(bogie.getUUID());
        } else {
            train.setRearBogieUuid(bogie.getUUID());
        }

        return bogie;
    }

    private RailTrace ensureRailTrace() {
        RailAnchor railAnchor = train.getAnchor();
        if (railAnchor == null) {
            return null;
        }

        RailSegment railSegment = railAnchor.railSegment();
        return RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
    }

    private void clampDistances(RailTrace railTrace) {
        double length = railTrace.length();
        double min = Math.min(train.getFrontDistance(), train.getRearDistance());
        double max = Math.max(train.getFrontDistance(), train.getRearDistance());
        double shift = 0.0;
        if (min < 0.0) {
            shift = -min;
        }

        if (max + shift > length) {
            shift += length - (max + shift);
        }

        train.setFrontDistance(Mth.clamp(train.getFrontDistance() + shift, 0.0, length));
        train.setRearDistance(Mth.clamp(train.getRearDistance() + shift, 0.0, length));
    }

    private void removeBogie(UUID bogieId) {
        TrainBogieEntity bogie = train.findBogie(bogieId);
        if (bogie != null) {
            bogie.discard();
        }
    }

    private void updateAnchorFromBogies(TrainBogieEntity front, TrainBogieEntity rear, Vec3 bodyPosition) {
        RailHit centerHit = RailSegmentIndex.get(train.level()).findNearest(train.level(), bodyPosition, 16.0);
        if (centerHit == null) {
            return;
        }

        RailSegment railSegment = centerHit.railSegment();
        train.setAnchorLocal(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                railSegment.endFacing(), centerHit.bestDistanceAlong()));
        RailAnchor frontAnchor = front.getAnchor();
        RailAnchor rearAnchor = rear.getAnchor();
        if (frontAnchor != null) {
            train.setFrontDistance(frontAnchor.distanceAlong());
        }

        if (rearAnchor != null) {
            train.setRearDistance(rearAnchor.distanceAlong());
        }
    }

    private double projectedShiftAfter(double distanceDelta, TrainCouplerEnd couplerEnd, Vec3 axis) {
        CouplerPose shiftedCoupler = sampleCouplerAfterShift(distanceDelta, couplerEnd);
        if (shiftedCoupler == null) {
            return 0.0;
        }

        return shiftedCoupler.position().subtract(couplerPosition(couplerEnd)).dot(axis);
    }

    private CouplerPose sampleCouplerAfterShift(double distanceDelta, TrainCouplerEnd couplerEnd) {
        if (train.level() == null) {
            return null;
        }

        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        if (front == null || rear == null) {
            return null;
        }

        RailAnchor frontAnchor = front.getAnchor();
        RailAnchor rearAnchor = rear.getAnchor();
        if (frontAnchor == null || rearAnchor == null) {
            return null;
        }

        RailCursor frontCursor = new RailCursor(train.level(), frontAnchor.railSegment(), frontAnchor.distanceAlong(), front.getRailMotionDirection());
        RailCursor rearCursor = new RailCursor(train.level(), rearAnchor.railSegment(), rearAnchor.distanceAlong(), rear.getRailMotionDirection());
        frontCursor.move(distanceDelta);
        rearCursor.move(distanceDelta);

        Vec3 frontPosition = frontCursor.toAnchor().position(train.level());
        Vec3 rearPosition = rearCursor.toAnchor().position(train.level());

        Vec3 centerPosition = TrainBodyPose.centerPosition(frontPosition, rearPosition, train.getBodyCenterProgress());
        Vec3 bodyAxis = frontPosition.subtract(rearPosition);
        if (bodyAxis.lengthSqr() <= 1.0e-9) {
            bodyAxis = train.getRailDirection();
        }

        return couplerPose(centerPosition, bodyAxis, couplerEnd);
    }

    private CouplerPose couplerPose(Vec3 centerPosition, Vec3 bodyAxis, TrainCouplerEnd couplerEnd) {
        if (centerPosition == null) {
            return new CouplerPose(Vec3.ZERO, new Vec3(0.0, 0.0, 1.0));
        }

        Vec3 axis = bodyAxis;
        if (axis == null || axis.lengthSqr() <= 1.0e-9) {
            axis = new Vec3(0.0, 0.0, 1.0);
        }

        axis = axis.normalize();
        double offset = couplerOffset(couplerEnd);
        Vec3 endAxis = offset >= 0.0 ? axis : axis.scale(-1.0);
        return new CouplerPose(centerPosition.add(axis.scale(offset)), endAxis);
    }

    private double couplerOffset(TrainCouplerEnd couplerEnd) {
        TrainDefinition def = train.getDefinition();
        double definitionOffset = couplerEnd == TrainCouplerEnd.FRONT ? def.couplerFrontOffset() : def.couplerRearOffset();
        double overrideOffset = couplerEnd == TrainCouplerEnd.FRONT ? train.getCouplerFrontOffsetOverride() : train.getCouplerRearOffsetOverride();
        return Double.isFinite(overrideOffset) ? overrideOffset : definitionOffset;
    }
}
