package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class RailGeometry {
    // TODO make these customizable
    static final double maxCant = 105.0;
    static final double cantRate = 2.5;

    public static Vec3 sampleAtProgress(RailSegment railSegment, double progress) {
        Curve curve = buildCurve(railSegment);
        return sampleAtProgress(curve, progress);
    }

    public static Vec3 sampleAtProgress(Curve curve, double progress) {
        progress = Math.clamp(progress, 0.0, 1.0);

        double y = Mth.lerp(applyVerticalEase(progress, 0.0), curve.startY(), curve.endY());

        if (curve.isStraight()) {
            double x = Mth.lerp(progress, curve.startX(), curve.endX());
            double z = Mth.lerp(progress, curve.startZ(), curve.endZ());
            return new Vec3(x, y, z);
        }

        double x = cubicBezier(curve.startX(), curve.control1X(), curve.control2X(), curve.endX(), progress);
        double z = cubicBezier(curve.startZ(), curve.control1Z(), curve.control2Z(), curve.endZ(), progress);
        return new Vec3(x, y, z);
    }

    public static List<Vec3> samplePoints(RailSegment railSegment, int sampleCount) {
        Curve curve = buildCurve(railSegment);
        sampleCount = Math.max(2, sampleCount);
        List<Vec3> points = new ArrayList<>(sampleCount + 1);

        for (int i = 0; i <= sampleCount; i++) {
            double progress = (double) i / (double) sampleCount;
            points.add(sampleAtProgress(curve, progress));
        }

        return points;
    }

    static boolean mayBeWithin(RailSegment segment, Vec3 point, double distanceSquared) {
        BlockPos start = segment.startPos();
        BlockPos end = segment.endPos();
        double spanX = Math.abs(start.getX() - (double) end.getX());
        double spanZ = Math.abs(start.getZ() - (double) end.getZ());
        double margin = 1.0 + 0.5522847498 * (1.0 + Math.max(spanX, spanZ));
        double dx = distanceOutsideBounds(point.x, start.getX(), end.getX(), margin);
        double dy = distanceOutsideBounds(point.y, start.getY(), end.getY(), 0.0);
        double dz = distanceOutsideBounds(point.z, start.getZ(), end.getZ(), margin);
        return !(dx * dx + dy * dy + dz * dz > distanceSquared);
    }

    private static double distanceOutsideBounds(double point, int start, int end, double margin) {
        double distance = Math.max(Math.min(start, end) - point, point - Math.max(start, end));
        return Math.max(0.0, distance - margin - 1.0e-7);
    }

    private static Curve buildCurve(RailSegment railSegment) {
        Vec3 startCenter = new Vec3(railSegment.startPos().getX() + 0.5, railSegment.startPos().getY(), railSegment.startPos().getZ() + 0.5);
        Vec3 endCenter = new Vec3(railSegment.endPos().getX() + 0.5, railSegment.endPos().getY(), railSegment.endPos().getZ() + 0.5);
        Vec3 startDirection = new Vec3(railSegment.startFacing().getStepX(), railSegment.startFacing().getStepY(), railSegment.startFacing().getStepZ());
        Vec3 endDirection = new Vec3(railSegment.endFacing().getStepX(), railSegment.endFacing().getStepY(), railSegment.endFacing().getStepZ());

        double startOffsetX = startDirection.x() * -0.5;
        double startOffsetZ = startDirection.z() * -0.5;
        double endOffsetX = endDirection.x() * 0.5;
        double endOffsetZ = endDirection.z() * 0.5;

        double startX = startCenter.x + startOffsetX;
        double startZ = startCenter.z + startOffsetZ;
        double endX = endCenter.x + endOffsetX;
        double endZ = endCenter.z + endOffsetZ;

        boolean colinear = railSegment.startFacing() == railSegment.endFacing() || railSegment.startFacing() == railSegment.endFacing().getOpposite();
        boolean alignedOnAxis;
        if (railSegment.startFacing().getStepX() != 0) {
            alignedOnAxis = Math.abs(endZ - startZ) < 1e-6;
        } else {
            alignedOnAxis = Math.abs(endX - startX) < 1e-6;
        }

        boolean isStraight = colinear && alignedOnAxis;

        double control1X = startX;
        double control1Z = startZ;
        double control2X = endX;
        double control2Z = endZ;

        if (!isStraight) {
            double dx = Math.abs(endX - startX);
            double dz = Math.abs(endZ - startZ);
            double axisDistance = Math.max(dx, dz);

            double kappa = 0.5522847498;
            double startControlDistance = axisDistance * kappa;
            double endControlDistance = axisDistance * kappa;

            control1X = startX + railSegment.startFacing().getStepX() * startControlDistance;
            control1Z = startZ + railSegment.startFacing().getStepZ() * startControlDistance;
            control2X = endX - railSegment.endFacing().getStepX() * endControlDistance;
            control2Z = endZ - railSegment.endFacing().getStepZ() * endControlDistance;
        }

        return new Curve(startX, startCenter.y(), startZ, endX, endCenter.y(), endZ, control1X, control1Z, control2X, control2Z, isStraight);
    }

    private static double cubicBezier(double p0, double p1, double p2, double p3, double progress) {
        double u = 1.0 - progress;
        return u * u * u * p0 + 3.0 * u * u * progress * p1 + 3.0 * u * progress * progress * p2 + progress * progress * progress * p3;
    }

    // TODO at some point somehow be able to customize the curvature, mayb on the model screen??
    private static double applyVerticalEase(double progress, double curvature) {
        double clampedProgress = Math.clamp(progress, 0.0, 1.0);
        double clampedCurvature = Math.clamp(curvature, -1.0, 1.0);

        double smooth = clampedProgress * clampedProgress * (3.0 - 2.0 * clampedProgress);
        double smoother = clampedProgress * clampedProgress * clampedProgress * (clampedProgress * (clampedProgress * 6.0 - 15.0) + 10.0);

        if (clampedCurvature < 0.0) {
            double blend = -clampedCurvature;
            return Mth.lerp(blend, smooth, clampedProgress);
        }

        if (clampedCurvature > 0.0) {
            double blend = clampedCurvature;
            return Mth.lerp(blend, smooth, smoother);
        }

        return smooth;
    }

    public record Curve(double startX, double startY, double startZ, double endX, double endY, double endZ, double control1X, double control1Z, double control2X, double control2Z, boolean isStraight) {}
    public record RailCant(double start, double target, double end, double gauge) {
        public RailCant {
            start = Double.isFinite(start) ? Math.clamp(start, -maxCant, maxCant) : 0.0;
            target = Double.isFinite(target) ? Math.clamp(target, -maxCant, maxCant) : 0.0;
            end = Double.isFinite(end) ? Math.clamp(end, -maxCant, maxCant) : 0.0;
            gauge = Double.isFinite(gauge) && gauge > 0.0 ? gauge : RailConfig.defaultGauge();
        }

        public boolean isFlat() {
            return start == 0.0 && target == 0.0 && end == 0.0;
        }

        public RailCant reversed() {
            return new RailCant(-end, -target, -start, gauge);
        }
    }
    public record RailSample(Vec3 position, Vec3 tangent, float rollRadians) {
        public RailSample(Vec3 position, Vec3 tangent) {
            this(position, tangent, 0.0f);
        }
    }
}
