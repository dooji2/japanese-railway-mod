package com.dooji.jrm.train.walk;

import com.dooji.jrm.train.door.TrainDoorSide;
import net.minecraft.world.phys.Vec3;

public record TrainDoorway(String id, TrainDoorSide side, Vec3 min, Vec3 max) {
    public TrainDoorway {
        if (id == null) {
            id = "";
        }

        if (side == null) {
            side = TrainDoorSide.NONE;
        }

        Vec3 normalizedMin = new Vec3(Math.min(min.x, max.x), Math.min(min.y, max.y), Math.min(min.z, max.z));
        Vec3 normalizedMax = new Vec3(Math.max(min.x, max.x), Math.max(min.y, max.y), Math.max(min.z, max.z));
        min = normalizedMin;
        max = normalizedMax;
    }

    public TrainCollisionBox asBox() {
        return new TrainCollisionBox(id, min, max);
    }
}
