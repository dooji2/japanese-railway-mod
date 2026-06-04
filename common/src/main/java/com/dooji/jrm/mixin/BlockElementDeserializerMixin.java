package com.dooji.jrm.mixin;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.block.model.BlockElement$Deserializer")
public class BlockElementDeserializerMixin {
    @Inject(method = "getAngle", at = @At("HEAD"), cancellable = true)
    private void getAngle(JsonObject jsonObject, CallbackInfoReturnable<Float> callbackInfo) {
        callbackInfo.setReturnValue(GsonHelper.getAsFloat(jsonObject, "angle"));
    }
}
