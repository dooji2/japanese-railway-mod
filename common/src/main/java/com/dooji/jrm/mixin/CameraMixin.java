package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.entity.TrainSeatEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow private float yRot;
    @Shadow private float xRot;

    @Inject(method = "setup", at = @At("TAIL"))
    private void applyInertia(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTicks, CallbackInfo ci) {
        if (detached) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (entity == client.player && entity.getVehicle() instanceof TrainSeatEntity seat) {
            Vec3 offset = TrainCameraHandler.getCameraOffset(partialTicks);
            float lag = TrainCameraHandler.getHeadLagYaw(partialTicks);
            float camPitch = TrainCameraHandler.getCamPitch(partialTicks);

            float seatYawRad = -seat.getYRot() * (float) Math.PI / 180f;
            double dx = offset.z * Math.sin(seatYawRad);
            double dz = offset.z * Math.cos(seatYawRad);

            this.position = this.position.add(dx, 0.0, dz);
            this.yRot += lag;
            this.xRot += camPitch;
        }
    }
}
