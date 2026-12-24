package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow private float yRot;
    @Shadow private float xRot;

    @Invoker("setRotation")
    protected abstract void invokeSetRotation(float yaw, float pitch);

    @Inject(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;setRotation(FF)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void rotateWalkingCamera(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTicks, CallbackInfo ci) {
        if (entity != Minecraft.getInstance().player || entity.isPassenger()) {
            return;
        }

        TrainEntity train = TrainWalkingManager.clientTrain(entity);
        Float yawDelta = TrainWalkingManager.clientLastBodyYawDelta(train);
        if (yawDelta != null && Math.abs(yawDelta) > 1.0e-5F) {
            float renderCorrection = -yawDelta * (1.0f - partialTicks);
            invokeSetRotation(this.yRot + renderCorrection, this.xRot);
        }
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void applyInertia(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTicks, CallbackInfo ci) {
        if (detached) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (entity == client.player && entity.getVehicle() instanceof TrainSeatEntity seat) {
            TrainCameraHandler.CameraView cabCamera = TrainCameraHandler.cameraView((Camera) (Object) this, seat, partialTicks);
            if (cabCamera != null) {
                this.position = cabCamera.position();
            }

            Vec3 offset = TrainCameraHandler.getCameraOffset(partialTicks);
            float lag = TrainCameraHandler.getHeadLagYaw(partialTicks);
            float camPitch = TrainCameraHandler.getCamPitch(partialTicks);

            float seatYawRad = -seat.getYRot() * Mth.DEG_TO_RAD;
            double dx = offset.z * Math.sin(seatYawRad);
            double dz = offset.z * Math.cos(seatYawRad);

            this.position = this.position.add(dx, 0.0, dz);
            float roll;
            if (cabCamera != null) {
                invokeSetRotation(cabCamera.yaw(), cabCamera.pitch());
                roll = cabCamera.rollRadians();
            } else {
                this.yRot += lag;
                this.xRot += camPitch;
                TrainEntity train = seat.getTrain();
                roll = train == null ? 0.0f : TrainBodyPose.ofBogieEntityIds(train, partialTicks).bodyRollRadians();
            }

            if (roll != 0.0f) {
                Camera camera = (Camera) (Object) this;
                Quaternionf rotation = camera.rotation().rotateZ(roll);
                camera.getLookVector().set(0.0f, 0.0f, -1.0f).rotate(rotation);
                camera.getUpVector().set(0.0f, 1.0f, 0.0f).rotate(rotation);
                camera.getLeftVector().set(-1.0f, 0.0f, 0.0f).rotate(rotation);
            }
        }
    }
}
