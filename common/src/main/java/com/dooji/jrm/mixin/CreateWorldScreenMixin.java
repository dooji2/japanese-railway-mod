package com.dooji.jrm.mixin;

import com.dooji.jrm.client.scenario.ScenarioWorldCreationTab;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.LevelSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.Arrays;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin extends Screen {
    @Shadow
    @Final
    private WorldCreationUiState uiState;

    @Unique
    private ScenarioWorldCreationTab scenarioTab;

    protected CreateWorldScreenMixin(Component title) {
        super(title);
    }

    @ModifyArg(
            method = "init",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/tabs/TabNavigationBar$Builder;addTabs([Lnet/minecraft/client/gui/components/tabs/Tab;)Lnet/minecraft/client/gui/components/tabs/TabNavigationBar$Builder;"
            ),
            index = 0
    )
    private Tab[] addScenarioTab(Tab[] tabs) {
        scenarioTab = new ScenarioWorldCreationTab(font);
        Tab[] extendedTabs = Arrays.copyOf(tabs, tabs.length + 1);
        extendedTabs[tabs.length] = scenarioTab;
        return extendedTabs;
    }

    @Inject(method = "onCreate", at = @At("HEAD"))
    private void queueMetadata(CallbackInfo ci) {
        if (!scenarioTab.enabled()) {
            return;
        }

        uiState.setAllowCommands(true);
        String title = scenarioTab.title();
        if (title.isBlank()) {
            title = uiState.getName();
        }

        ScenarioWorldMetadata.queueCreation(uiState.getTargetFolder(), new ScenarioWorldMetadata.Metadata(
                true,
                false,
                false,
                scenarioTab.startSeconds(),
                title,
                scenarioTab.description()
        ));

        Path iconPath = scenarioTab.iconPath();
        if (iconPath != null) {
            ScenarioWorldMetadata.queueCreationIcon(uiState.getTargetFolder(), iconPath);
        }
    }

    @ModifyArg(
            method = "createNewWorld",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/storage/PrimaryLevelData;<init>(Lnet/minecraft/world/level/LevelSettings;Lnet/minecraft/world/level/levelgen/WorldOptions;Lnet/minecraft/world/level/storage/PrimaryLevelData$SpecialWorldProperty;Lcom/mojang/serialization/Lifecycle;)V"
            ),
            index = 0
    )
    private LevelSettings forceScenarioCheats(LevelSettings settings) {
        if (scenarioTab == null || !scenarioTab.enabled() || settings.allowCommands()) {
            return settings;
        }

        return new LevelSettings(settings.levelName(), settings.gameType(), settings.hardcore(), settings.difficulty(), true, settings.gameRules(), settings.getDataConfiguration());
    }
}
