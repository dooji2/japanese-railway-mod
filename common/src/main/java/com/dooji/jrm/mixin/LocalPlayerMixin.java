package com.dooji.jrm.mixin;

import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void stopWalkingMovement(MoverType moverType, Vec3 movement, CallbackInfo callbackInfo) {
        if (TrainWalkingManager.isClientWalking() && !((LocalPlayer) (Object) this).isPassenger()) {
            callbackInfo.cancel();
        }
    }
}
