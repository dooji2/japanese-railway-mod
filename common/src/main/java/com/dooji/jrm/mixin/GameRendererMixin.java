package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(
            method = "renderLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;getFov(Lnet/minecraft/client/Camera;FZ)D",
                    shift = At.Shift.AFTER
            )
    )
    private void pick(DeltaTracker deltaTracker, CallbackInfo ci) {
        TrainPartInteractionClient.updateHitResult(minecraft, deltaTracker.getGameTimeDeltaPartialTick(true));
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void getFov(Camera camera, float partialTicks, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
        Double fov = TrainCameraHandler.fov(cir.getReturnValueD());
        if (fov != null) {
            cir.setReturnValue(fov);
        }
    }
}
