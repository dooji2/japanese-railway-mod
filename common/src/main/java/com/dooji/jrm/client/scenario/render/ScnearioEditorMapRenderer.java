package com.dooji.jrm.client.scenario.render;

import net.minecraft.client.gui.GuiGraphics;

public class ScnearioEditorMapRenderer {
    public static void render(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean interactive) {
        guiGraphics.fill(0, 0, guiGraphics.guiWidth(), guiGraphics.guiHeight(), 0xFF000000);
    }
}
