package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import net.minecraft.client.CameraType;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Options.class)
public abstract class OptionsMixin {
    @Inject(method = "setCameraType", at = @At("TAIL"))
    private void setCameraType(CameraType cameraType, CallbackInfo ci) {
        TrainCameraHandler.onCameraTypeChanged();
    }
}
