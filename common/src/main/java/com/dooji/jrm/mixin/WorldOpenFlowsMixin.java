package com.dooji.jrm.mixin;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.dooji.jrm.scenario.ScenarioWorldSnapshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.function.Function;

@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {
    @Shadow
    @Final
    private LevelStorageSource levelSource;

    @Inject(
            method = "createFreshLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/worldselection/WorldOpenFlows;createWorldAccess(Ljava/lang/String;)Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;",
                    shift = At.Shift.AFTER
            )
    )
    private void writeNewScenario(String levelId, LevelSettings levelSettings, WorldOptions worldOptions, Function<?, ?> dimensionsGetter, Screen screen, CallbackInfo ci) {
        writeScenario(levelId);
    }

    @Inject(method = "createLevelFromExistingSettings", at = @At("HEAD"))
    private void writeCopiedScenario(LevelStorageSource.LevelStorageAccess levelStorage, ReloadableServerResources resources, LayeredRegistryAccess<RegistryLayer> registries, WorldData worldData, CallbackInfo ci) {
        writeScenario(levelStorage.getLevelId());
    }

    @Unique
    private void writeScenario(String levelId) {
        ScenarioWorldMetadata.Metadata metadata = ScenarioWorldMetadata.consumeCreation(levelId);
        if (metadata == null) {
            return;
        }

        Path icon = ScenarioWorldMetadata.consumeCreationIcon(levelId);
        Path worldRoot = levelSource.getLevelPath(levelId);
        ScenarioWorldMetadata.writeRoute(worldRoot, metadata);
        if (icon != null) {
            ScenarioWorldMetadata.copyIcon(worldRoot, icon);
        }
    }

    @Inject(method = "openWorld", at = @At("HEAD"))
    private void restoreRoute(String levelId, Runnable onFail, CallbackInfo ci) {
        Path worldRoot = levelSource.getLevelPath(levelId);
        ScenarioWorldMetadata.Metadata route = ScenarioWorldMetadata.read(worldRoot);
        if (!route.enabled() || (!ScenarioWorldMetadata.hasSelectedScenario(worldRoot) && !route.resetPending())) {
            return;
        }

        ScenarioWorldMetadata.Metadata metadata = ScenarioWorldMetadata.hasSelectedScenario(worldRoot) ? ScenarioWorldMetadata.readSelectedScenario(worldRoot) : route;
        ScenarioWorldSnapshot.restoreRoute(worldRoot, metadata);
    }
}
