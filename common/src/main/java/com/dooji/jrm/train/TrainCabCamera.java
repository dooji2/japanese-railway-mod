package com.dooji.jrm.train;

import net.minecraft.world.phys.Vec3;

public record TrainCabCamera(
        String id,
        String name,
        Vec3 position,
        boolean fixedPosition,
        double yaw,
        double pitch,
        double horizontalFreedom,
        double verticalFreedom,
        double minFov,
        double maxFov
) {
}
