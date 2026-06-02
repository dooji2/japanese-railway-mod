package com.dooji.jrm.mixin;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.dooji.jrm.scenario.ScenarioWorldSnapshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "publishServer", at = @At("HEAD"), cancellable = true)
    private void disableLan(GameType gameType, boolean cheats, int port, CallbackInfoReturnable<Boolean> cir) {
        if (ScenarioWorldMetadata.isScenarioWorld((MinecraftServer) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void saveRouteSnapshot(CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (!server.isSingleplayer()) {
            return;
        }

        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        ScenarioWorldMetadata.Metadata route = ScenarioWorldMetadata.read(worldRoot);
        if (!route.enabled()) {
            return;
        }

        if (ScenarioWorldMetadata.consumeRejoin(worldRoot)) {
            return;
        }

        ScenarioWorldMetadata.Metadata metadata = ScenarioWorldMetadata.readSelectedScenario(worldRoot);
        if (ScenarioWorldMetadata.hasSelectedScenario(worldRoot) && metadata.playEnabled()) {
            ScenarioWorldMetadata.writeSelectedScenario(worldRoot, metadata.withResetPending(true));
            return;
        }

        server.saveEverything(true, true, true);
        ScenarioWorldSnapshot.saveRoute(worldRoot);
    }
}
