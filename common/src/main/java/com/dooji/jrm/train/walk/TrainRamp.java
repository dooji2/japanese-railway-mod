package com.dooji.jrm.train.walk;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record TrainRamp(String id, String fromFloorId, String toFloorId, Vec3 min, Vec3 max, Axis axis) {
    public TrainRamp {
        if (id == null) {
            id = "";
        }

        if (fromFloorId == null) {
            fromFloorId = "";
        }

        if (toFloorId == null) {
            toFloorId = "";
        }

        Vec3 normalizedMin = new Vec3(Math.min(min.x, max.x), Math.min(min.y, max.y), Math.min(min.z, max.z));
        Vec3 normalizedMax = new Vec3(Math.max(min.x, max.x), Math.max(min.y, max.y), Math.max(min.z, max.z));
        min = normalizedMin;
        max = normalizedMax;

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
            return min.y;
        }

        double start = axis == Axis.X ? min.x : min.z;
        double end = axis == Axis.X ? max.x : max.z;
        double value = axis == Axis.X ? localPosition.x : localPosition.z;
        double range = end - start;
        double progress = Math.abs(range) <= 1.0e-9 ? 0.0 : (value - start) / range;
        return Mth.lerp(Mth.clamp(progress, 0.0, 1.0), min.y, max.y);
    }

    public enum Axis {
        X,
        Z;

        public static Axis fromString(String value) {
            return "x".equalsIgnoreCase(value) ? X : Z;
        }
    }
}
