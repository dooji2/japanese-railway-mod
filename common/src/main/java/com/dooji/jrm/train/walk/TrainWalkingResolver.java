package com.dooji.jrm.train.walk;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class TrainWalkingResolver {
    private TrainWalkingResolver() {
    }

    public static Result resolve(LocalBody previousBody, Vec3 attemptedLocalDelta, Space space) {
        if (previousBody == null) {
            previousBody = LocalBody.ZERO;
        }

        if (attemptedLocalDelta == null) {
            attemptedLocalDelta = Vec3.ZERO;
        }

        if (space == null) {
            space = new Space(null, TrainWalkableDefinition.EMPTY);
        }

        Support previousSupport = findSupport(space, previousBody, previousBody.feet().y);
        LocalBody lastValidBody = previousSupport.isSupported() ? previousBody.withFeetY(previousSupport.y()) : previousBody;

        MoveResult moved = moveWithSliding(lastValidBody, attemptedLocalDelta, space, previousSupport);
        if (moved.decision() == Decision.DETACH) {
            return new Result(moved.body(), Support.none(), Decision.DETACH, moved.doorway());
        }

        return stay(moved.body(), moved.support());
    }

    public static Support findSupport(Space space, LocalBody body, double referenceY) {
        if (body == null) {
            body = LocalBody.ZERO;
        }

        if (space == null) {
            space = new Space(null, TrainWalkableDefinition.EMPTY);
        }

        TrainWalkableDoorway doorway = openDoorwayAtBody(space, body);
        Support support = findSupport(space, body.feet(), body.width(), referenceY);
        if (support.isSupported()) {
            if (doorway != null) {
                return new Support(doorway.id(), Support.Type.DOORWAY, support.y());
            }

            return support;
        }

        if (doorway != null) {
            Support doorwaySupport = findDoorwaySupport(space, body, doorway, referenceY);
            if (doorwaySupport.isSupported()) {
                return doorwaySupport;
            }
        }

        return support;
    }

    private static Support findDoorwaySupport(Space space, LocalBody body, TrainWalkableDoorway doorway, double referenceY) {
        TrainWalkableBox doorwayBox = doorway.asBox();
        Support best = Support.none();
        double bestDistance = Double.POSITIVE_INFINITY;

        for (TrainWalkableRamp ramp : space.ramps()) {
            if (!overlapsXZ(doorwayBox, ramp.min(), ramp.max())) {
                continue;
            }

            Vec3 sampleFeet = sampleDoorwayFeet(body.feet(), doorwayBox, ramp.min(), ramp.max());
            double y = ramp.supportHeightAt(sampleFeet);
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Support(doorway.id(), Support.Type.DOORWAY, y);
            }
        }

        for (TrainWalkableBox floor : space.floors()) {
            if (!overlapsXZ(doorwayBox, floor.min(), floor.max())) {
                continue;
            }

            double y = floor.max().y;
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Support(doorway.id(), Support.Type.DOORWAY, y);
            }
        }

        return best;
    }

    public static TrainWalkableDoorway openDoorwayAtBody(Space space, LocalBody body) {
        if (space == null || body == null) {
            return null;
        }

        AABB bodyBounds = body.bounds();
        for (TrainWalkableDoorway candidate : space.doorways()) {
            if (space.doorOpen(candidate)
                    && (doorwayContainsBody(candidate, body) || intersects(bodyBounds, candidate.asBox().bounds()))) {
                return candidate;
            }
        }

        return null;
    }

    private static Result stay(LocalBody body, Support support) {
        return new Result(body, support == null ? Support.none() : support, Decision.STAY_ATTACHED, null);
    }

    private static MoveResult moveWithSliding(LocalBody body, Vec3 attemptedLocalDelta, Space space, Support fallbackSupport) {
        Vec3 horizontalDelta = new Vec3(attemptedLocalDelta.x, 0.0, attemptedLocalDelta.z);
        if (horizontalDelta.lengthSqr() <= 1.0e-12) {
            Support support = findSupport(space, body, body.feet().y);
            return MoveResult.attached(body.withFeetY(support.isSupported() ? support.y() : body.feet().y), support.isSupported() ? support : fallbackSupport);
        }

        int steps = Math.max(1, (int) Math.ceil(horizontalDelta.length() / 0.08));
        Vec3 stepDelta = horizontalDelta.scale(1.0 / steps);
        LocalBody current = body;
        Support currentSupport = fallbackSupport;

        for (int i = 0; i < steps; i++) {
            MoveResult step = moveStep(current, stepDelta, space, currentSupport);
            if (step.decision() == Decision.DETACH) {
                return step;
            }

            current = step.body();
            currentSupport = step.support();
        }

        return MoveResult.attached(current, currentSupport);
    }

    private static MoveResult moveStep(LocalBody body, Vec3 delta, Space space, Support fallbackSupport) {
        boolean xFirst = Math.abs(delta.x) >= Math.abs(delta.z);
        MoveResult first = tryAxis(body, xFirst ? new Vec3(delta.x, 0.0, 0.0) : new Vec3(0.0, 0.0, delta.z), space, fallbackSupport);
        if (first.decision() == Decision.DETACH) {
            return first;
        }

        MoveResult second = tryAxis(first.body(), xFirst ? new Vec3(0.0, 0.0, delta.z) : new Vec3(delta.x, 0.0, 0.0), space, first.support());
        if (second.decision() == Decision.DETACH) {
            return second;
        }

        return second;
    }

    private static MoveResult tryAxis(LocalBody body, Vec3 delta, Space space, Support fallbackSupport) {
        if (delta.lengthSqr() <= 1.0e-12) {
            return MoveResult.attached(body, fallbackSupport);
        }

        Vec3 attemptedFeet = body.feet().add(delta);
        LocalBody attemptedBody = body.withFeet(attemptedFeet);
        Support attemptedSupport = findSupport(space, attemptedBody, body.feet().y);
        if (!attemptedSupport.isSupported()) {
            TrainWalkableDoorway doorway = openDoorwayForExit(space, body, attemptedBody);
            if (doorway != null) {
                return MoveResult.detached(body.withFeet(attemptedFeet), doorway);
            }

            return MoveResult.attached(body, fallbackSupport);
        }

        LocalBody supportedAttemptedBody = attemptedBody.withFeetY(attemptedSupport.y());
        LocalBody resolvedBody = resolveSolids(supportedAttemptedBody, space);
        if (intersectsAnySolid(resolvedBody, space)) {
            return MoveResult.attached(body, fallbackSupport);
        }

        Support resolvedSupport = findSupport(space, resolvedBody, attemptedSupport.y());
        if (!resolvedSupport.isSupported()) {
            return MoveResult.attached(body, fallbackSupport);
        }

        return MoveResult.attached(resolvedBody.withFeetY(resolvedSupport.y()), resolvedSupport);
    }

    private static Support findSupport(Space space, Vec3 feet, double width, double referenceY) {
        Support best = Support.none();
        double bestDistance = Double.POSITIVE_INFINITY;

        for (TrainWalkableRamp ramp : space.ramps()) {
            if (!footprintInsideRamp(ramp, feet, width)) {
                continue;
            }

            double y = ramp.supportHeightAt(feet);
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Support(ramp.id(), Support.Type.RAMP, y);
            }
        }

        for (TrainWalkableBox floor : space.floors()) {
            if (!footprintInsideBox(floor, feet, width)) {
                continue;
            }

            double y = floor.max().y;
            double distance = Math.abs(y - referenceY);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new Support(floor.id(), Support.Type.FLOOR, y);
            }
        }

        return best;
    }

    private static boolean footprintInsideBox(TrainWalkableBox box, Vec3 feet, double width) {
        double radius = width * 0.5;
        return box.containsXZ(new Vec3(feet.x - radius, feet.y, feet.z - radius))
                && box.containsXZ(new Vec3(feet.x + radius, feet.y, feet.z - radius))
                && box.containsXZ(new Vec3(feet.x - radius, feet.y, feet.z + radius))
                && box.containsXZ(new Vec3(feet.x + radius, feet.y, feet.z + radius));
    }

    private static boolean footprintInsideRamp(TrainWalkableRamp ramp, Vec3 feet, double width) {
        double radius = width * 0.5;
        return ramp.containsXZ(new Vec3(feet.x - radius, feet.y, feet.z - radius))
                && ramp.containsXZ(new Vec3(feet.x + radius, feet.y, feet.z - radius))
                && ramp.containsXZ(new Vec3(feet.x - radius, feet.y, feet.z + radius))
                && ramp.containsXZ(new Vec3(feet.x + radius, feet.y, feet.z + radius));
    }

    private static boolean overlapsXZ(TrainWalkableBox box, Vec3 otherMin, Vec3 otherMax) {
        return box.max().x > otherMin.x && box.min().x < otherMax.x
                && box.max().z > otherMin.z && box.min().z < otherMax.z;
    }

    private static Vec3 sampleDoorwayFeet(Vec3 feet, TrainWalkableBox doorwayBox, Vec3 supportMin, Vec3 supportMax) {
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

    private static TrainWalkableDoorway openDoorwayForExit(Space space, LocalBody previousBody, LocalBody attemptedBody) {
        if (space == null || previousBody == null || attemptedBody == null) {
            return null;
        }

        Vec3 previousFeet = previousBody.feet();
        Vec3 attemptedFeet = attemptedBody.feet();
        for (TrainWalkableDoorway doorway : space.doorways()) {
            if (!space.doorOpen(doorway)) {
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

    private static LocalBody resolveSolids(LocalBody body, Space space) {
        LocalBody resolved = body;
        for (int i = 0; i < 4; i++) {
            boolean moved = false;
            for (TrainWalkableBox solid : space.solids()) {
                AABB bodyBounds = resolved.bounds();
                AABB solidBounds = solid.bounds();
                if (!intersects(bodyBounds, solidBounds)) {
                    continue;
                }

                Vec3 push = horizontalPushOut(bodyBounds, solidBounds);
                if (push.lengthSqr() <= 1.0e-12) {
                    continue;
                }

                resolved = resolved.withFeet(resolved.feet().add(push));
                moved = true;
            }

            if (!moved) {
                break;
            }
        }

        return resolved;
    }

    private static boolean intersectsAnySolid(LocalBody body, Space space) {
        AABB bodyBounds = body.bounds();
        for (TrainWalkableBox solid : space.solids()) {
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

    private static AABB expandedDoorwayBounds(TrainWalkableDoorway doorway, double radius) {
        TrainWalkableBox box = doorway.asBox();
        return new AABB(
                box.min().x - radius,
                box.min().y - 0.75,
                box.min().z - radius,
                box.max().x + radius,
                box.max().y + 0.75,
                box.max().z + radius
        );
    }

    private static boolean doorwayContainsBody(TrainWalkableDoorway doorway, LocalBody body) {
        if (doorway == null || body == null) {
            return false;
        }

        TrainWalkableBox box = doorway.asBox();
        Vec3 feet = body.feet();
        if (containsDoorwayPoint(box, feet)) {
            return true;
        }

        if (containsDoorwayPoint(box, feet.add(0.0, body.height() * 0.5, 0.0))) {
            return true;
        }

        return containsDoorwayPoint(box, feet.add(0.0, body.height() * 0.9, 0.0));
    }

    private static boolean containsDoorwayPoint(TrainWalkableBox box, Vec3 point) {
        if (box == null || point == null) {
            return false;
        }

        return point.x >= box.min().x && point.x <= box.max().x
                && point.y >= box.min().y - 0.75 && point.y <= box.max().y + 0.75
                && point.z >= box.min().z && point.z <= box.max().z;
    }

    private static boolean crossesExteriorPlane(TrainWalkableDoorway doorway, LocalBody body) {
        TrainWalkableBox box = doorway.asBox();
        double outwardDirectionX = exteriorDirectionX(box);
        double planeX = outwardDirectionX < 0.0 ? box.min().x : box.max().x;
        double leadingEdgeX = body.feet().x + outwardDirectionX * body.width() * 0.5;
        return (leadingEdgeX - planeX) * outwardDirectionX > 1.0e-6;
    }

    private static boolean movesTowardExterior(TrainWalkableDoorway doorway, Vec3 previousFeet, Vec3 attemptedFeet) {
        TrainWalkableBox box = doorway.asBox();
        double outwardDirectionX = exteriorDirectionX(box);
        return (attemptedFeet.x - previousFeet.x) * outwardDirectionX > 1.0e-8;
    }

    private static double exteriorDirectionX(TrainWalkableBox box) {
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

    public static final class Space {
        private final TrainEntity train;
        private final TrainWalkableDefinition definition;

        public Space(TrainEntity train, TrainWalkableDefinition definition) {
            this.train = train;
            this.definition = definition == null ? TrainWalkableDefinition.EMPTY : definition;
        }

        public List<TrainWalkableBox> floors() {
            return definition.floors();
        }

        public List<TrainWalkableBox> solids() {
            return definition.solids();
        }

        public List<TrainWalkableDoorway> doorways() {
            return definition.doorways();
        }

        public List<TrainWalkableRamp> ramps() {
            return definition.ramps();
        }

        public boolean doorOpen(TrainWalkableDoorway doorway) {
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

    public enum Decision {
        STAY_ATTACHED,
        DETACH
    }

    public record Support(String id, Type type, double y) {
        public static Support none() {
            return new Support("", Type.NONE, Double.NaN);
        }

        public boolean isSupported() {
            return type != Type.NONE && Double.isFinite(y);
        }

        public enum Type {
            NONE,
            FLOOR,
            RAMP,
            DOORWAY
        }
    }

    public record LocalBody(Vec3 feet, double width, double height) {
        public static final LocalBody ZERO = new LocalBody(Vec3.ZERO, 0.6, 1.8);

        public LocalBody {
            if (feet == null) {
                feet = Vec3.ZERO;
            }

            if (!Double.isFinite(width) || width <= 0.0) {
                width = 0.6;
            }

            if (!Double.isFinite(height) || height <= 0.0) {
                height = 1.8;
            }
        }

        public LocalBody withFeet(Vec3 nextFeet) {
            return new LocalBody(nextFeet, width, height);
        }

        public LocalBody withFeetY(double y) {
            return new LocalBody(new Vec3(feet.x, y, feet.z), width, height);
        }

        public AABB bounds() {
            double radius = width * 0.5;
            return new AABB(feet.x - radius, feet.y, feet.z - radius, feet.x + radius, feet.y + height, feet.z + radius);
        }
    }

    public record Result(LocalBody body, Support support, Decision decision, TrainWalkableDoorway doorway) {
    }

    private record MoveResult(LocalBody body, Support support, Decision decision, TrainWalkableDoorway doorway) {
        static MoveResult attached(LocalBody body, Support support) {
            return new MoveResult(body, support == null ? Support.none() : support, Decision.STAY_ATTACHED, null);
        }

        static MoveResult detached(LocalBody body, TrainWalkableDoorway doorway) {
            return new MoveResult(body, Support.none(), Decision.DETACH, doorway);
        }
    }
}
