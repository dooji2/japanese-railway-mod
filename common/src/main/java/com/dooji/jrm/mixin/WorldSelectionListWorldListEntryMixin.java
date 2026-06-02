package com.dooji.jrm.mixin;

import com.dooji.jrm.client.scenario.ScenarioRouteScreen;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

@Mixin(WorldSelectionList.WorldListEntry.class)
public abstract class WorldSelectionListWorldListEntryMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private LevelSummary summary;

    @Shadow
    @Final
    private SelectWorldScreen screen;

    @Inject(method = "getNarration", at = @At("HEAD"), cancellable = true)
    private void routeNarration(CallbackInfoReturnable<Component> cir) {
        ScenarioWorldMetadata.Metadata metadata = metadata();
        if (!metadata.enabled()) {
            return;
        }

        Component narration = CommonComponents.joinForNarration(
                Component.translatable("screen.jrm.world_list.route_tag"),
                Component.literal(title(metadata, summary.getLevelName())),
                Component.literal(description(metadata))
        );

        cir.setReturnValue(Component.translatable("narrator.select", narration));
    }

    @Inject(method = "joinWorld", at = @At("HEAD"), cancellable = true)
    private void openRouteScenarios(CallbackInfo ci) {
        ScenarioWorldMetadata.Metadata metadata = metadata();
        if (!metadata.enabled()) {
            return;
        }

        Path worldRoot = minecraft.getLevelSource().getLevelPath(summary.getLevelId());
        minecraft.setScreen(new ScenarioRouteScreen(screen, summary.getLevelId(), title(metadata, summary.getLevelName()), worldRoot));
        ci.cancel();
    }

    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I",
                    ordinal = 0
            )
    )
    private int routeTitle(GuiGraphics graphics, Font font, String title, int x, int y, int color, boolean shadow) {
        ScenarioWorldMetadata.Metadata metadata = metadata();
        if (!metadata.enabled()) {
            return graphics.drawString(font, title, x, y, color, shadow);
        }

        String tag = Component.translatable("screen.jrm.world_list.route_prefix").getString();
        graphics.drawString(font, tag, x, y, 0xFFAB4747, shadow);
        return graphics.drawString(font, title(metadata, title), x + font.width(tag), y, color, shadow);
    }

    @ModifyArg(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I",
                    ordinal = 1
            ),
            index = 1
    )
    private String routeDescription(String description) {
        ScenarioWorldMetadata.Metadata metadata = metadata();
        return metadata.enabled() ? description(metadata) : description;
    }

    @Unique
    private ScenarioWorldMetadata.Metadata metadata() {
        Path worldRoot = minecraft.getLevelSource().getLevelPath(summary.getLevelId());
        return ScenarioWorldMetadata.readCached(worldRoot);
    }

    @Unique
    private static String title(ScenarioWorldMetadata.Metadata metadata, String fallback) {
        if (fallback.isBlank()) {
            fallback = Component.translatable("screen.jrm.world_list.route_tag").getString();
        }

        return metadata.titleOr(fallback);
    }

    @Unique
    private static String description(ScenarioWorldMetadata.Metadata metadata) {
        String description = metadata.description();
        return description.isBlank()
                ? Component.translatable("screen.jrm.world_list.scenario_no_description").getString()
                : description;
    }
}
