package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainDefinition;
import net.minecraft.util.Mth;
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
        TrainBogieEntity front = null;
        TrainBogieEntity rear = null;
        RailAnchor frontAnchor = null;
        RailAnchor rearAnchor = null;
        RailSegment sourceSegment = null;
        double centerDistance = Double.NaN;
        int orientationSign = train.control().getForwardSign() >= 0 ? 1 : -1;

        if (train.level() != null && !train.level().isClientSide) {
            front = train.findBogie(train.getFrontBogieUuid());
            rear = train.findBogie(train.getRearBogieUuid());
            frontAnchor = front != null ? front.getAnchor() : null;
            rearAnchor = rear != null ? rear.getAnchor() : null;
            if (train.getAnchor() != null) {
                sourceSegment = train.getAnchor().railSegment();
                centerDistance = train.getAnchor().distanceAlong();
            } else if (frontAnchor != null) {
                sourceSegment = frontAnchor.railSegment();
            } else if (rearAnchor != null) {
                sourceSegment = rearAnchor.railSegment();
            }

            if (frontAnchor != null && rearAnchor != null) {
                train.setFrontDistance(frontAnchor.distanceAlong());
                train.setRearDistance(rearAnchor.distanceAlong());
            } else if (Double.isNaN(train.getFrontDistance()) || Double.isNaN(train.getRearDistance())) {
                ensureDistances();
            }

            if (Double.isNaN(centerDistance) && !Double.isNaN(train.getFrontDistance()) && !Double.isNaN(train.getRearDistance())) {
                centerDistance = (train.getFrontDistance() + train.getRearDistance()) * 0.5;
            }
        }

        if (train.level() != null && !train.level().isClientSide) {
            RailTrace railTrace = sourceSegment != null ? RailTrace.build(sourceSegment, RailTrace.sampleCount(sourceSegment)) : ensureRailTrace();

            if (!Double.isNaN(centerDistance) && railTrace != null && front != null && rear != null) {
                TrainDefinition def = train.getDefinition();
                train.setFrontDistance(centerDistance + def.resolvedFrontOffset() * orientationSign);
                train.setRearDistance(centerDistance + def.resolvedRearOffset() * orientationSign);
                clampDistances(railTrace);

                RailSegment railSegment = railTrace.railSegment();
                front.setTrainType(train.getTrainType());
                rear.setTrainType(train.getTrainType());
                front.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), train.getFrontDistance()));
                rear.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), train.getRearDistance()));

                initializePlacement(railTrace, train.getFrontDistance(), train.getRearDistance());
                double nextCenterDistance = (train.getFrontDistance() + train.getRearDistance()) * 0.5;
                train.setAnchorLocal(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), nextCenterDistance));
            } else {
                train.setFrontDistance(Double.NaN);
                train.setRearDistance(Double.NaN);
                ensureDistances();

                if (front != null) {
                    front.setTrainType(train.getTrainType());
                }

                if (rear != null) {
                    rear.setTrainType(train.getTrainType());
                }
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

    public boolean spawnBogies() {
        if (train.level() == null || train.getAnchor() == null) {
            return false;
        }

        ensureDistances();
        double frontDist = train.getFrontDistance();
        double rearDist = train.getRearDistance();
        if (Double.isNaN(frontDist) || Double.isNaN(rearDist)) {
            return false;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return false;
        }

        double length = railTrace.length();
        if (frontDist > length || rearDist < 0.0) {
            return false;
        }

        RailSegment railSegment = railTrace.railSegment();
        RailAnchor frontAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), frontDist);
        RailAnchor rearAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), rearDist);

        TrainBogieEntity front = new TrainBogieEntity(JRMEntities.trainBogie, train.level());
        front.setTrainType(train.getTrainType());
        front.setTrainId(train.getUUID());
        front.setRailHeight(train.getRailHeight());
        front.setIsFront(true);
        front.setAnchor(frontAnchor);

        TrainBogieEntity rear = new TrainBogieEntity(JRMEntities.trainBogie, train.level());
        rear.setTrainType(train.getTrainType());
        rear.setTrainId(train.getUUID());
        rear.setRailHeight(train.getRailHeight());
        rear.setIsFront(false);
        rear.setAnchor(rearAnchor);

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

        Vec3 middlePosition = frontPos.add(rearPos).scale(0.5);
        Vec3 averageTangent = front.getTangent().add(rear.getTangent()).scale(0.5);
        train.applyPose(middlePosition, directionVector, averageTangent);
        if (!train.level().isClientSide) {
            updateAnchorFromBogies(front, rear, middlePosition);
        }
    }

    public void initializePlacement(RailTrace railTrace, double frontDist, double rearDist) {
        if (railTrace == null) {
            return;
        }

        train.setFrontDistance(frontDist);
        train.setRearDistance(rearDist);
        clampDistances(railTrace);

        RailGeometry.RailSample frontSample = railTrace.sampleAtDistance(train.getFrontDistance());
        RailGeometry.RailSample rearSample = railTrace.sampleAtDistance(train.getRearDistance());
        Vec3 frontPos = frontSample.position();
        Vec3 rearPos = rearSample.position();
        Vec3 directionVector = frontPos.subtract(rearPos);
        Vec3 averageTangent = frontSample.tangent().add(rearSample.tangent()).scale(0.5);
        Vec3 middlePosition = frontPos.add(rearPos).scale(0.5);
        train.applyPose(middlePosition, directionVector, averageTangent);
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

    public void shiftAlongRail(double distanceDelta) {
        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        if (front == null || rear == null) {
            return;
        }

        front.advance(distanceDelta);
        rear.advance(distanceDelta);
        updateFromBogies(front, rear);
    }

    public void shiftAlongRailProjected(double projectedDistance, TrainCouplerEnd couplerEnd, Vec3 worldDirection) {
        if (Math.abs(projectedDistance) <= 1.0e-6 || worldDirection == null || worldDirection.lengthSqr() <= 1.0e-9) {
            return;
        }

        Vec3 axis = worldDirection.normalize();
        double magnitude = Math.abs(projectedDistance);
        double sampleStep = Math.min(0.25, magnitude);
        double plusProjection = projectedShiftAfter(sampleStep, couplerEnd, axis);
        double minusProjection = projectedShiftAfter(-sampleStep, couplerEnd, axis);
        double targetSign = Math.signum(projectedDistance);

        double chosenDelta;
        if (Math.signum(plusProjection) == targetSign && Math.signum(minusProjection) != targetSign) {
            chosenDelta = magnitude;
        } else if (Math.signum(minusProjection) == targetSign && Math.signum(plusProjection) != targetSign) {
            chosenDelta = -magnitude;
        } else if (Math.abs(plusProjection) >= Math.abs(minusProjection)) {
            chosenDelta = Math.copySign(magnitude, plusProjection);
        } else {
            chosenDelta = Math.copySign(magnitude, minusProjection);
        }

        if (Math.abs(chosenDelta) <= 1.0e-6) {
            return;
        }

        shiftAlongRail(chosenDelta);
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

    void recoverBogies() {
        if (train.level() == null || train.level().isClientSide || train.getAnchor() == null) {
            return;
        }

        TrainBogieEntity front = train.findBogie(train.getFrontBogieUuid());
        TrainBogieEntity rear = train.findBogie(train.getRearBogieUuid());
        if (front != null && rear != null) {
            train.setMissingBogieRecoveryTicks(0);
            return;
        }

        discardBogies();
        spawnBogies();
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

    private void updateAnchorFromBogies(TrainBogieEntity front, TrainBogieEntity rear, Vec3 middlePosition) {
        RailHit centerHit = RailSegmentIndex.get(train.level()).findNearest(train.level(), middlePosition, 16.0);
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

        Vec3 frontPosition = sampleAnchorPosition(frontCursor.toAnchor());
        Vec3 rearPosition = sampleAnchorPosition(rearCursor.toAnchor());
        if (frontPosition == null || rearPosition == null) {
            return null;
        }

        Vec3 centerPosition = frontPosition.add(rearPosition).scale(0.5);
        Vec3 bodyAxis = frontPosition.subtract(rearPosition);
        if (bodyAxis.lengthSqr() <= 1.0e-9) {
            bodyAxis = train.getRailDirection();
        }

        return couplerPose(centerPosition, bodyAxis, couplerEnd);
    }

    private Vec3 sampleAnchorPosition(RailAnchor anchor) {
        if (anchor == null) {
            return null;
        }

        RailSegment segment = anchor.railSegment();
        RailTrace trace = RailTrace.build(segment, RailTrace.sampleCount(segment));
        return trace.sampleAtDistance(anchor.distanceAlong()).position();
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
