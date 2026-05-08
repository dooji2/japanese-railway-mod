package com.dooji.jrm.mixin;

import com.dooji.jrm.client.input.TrainPartInteractionClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("TAIL"))
    private void onScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        TrainPartInteractionClient.onMouseScroll(window, horizontal, vertical);
    }

    @Inject(method = "onMove", at = @At("TAIL"))
    private void onMove(long window, double mouseX, double mouseY, CallbackInfo ci) {
        TrainPartInteractionClient.onMouseMove(window, mouseX, mouseY);
    }
}
