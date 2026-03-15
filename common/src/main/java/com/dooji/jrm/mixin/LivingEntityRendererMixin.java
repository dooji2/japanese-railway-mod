package com.dooji.jrm.mixin;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity> {
    @Inject(method = "setupRotations", at = @At("TAIL"))
    private void applySeatRotations(T entity, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTicks, float scale, CallbackInfo callbackInfo) {
        Entity vehicle = entity.getVehicle();
        if (!(vehicle instanceof TrainSeatEntity seat)) {
            return;
        }

        float seatYaw = Mth.rotLerp(partialTicks, seat.yRotO, seat.getYRot());
        float yawDelta = Mth.wrapDegrees(seatYaw - rotationYaw);
        if (Math.abs(yawDelta) > 1.0e-3f) {
            poseStack.mulPose(Axis.YP.rotationDegrees(yawDelta));
        }
        
        float seatPitch = Mth.lerp(partialTicks, seat.xRotO, seat.getXRot());
        if (Math.abs(seatPitch) > 1.0e-3f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(seatPitch));
        }

        TrainEntity train = seat.getTrain();
        if (train != null) {
            float roll = train.getBodyRoll(partialTicks);
            if (Math.abs(roll) > 1.0e-5f) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(roll * Mth.RAD_TO_DEG));
            }
        }
    }
}
