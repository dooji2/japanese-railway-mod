package com.dooji.jrm.mixin;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "publishServer", at = @At("HEAD"), cancellable = true)
    private void disableLan(GameType gameType, boolean cheats, int port, CallbackInfoReturnable<Boolean> cir) {
        if (ScenarioWorldMetadata.isScenarioWorld((MinecraftServer) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
