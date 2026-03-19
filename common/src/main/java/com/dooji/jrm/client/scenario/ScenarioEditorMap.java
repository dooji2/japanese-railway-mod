package com.dooji.jrm.client.scenario;

import net.minecraft.client.gui.GuiGraphics;

public class ScenarioEditorMap {
    private static boolean rendering;

    public static void toggleRendering() {
        rendering = !rendering;
    }

    public static void render(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean interactive) {
        if (!rendering) {
            return;
        }

        guiGraphics.fill(0, 0, guiGraphics.guiWidth(), guiGraphics.guiHeight(), 0xFF000000);
    }
}
