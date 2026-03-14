package com.dooji.jrm.client.obj;

import net.minecraft.world.phys.Vec3;

public record ObjTransform(Vec3 offset, Vec3 rotationDeg, Vec3 pivot) {
    public ObjTransform {
        if (offset == null) {
            offset = Vec3.ZERO;
        }

        if (rotationDeg == null) {
            rotationDeg = Vec3.ZERO;
        }

        if (pivot == null) {
            pivot = Vec3.ZERO;
        }
    }

    public boolean hasRotation() {
        return rotationDeg.x != 0.0 || rotationDeg.y != 0.0 || rotationDeg.z != 0.0;
    }

    public boolean hasOffset() {
        return offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0;
    }

    public ObjTransform withOffset(Vec3 next) {
        return new ObjTransform(next, rotationDeg, pivot);
    }

    public ObjTransform withRotation(Vec3 next) {
        return new ObjTransform(offset, next, pivot);
    }
}
