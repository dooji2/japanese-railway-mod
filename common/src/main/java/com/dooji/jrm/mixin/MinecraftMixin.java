package com.dooji.jrm.mixin;

import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void startUseItem(CallbackInfo ci) {
        if (ScenarioMarkerClient.onUse()) {
            ci.cancel();
            return;
        }

        if (TrainPartInteractionClient.onUse()) {
            ci.cancel();
        }
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void startAttack(CallbackInfoReturnable<Boolean> cir) {
        if (TrainPartInteractionClient.onAttack()) {
            cir.setReturnValue(false);
        }
    }
}
