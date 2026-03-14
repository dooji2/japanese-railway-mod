package com.dooji.jrm.util;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class JRMMathUtil {
    public static float getYawFromVector(Vec3 direction) {
        return (float) (-Math.atan2(direction.x, direction.z) * Mth.RAD_TO_DEG);
    }

    public static float getPitchFromVector(Vec3 direction) {
        return (float) (Math.atan2(direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z)) * Mth.RAD_TO_DEG);
    }
}
