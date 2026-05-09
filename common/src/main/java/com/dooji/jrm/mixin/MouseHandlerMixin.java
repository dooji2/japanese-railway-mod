package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void grabMouse(CallbackInfo ci) {
        if (TrainCameraHandler.cursorMode()) {
            ci.cancel();
        }
    }

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void onPress(long window, int button, int action, int modifiers, CallbackInfo ci) {
        if (TrainCameraHandler.onMouseButton(window, button, action)) {
            ci.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void onScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (TrainCameraHandler.onMouseScroll(window, vertical)) {
            ci.cancel();
            return;
        }

        TrainPartInteractionClient.onMouseScroll(window, horizontal, vertical);
    }

    @Inject(method = "onMove", at = @At("TAIL"))
    private void onMove(long window, double mouseX, double mouseY, CallbackInfo ci) {
        TrainCameraHandler.onMouseMove(mouseX, mouseY);
        TrainPartInteractionClient.onMouseMove(window, mouseX, mouseY);
    }

    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
    private void handleAccumulatedMovement(CallbackInfo ci) {
        TrainCameraHandler.handleMouseMovement();
    }
}
