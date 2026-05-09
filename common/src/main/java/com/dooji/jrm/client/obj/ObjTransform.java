package com.dooji.jrm.client.obj;

import net.minecraft.world.phys.Vec3;

public record ObjTransform(Vec3 offset, Vec3 rotationDeg, Vec3 pivot, Vec3 axis, double axisRotationDeg) {
    public ObjTransform(Vec3 offset, Vec3 rotationDeg, Vec3 pivot) {
        this(offset, rotationDeg, pivot, Vec3.ZERO, 0.0);
    }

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

        if (axis == null) {
            axis = Vec3.ZERO;
        } else if (axis.lengthSqr() > 1.0e-9) {
            axis = axis.normalize();
        }
    }

    public boolean hasRotation() {
        return rotationDeg.x != 0.0 || rotationDeg.y != 0.0 || rotationDeg.z != 0.0 || hasAxisRotation();
    }

    public boolean hasAxisRotation() {
        return axisRotationDeg != 0.0 && axis.lengthSqr() > 1.0e-9;
    }

    public boolean hasOffset() {
        return offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0;
    }

    public ObjTransform withOffset(Vec3 next) {
        return new ObjTransform(next, rotationDeg, pivot, axis, axisRotationDeg);
    }

    public ObjTransform withRotation(Vec3 next) {
        return new ObjTransform(offset, next, pivot, axis, axisRotationDeg);
    }

    public ObjTransform withAxis(Vec3 nextPivot, Vec3 nextAxis) {
        return new ObjTransform(offset, rotationDeg, nextPivot, nextAxis, axisRotationDeg);
    }

    public ObjTransform withAxisRotation(double next) {
        return new ObjTransform(offset, rotationDeg, pivot, axis, next);
    }
}
