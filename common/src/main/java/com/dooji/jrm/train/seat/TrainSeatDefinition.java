package com.dooji.jrm.train.seat;

import net.minecraft.world.phys.Vec3;

public record TrainSeatDefinition(TrainSeatType type, TrainSeatFacing facing, double offsetX, double offsetY, double offsetZ) {
    public TrainSeatDefinition {
        if (type == null) {
            type = TrainSeatType.PASSENGER;
        }
        if (facing == null) {
            facing = TrainSeatFacing.FRONT;
        }
    }

    public Vec3 offset() {
        return new Vec3(offsetX, offsetY, offsetZ);
    }

    public boolean isDriver() {
        return type == TrainSeatType.DRIVER;
    }
}
