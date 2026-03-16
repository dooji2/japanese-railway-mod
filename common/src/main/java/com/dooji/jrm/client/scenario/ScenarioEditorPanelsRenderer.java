package com.dooji.jrm.client.scenario;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class ScenarioEditorPanelsRenderer {
    public static void renderHud(GuiGraphics guiGraphics, DeltaTracker tickCounter) {
        render(guiGraphics, -1, -1, false);
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        render(guiGraphics, mouseX, mouseY, true);
    }

    private static void render(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean interactive) {
        if (interactive) {
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, "In interactive mode yayy", guiGraphics.guiWidth() / 2, guiGraphics.guiHeight() / 2, 0xFFFFFFFF);
        } else {
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, "Not in interactive mode", guiGraphics.guiWidth() / 2, guiGraphics.guiHeight() / 2, 0xFFFFFFFF);
        }
    }
}
