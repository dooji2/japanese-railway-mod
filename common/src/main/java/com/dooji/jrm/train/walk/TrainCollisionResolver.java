package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class TrainCollisionResolver {
    private static final double supportEdgeTolerance = 0.2;
    private static final double maxStepUpHeight = 0.45;
    private static final double rampEndThreshold = 0.15;

    private TrainCollisionResolver() {
    }

    public static MoveResult tryMove(LocalBody beforeMoveBody, Vec3 movementDelta, TrainCollisionContext trainCollisionContext) {
        Collision beforeMoveCollision = findCollisionSurface(trainCollisionContext, beforeMoveBody, beforeMoveBody.feetPos().y, null);
        LocalBody beforeMoveBodyValidated = beforeMoveCollision != null ? beforeMoveBody.withFeetY(beforeMoveCollision.y()) : beforeMoveBody;

        MoveResultAttempt moveResult = moveAsMuchAsPossible(beforeMoveBodyValidated, movementDelta, trainCollisionContext, beforeMoveCollision);
        if (moveResult.mountState() == MountState.UNMOUNT) {
            return new MoveResult(moveResult.body(), null, MountState.UNMOUNT, moveResult.doorway());
        } else {
            return moveResultStay(moveResult.body(), moveResult.collision());
        }
    }

    public static Collision findCollisionSurface(TrainCollisionContext trainCollisionContext, LocalBody body, double referenceY) {
        return findCollisionSurface(trainCollisionContext, body, referenceY, null);
    }

    public static Collision findCollisionSurface(TrainCollisionContext trainCollisionContext, LocalBody body, double referenceY, Collision previousCollision) {
        TrainDoorway openDoorwayCollision = openDoorwayAtBody(trainCollisionContext, body);
        Collision standableSurface = findRampAndFloorCollisionSurface(trainCollisionContext, body.feetPos(), body.width(), referenceY, previousCollision);
        if (standableSurface != null) {
            return standableSurface;
        }

        if (openDoorwayCollision != null) {
            Collision doorwayCollision = findDoorwayAndFloorCollisions(trainCollisionContext, body, openDoorwayCollision, referenceY, previousCollision);
            if (doorwayCollision != null) {
                return doorwayCollision;
            }
        }

        return standableSurface;
    }

    public static TrainDoorway openDoorwayAtBody(TrainCollisionContext trainCollisionContext, LocalBody body) {
        AABB bodyBounds = body.bounds();
        for (TrainDoorway doorway : trainCollisionContext.doorways()) {
            if (trainCollisionContext.isDoorOpen(doorway)
                    && (doorwayContainsBody(doorway, body) || intersects(bodyBounds, doorway.asBox().bounds()))) {
                return doorway;
            }
        }

        return null;
    }

    private static MoveResult moveResultStay(LocalBody body, Collision collision) {
        return new MoveResult(body, collision, MountState.STAY_MOUNTED, null);
    }

    private static MoveResultAttempt moveAsMuchAsPossible(LocalBody beforeMoveBody, Vec3 movementDelta, TrainCollisionContext trainCollisionContext, Collision originalCollision) {
        Vec3 horizontalMovementDelta = new Vec3(movementDelta.x, 0.0, movementDelta.z);
        if (horizontalMovementDelta.lengthSqr() <= 1.0e-12) { // Not moving
            Collision collision = findCollisionSurface(trainCollisionContext, beforeMoveBody, beforeMoveBody.feetPos().y, originalCollision);
            return MoveResultAttempt.mounted(beforeMoveBody.withFeetY(collision != null ? collision.y() : beforeMoveBody.feetPos().y), collision != null ? collision : originalCollision);
        }

        int checkCount = Math.max(1, (int) Math.ceil(horizontalMovementDelta.length() / 0.08));
        Vec3 checkDelta = horizontalMovementDelta.scale(1.0 / checkCount);
        LocalBody newBody = beforeMoveBody;
        Collision newCollision = originalCollision;

        for (int i = 0; i < checkCount; i++) {
            MoveResultAttempt moveInterpolateResult = moveInterpolatedStep(newBody, checkDelta, trainCollisionContext, newCollision);
            if (moveInterpolateResult.mountState() == MountState.UNMOUNT) {
                return moveInterpolateResult;
            }

            newBody = moveInterpolateResult.body();
            newCollision = moveInterpolateResult.collision();
        }

        return MoveResultAttempt.mounted(newBody, newCollision);
    }

    private static MoveResultAttempt moveInterpolatedStep(LocalBody body, Vec3 delta, TrainCollisionContext trainCollisionContext, Collision fallbackCollision) {
        boolean xFirst = Math.abs(delta.x) >= Math.abs(delta.z);
        MoveResultAttempt moveFirstAxis = tryMoveToAxis(body, xFirst ? new Vec3(delta.x, 0.0, 0.0) : new Vec3(0.0, 0.0, delta.z), trainCollisionContext, fallbackCollision);
        if (moveFirstAxis.mountState() == MountState.UNMOUNT) {
            return moveFirstAxis;
        }

        MoveResultAttempt moveSecondAxis = tryMoveToAxis(moveFirstAxis.body(), xFirst ? new Vec3(0.0, 0.0, delta.z) : new Vec3(delta.x, 0.0, 0.0), trainCollisionContext, moveFirstAxis.collision());
        if (moveSecondAxis.mountState() == MountState.UNMOUNT) {
            return moveSecondAxis;
        }

        return moveSecondAxis;
    }

    private static MoveResultAttempt tryMoveToAxis(LocalBody bodyBeforeMove, Vec3 delta, TrainCollisionContext trainCollisionContext, Collision fallbackCollision) {
        if (delta.lengthSqr() <= 1.0e-12) {
            return MoveResultAttempt.mounted(bodyBeforeMove, fallbackCollision);
        }

        Vec3 attemptedFeet = bodyBeforeMove.feetPos().add(delta);
        LocalBody attemptedBody = bodyBeforeMove.withFeetPos(attemptedFeet);
        Collision attemptedCollision = findCollisionSurface(trainCollisionContext, attemptedBody, bodyBeforeMove.feetPos().y, fallbackCollision);
        if (attemptedCollision == null) {
            TrainDoorway doorway = findOpenDoorwayForExit(trainCollisionContext, bodyBeforeMove, attemptedBody);
            if (doorway != null) {
                return MoveResultAttempt.unmounted(bodyBeforeMove.withFeetPos(attemptedFeet), doorway);
            }

            return MoveResultAttempt.mounted(bodyBeforeMove, fallbackCollision);
        }

        if (attemptedCollision.type() == Collision.Type.RAMP
                && attemptedCollision.y() - bodyBeforeMove.feetPos().y > maxStepUpHeight) {
            return MoveResultAttempt.mounted(bodyBeforeMove, fallbackCollision);
        }

        LocalBody supportedAttemptedBody = attemptedBody.withFeetY(attemptedCollision.y());
        LocalBody newBody = resolveSolids(supportedAttemptedBody, trainCollisionContext);
        if (intersectsAnySolid(newBody, trainCollisionContext)) {
            return MoveResultAttempt.mounted(bodyBeforeMove, fallbackCollision);
        }

        Collision newCollision = findCollisionSurface(trainCollisionContext, newBody, attemptedCollision.y(), attemptedCollision);
        if (newCollision == null) {
            return MoveResultAttempt.mounted(bodyBeforeMove, fallbackCollision);
        }

        return MoveResultAttempt.mounted(newBody.withFeetY(newCollision.y()), newCollision);
    }

    private static Collision findDoorwayAndFloorCollisions(TrainCollisionContext trainCollisionContext, LocalBody body, TrainDoorway doorway, double referenceY, Collision previousCollision) {
        TrainCollisionBox doorwayCollisionBox = doorway.asBox();
        Collision bestCollision = null;
        double bestDistance = Double.POSITIVE_INFINITY;

        for (TrainRamp ramp : trainCollisionContext.ramps()) {
            if (!overlapsXZ(doorwayCollisionBox, ramp.min(), ramp.max())) {
                continue;
            }

            Vec3 sampleFeet = sampleDoorwayFeet(body.feetPos(), doorwayCollisionBox, ramp.min(), ramp.max());
            double y = ramp.supportHeightAt(sampleFeet);
            if (!canUseRamp(ramp, previousCollision, referenceY, y)) {
                continue;
            }

            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestCollision = new Collision(ramp.id(), Collision.Type.RAMP, y);
            }
        }

        for (TrainCollisionBox floor : trainCollisionContext.floors()) {
            if (!overlapsXZ(doorwayCollisionBox, floor.min(), floor.max())) {
                continue;
            }

            Vec3 sampleFeet = sampleDoorwayFeet(body.feetPos(), doorwayCollisionBox, floor.min(), floor.max());
            if (!canUseFloorFromRamp(trainCollisionContext, floor, sampleFeet, previousCollision)) {
                continue;
            }

            double y = floor.max().y;
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestCollision = new Collision(floor.id(), Collision.Type.FLOOR, y);
            }
        }

        return bestCollision;
    }

    private static Collision findRampAndFloorCollisionSurface(TrainCollisionContext trainCollisionContext, Vec3 feet, double width, double referenceY, Collision previousCollision) {
        Collision bestCollision = null;
        double bestDistance = Double.POSITIVE_INFINITY;

        for (TrainRamp ramp : trainCollisionContext.ramps()) {
            double y = ramp.supportHeightAt(feet);
            boolean rampAllowed = canUseRamp(ramp, previousCollision, referenceY, y);
            if (!rampAllowed) {
                continue;
            }

            boolean insideRamp = footprintInsideRamp(ramp, feet, width);
            if (!insideRamp && !(previousCollision != null && previousCollision.type() != Collision.Type.RAMP && footprintTransitionInsideRamp(ramp, feet, width))) {
                continue;
            }

            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestCollision = new Collision(ramp.id(), Collision.Type.RAMP, y);
            }
        }

        if (bestCollision != null && bestCollision.type() == Collision.Type.RAMP) {
            return bestCollision;
        }

        for (TrainCollisionBox floor : trainCollisionContext.floors()) {
            boolean floorAllowed = canUseFloorFromRamp(trainCollisionContext, floor, feet, previousCollision);
            if (!floorAllowed) {
                continue;
            }

            boolean insideFloor = footprintInsideBox(floor, feet, width);
            if (!insideFloor && !(previousCollision != null && previousCollision.type() == Collision.Type.RAMP && footprintTransitionInsideFloor(trainCollisionContext, floor, feet, width, previousCollision))) {
                continue;
            }

            double y = floor.max().y;
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestCollision = new Collision(floor.id(), Collision.Type.FLOOR, y);
            }
        }

        return bestCollision;
    }

    private static boolean canUseRamp(TrainRamp ramp, Collision previousCollision, double referenceY, double rampY) {
        if (previousCollision == null) {
            return true;
        }

        if (previousCollision.type() == Collision.Type.RAMP) {
            return previousCollision.id().equals(ramp.id());
        }

        if (Math.abs(rampY - referenceY) <= 1.0e-6) {
            return true;
        }

        if (rampY > referenceY) {
            return ramp.fromFloorId().isEmpty() || previousCollision.id().equals(ramp.fromFloorId());
        }

        return ramp.toFloorId().isEmpty() || previousCollision.id().equals(ramp.toFloorId());
    }

    private static boolean canUseFloorFromRamp(TrainCollisionContext trainCollisionContext, TrainCollisionBox floor, Vec3 feet, Collision previousCollision) {
        if (previousCollision == null || previousCollision.type() != Collision.Type.RAMP) {
            return true;
        }

        TrainRamp ramp = rampById(trainCollisionContext, previousCollision.id());
        if (ramp == null) {
            return true;
        }

        double start = ramp.axis() == TrainRamp.Axis.X ? ramp.min().x : ramp.min().z;
        double end = ramp.axis() == TrainRamp.Axis.X ? ramp.max().x : ramp.max().z;
        double value = ramp.axis() == TrainRamp.Axis.X ? feet.x : feet.z;
        double range = end - start;
        double progress = Math.abs(range) <= 1.0e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, (value - start) / range));
        if (progress <= rampEndThreshold) {
            return ramp.fromFloorId().isEmpty() || floor.id().equals(ramp.fromFloorId());
        }

        if (progress >= 1.0 - rampEndThreshold) {
            return ramp.toFloorId().isEmpty() || floor.id().equals(ramp.toFloorId());
        }

        return false;
    }

    private static boolean footprintInsideBox(TrainCollisionBox box, Vec3 feet, double width) {
        double radius = width * 0.5;
        return footprintContainsAxis(box.min().x, box.max().x, feet.x, radius, supportEdgeTolerance) && footprintContainsAxis(box.min().z, box.max().z, feet.z, radius, supportEdgeTolerance);
    }

    private static boolean footprintInsideRamp(TrainRamp ramp, Vec3 feet, double width) {
        double radius = width * 0.5;
        return footprintContainsAxis(ramp.min().x, ramp.max().x, feet.x, radius, supportEdgeTolerance) && footprintContainsAxis(ramp.min().z, ramp.max().z, feet.z, radius, supportEdgeTolerance);
    }

    private static boolean footprintTransitionInsideRamp(TrainRamp ramp, Vec3 feet, double width) {
        double radius = width * 0.5;
        if (ramp.axis() == TrainRamp.Axis.X) {
            return footprintOverlapsAxis(ramp.min().x, ramp.max().x, feet.x, radius, supportEdgeTolerance) && footprintContainsAxis(ramp.min().z, ramp.max().z, feet.z, radius, supportEdgeTolerance);
        }

        return footprintContainsAxis(ramp.min().x, ramp.max().x, feet.x, radius, supportEdgeTolerance) && footprintOverlapsAxis(ramp.min().z, ramp.max().z, feet.z, radius, supportEdgeTolerance);
    }

    private static boolean footprintTransitionInsideFloor(TrainCollisionContext trainCollisionContext, TrainCollisionBox floor, Vec3 feet, double width, Collision previousCollision) {
        TrainRamp ramp = previousCollision == null ? null : rampById(trainCollisionContext, previousCollision.id());
        if (ramp == null) {
            return false;
        }

        double radius = width * 0.5;
        if (ramp.axis() == TrainRamp.Axis.X) {
            return footprintOverlapsAxis(floor.min().x, floor.max().x, feet.x, radius, supportEdgeTolerance) && footprintContainsAxis(floor.min().z, floor.max().z, feet.z, radius, supportEdgeTolerance);
        }

        return footprintContainsAxis(floor.min().x, floor.max().x, feet.x, radius, supportEdgeTolerance) && footprintOverlapsAxis(floor.min().z, floor.max().z, feet.z, radius, supportEdgeTolerance);
    }

    private static boolean footprintContainsAxis(double min, double max, double center, double radius, double tolerance) {
        return center - radius >= min - tolerance && center + radius <= max + tolerance;
    }

    private static boolean footprintOverlapsAxis(double min, double max, double center, double radius, double tolerance) {
        return center + radius > min - tolerance && center - radius < max + tolerance;
    }

    private static TrainRamp rampById(TrainCollisionContext trainCollisionContext, String rampId) {
        if (trainCollisionContext == null || rampId == null || rampId.isBlank()) {
            return null;
        }

        for (TrainRamp ramp : trainCollisionContext.ramps()) {
            if (ramp.id().equals(rampId)) {
                return ramp;
            }
        }

        return null;
    }

    private static boolean overlapsXZ(TrainCollisionBox box, Vec3 otherMin, Vec3 otherMax) {
        return box.max().x > otherMin.x && box.min().x < otherMax.x
                && box.max().z > otherMin.z && box.min().z < otherMax.z;
    }

    private static Vec3 sampleDoorwayFeet(Vec3 feet, TrainCollisionBox doorwayBox, Vec3 supportMin, Vec3 supportMax) {
        double minX = Math.max(doorwayBox.min().x, supportMin.x);
        double maxX = Math.min(doorwayBox.max().x, supportMax.x);
        double minZ = Math.max(doorwayBox.min().z, supportMin.z);
        double maxZ = Math.min(doorwayBox.max().z, supportMax.z);
        double x = clamp(feet.x, minX, maxX);
        double z = clamp(feet.z, minZ, maxZ);
        return new Vec3(x, feet.y, z);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static TrainDoorway findOpenDoorwayForExit(TrainCollisionContext trainCollisionContext, LocalBody previousBody, LocalBody attemptedBody) {
        if (trainCollisionContext == null || previousBody == null || attemptedBody == null) {
            return null;
        }

        Vec3 previousFeet = previousBody.feetPos();
        Vec3 attemptedFeet = attemptedBody.feetPos();
        for (TrainDoorway doorway : trainCollisionContext.doorways()) {
            if (!trainCollisionContext.isDoorOpen(doorway)) {
                continue;
            }

            AABB bounds = expandedDoorwayBounds(doorway, 0.3);
            boolean previousTouches = intersects(previousBody.bounds(), bounds) || contains(bounds, previousFeet);
            boolean attemptedTouches = intersects(attemptedBody.bounds(), bounds) || contains(bounds, attemptedFeet);
            if (!previousTouches && !attemptedTouches && !segmentIntersects(bounds, previousFeet, attemptedFeet)) {
                continue;
            }

            if (!movesTowardExterior(doorway, previousFeet, attemptedFeet)) {
                continue;
            }

            if (crossesExteriorPlane(doorway, attemptedBody)) {
                return doorway;
            }
        }

        return null;
    }

    private static LocalBody resolveSolids(LocalBody body, TrainCollisionContext trainCollisionContext) {
        LocalBody resolved = body;
        for (int i = 0; i < 4; i++) {
            boolean moved = false;
            for (TrainCollisionBox solid : trainCollisionContext.solids()) {
                AABB bodyBounds = resolved.bounds();
                AABB solidBounds = solid.bounds();
                if (!intersects(bodyBounds, solidBounds)) {
                    continue;
                }

                Vec3 push = horizontalPushOut(bodyBounds, solidBounds);
                if (push.lengthSqr() <= 1.0e-12) {
                    continue;
                }

                resolved = resolved.withFeetPos(resolved.feetPos().add(push));
                moved = true;
            }

            if (!moved) {
                break;
            }
        }

        return resolved;
    }

    private static boolean intersectsAnySolid(LocalBody body, TrainCollisionContext trainCollisionContext) {
        AABB bodyBounds = body.bounds();
        for (TrainCollisionBox solid : trainCollisionContext.solids()) {
            if (intersects(bodyBounds, solid.bounds())) {
                return true;
            }
        }

        return false;
    }

    private static boolean intersects(AABB first, AABB second) {
        return first.maxX > second.minX && first.minX < second.maxX
                && first.maxY > second.minY && first.minY < second.maxY
                && first.maxZ > second.minZ && first.minZ < second.maxZ;
    }

    private static boolean contains(AABB box, Vec3 point) {
        return point.x >= box.minX && point.x <= box.maxX
                && point.y >= box.minY && point.y <= box.maxY
                && point.z >= box.minZ && point.z <= box.maxZ;
    }

    private static AABB expandedDoorwayBounds(TrainDoorway doorway, double radius) {
        TrainCollisionBox box = doorway.asBox();
        return new AABB(
                box.min().x - radius,
                box.min().y - 0.75,
                box.min().z - radius,
                box.max().x + radius,
                box.max().y + 0.75,
                box.max().z + radius
        );
    }

    private static boolean doorwayContainsBody(TrainDoorway doorway, LocalBody body) {
        if (doorway == null || body == null) {
            return false;
        }

        TrainCollisionBox box = doorway.asBox();
        Vec3 feet = body.feetPos();
        if (containsDoorwayPoint(box, feet)) {
            return true;
        }

        if (containsDoorwayPoint(box, feet.add(0.0, body.height() * 0.5, 0.0))) {
            return true;
        }

        return containsDoorwayPoint(box, feet.add(0.0, body.height() * 0.9, 0.0));
    }

    private static boolean containsDoorwayPoint(TrainCollisionBox box, Vec3 point) {
        if (box == null || point == null) {
            return false;
        }

        return point.x >= box.min().x && point.x <= box.max().x
                && point.y >= box.min().y - 0.75 && point.y <= box.max().y + 0.75
                && point.z >= box.min().z && point.z <= box.max().z;
    }

    private static boolean crossesExteriorPlane(TrainDoorway doorway, LocalBody body) {
        TrainCollisionBox box = doorway.asBox();
        double outwardDirectionX = exteriorDirectionX(box);
        double planeX = outwardDirectionX < 0.0 ? box.min().x : box.max().x;
        double leadingEdgeX = body.feetPos().x + outwardDirectionX * body.width() * 0.5;
        return (leadingEdgeX - planeX) * outwardDirectionX > 1.0e-6;
    }

    private static boolean movesTowardExterior(TrainDoorway doorway, Vec3 previousFeet, Vec3 attemptedFeet) {
        TrainCollisionBox box = doorway.asBox();
        double outwardDirectionX = exteriorDirectionX(box);
        return (attemptedFeet.x - previousFeet.x) * outwardDirectionX > 1.0e-8;
    }

    private static double exteriorDirectionX(TrainCollisionBox box) {
        double centerX = (box.min().x + box.max().x) * 0.5;
        return centerX < 0.0 ? -1.0 : 1.0;
    }

    private static boolean segmentIntersects(AABB box, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        double tMin = 0.0;
        double tMax = 1.0;

        double[] xRange = clipSegmentAxis(start.x, delta.x, box.minX, box.maxX, tMin, tMax);
        if (xRange == null) {
            return false;
        }

        tMin = xRange[0];
        tMax = xRange[1];
        double[] yRange = clipSegmentAxis(start.y, delta.y, box.minY, box.maxY, tMin, tMax);
        if (yRange == null) {
            return false;
        }

        tMin = yRange[0];
        tMax = yRange[1];
        return clipSegmentAxis(start.z, delta.z, box.minZ, box.maxZ, tMin, tMax) != null;
    }

    private static double[] clipSegmentAxis(double start, double delta, double min, double max, double tMin, double tMax) {
        if (Math.abs(delta) <= 1.0e-12) {
            return start >= min && start <= max ? new double[]{tMin, tMax} : null;
        }

        double t1 = (min - start) / delta;
        double t2 = (max - start) / delta;
        if (t1 > t2) {
            double swap = t1;
            t1 = t2;
            t2 = swap;
        }

        tMin = Math.max(tMin, t1);
        tMax = Math.min(tMax, t2);
        return tMin <= tMax ? new double[]{tMin, tMax} : null;
    }

    private static Vec3 horizontalPushOut(AABB body, AABB solid) {
        double pushMinX = solid.minX - body.maxX;
        double pushMaxX = solid.maxX - body.minX;
        double pushX = Math.abs(pushMinX) <= Math.abs(pushMaxX) ? pushMinX : pushMaxX;

        double pushMinZ = solid.minZ - body.maxZ;
        double pushMaxZ = solid.maxZ - body.minZ;
        double pushZ = Math.abs(pushMinZ) <= Math.abs(pushMaxZ) ? pushMinZ : pushMaxZ;

        if (Math.abs(pushX) <= Math.abs(pushZ)) {
            return new Vec3(pushX, 0.0, 0.0);
        }

        return new Vec3(0.0, 0.0, pushZ);
    }

    public static final class TrainCollisionContext {
        private final TrainEntity train;
        private final TrainCollisionArea collisions;

        public TrainCollisionContext(TrainEntity train, TrainCollisionArea collisions) {
            this.train = train;
            this.collisions = collisions == null ? TrainCollisionArea.EMPTY : collisions;
        }

        public List<TrainCollisionBox> floors() {
            return collisions.floors();
        }

        public List<TrainCollisionBox> solids() {
            return collisions.solids();
        }

        public List<TrainDoorway> doorways() {
            return collisions.doorways();
        }

        public List<TrainRamp> ramps() {
            return collisions.ramps();
        }

        public boolean isDoorOpen(TrainDoorway doorway) {
            if (train == null || doorway == null) {
                return false;
            }

            return switch (doorway.side()) {
                case LEFT -> train.control().getDoorLeftProgress() >= 0.95;
                case RIGHT -> train.control().getDoorRightProgress() >= 0.95;
                case BOTH -> train.control().getDoorLeftProgress() >= 0.95 || train.control().getDoorRightProgress() >= 0.95;
                case NONE -> false;
            };
        }
    }

    public enum MountState {
        STAY_MOUNTED,
        UNMOUNT
    }

    public record Collision(String id, Type type, double y) {
        public enum Type {
            FLOOR,
            RAMP,
            DOORWAY
        }
    }

    public record LocalBody(Vec3 feetPos, double width, double height) {
        public static final LocalBody ZERO = new LocalBody(Vec3.ZERO, 0.6, 1.8);

        public LocalBody {
            if (feetPos == null) {
                feetPos = Vec3.ZERO;
            }

            if (!Double.isFinite(width) || width <= 0.0) {
                width = 0.6;
            }

            if (!Double.isFinite(height) || height <= 0.0) {
                height = 1.8;
            }
        }

        public LocalBody withFeetPos(Vec3 nextFeet) {
            return new LocalBody(nextFeet, width, height);
        }

        public LocalBody withFeetY(double y) {
            return withFeetPos(new Vec3(feetPos.x, y, feetPos.z));
        }

        public AABB bounds() {
            double radius = width * 0.5;
            return new AABB(feetPos.x - radius, feetPos.y, feetPos.z - radius, feetPos.x + radius, feetPos.y + height, feetPos.z + radius);
        }
    }

    public record MoveResult(LocalBody body, Collision collision, MountState mountState, TrainDoorway doorway) {
    }

    private record MoveResultAttempt(LocalBody body, Collision collision, MountState mountState, TrainDoorway doorway) {
        static MoveResultAttempt mounted(LocalBody body, Collision collision) {
            return new MoveResultAttempt(body, collision, MountState.STAY_MOUNTED, null);
        }

        static MoveResultAttempt unmounted(LocalBody body, TrainDoorway doorway) {
            return new MoveResultAttempt(body, null, MountState.UNMOUNT, doorway);
        }
    }
}
