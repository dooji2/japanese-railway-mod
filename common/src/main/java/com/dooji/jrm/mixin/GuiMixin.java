package com.dooji.jrm.mixin;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void renderCrosshair(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (TrainCameraHandler.cursorMode()) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void renderTrainPartTooltip(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        Component name = TrainPartInteractionClient.hoveredName();
        if (name == null) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        int x = client.getWindow().getGuiScaledWidth() / 2 + 8;
        int y = client.getWindow().getGuiScaledHeight() / 2 + 8;
        if (TrainCameraHandler.cursorMode()) {
            double scale = client.getWindow().getGuiScale();
            x = (int) (client.mouseHandler.xpos() / scale) + 8;
            y = (int) (client.mouseHandler.ypos() / scale) + 8;
        }

        guiGraphics.renderTooltip(client.font, name, x, y);
    }
}
