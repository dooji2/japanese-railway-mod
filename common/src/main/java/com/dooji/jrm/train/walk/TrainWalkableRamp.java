package com.dooji.jrm.train.walk;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record TrainWalkableRamp(String id, Vec3 min, Vec3 max, double fromY, double toY, Axis axis) {
    public TrainWalkableRamp {
        if (id == null) {
            id = "";
        }

        Vec3 normalizedMin = new Vec3(Math.min(min.x, max.x), Math.min(min.y, max.y), Math.min(min.z, max.z));
        Vec3 normalizedMax = new Vec3(Math.max(min.x, max.x), Math.max(min.y, max.y), Math.max(min.z, max.z));
        min = normalizedMin;
        max = normalizedMax;
        if (!Double.isFinite(fromY)) {
            fromY = min.y;
        }

        if (!Double.isFinite(toY)) {
            toY = max.y;
        }

        if (axis == null) {
            axis = Axis.Z;
        }
    }

    public boolean containsXZ(Vec3 localPosition) {
        return localPosition != null
                && localPosition.x >= min.x && localPosition.x <= max.x
                && localPosition.z >= min.z && localPosition.z <= max.z;
    }

    public double supportHeightAt(Vec3 localPosition) {
        if (localPosition == null) {
            return fromY;
        }

        double start = axis == Axis.X ? min.x : min.z;
        double end = axis == Axis.X ? max.x : max.z;
        double value = axis == Axis.X ? localPosition.x : localPosition.z;
        double range = end - start;
        double progress = Math.abs(range) <= 1.0e-9 ? 0.0 : (value - start) / range;
        return Mth.lerp(Mth.clamp(progress, 0.0, 1.0), fromY, toY);
    }

    public enum Axis {
        X,
        Z;

        public static Axis fromString(String value) {
            return "x".equalsIgnoreCase(value) ? X : Z;
        }
    }
}
