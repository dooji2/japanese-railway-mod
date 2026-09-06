package com.dooji.jrm.mixin;

import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void stopWalkingMovement(MoverType moverType, Vec3 movement, CallbackInfo callbackInfo) {
        if ((Object) this instanceof ServerPlayer player && !player.isPassenger() && TrainWalkingManager.isServerWalking(player.getUUID())) {
            callbackInfo.cancel();
        }
    }
}
