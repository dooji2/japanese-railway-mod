package com.dooji.jrm.train.walk;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public record TrainCollidableSurface(String id, Vec3 min, Vec3 max) {
    public TrainCollidableSurface {
        if (id == null) {
            id = "";
        }

        Vec3 normalizedMin = new Vec3(Math.min(min.x, max.x), Math.min(min.y, max.y), Math.min(min.z, max.z));
        Vec3 normalizedMax = new Vec3(Math.max(min.x, max.x), Math.max(min.y, max.y), Math.max(min.z, max.z));
        min = normalizedMin;
        max = normalizedMax;
    }

    public AABB bounds() {
        return new AABB(min, max);
    }

    public boolean contains(Vec3 localPosition) {
        return localPosition != null
                && localPosition.x >= min.x && localPosition.x <= max.x
                && localPosition.y >= min.y && localPosition.y <= max.y
                && localPosition.z >= min.z && localPosition.z <= max.z;
    }

    public boolean containsXZ(Vec3 localPosition) {
        return localPosition != null
                && localPosition.x >= min.x && localPosition.x <= max.x
                && localPosition.z >= min.z && localPosition.z <= max.z;
    }
}
