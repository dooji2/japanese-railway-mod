package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.registry.JRMItems;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class ScenarioEditorPanelsRenderer {
    public static void renderHud(GuiGraphics guiGraphics, DeltaTracker tickCounter) {
        if (!isScenarioEditorHeld()) {
            return;
        }

        if (Minecraft.getInstance().screen instanceof ScenarioEditorScreen) {
            return;
        }

        render(guiGraphics, -1, -1, false);
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (!isScenarioEditorHeld()) {
            return;
        }

        render(guiGraphics, mouseX, mouseY, true);
    }

    private static void render(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean interactive) {
        if (interactive) {
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, "In interactive mode yayy", guiGraphics.guiWidth() / 2, guiGraphics.guiHeight() / 2, 0xFFFFFFFF);
        } else {
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, "Not in interactive mode", guiGraphics.guiWidth() / 2, guiGraphics.guiHeight() / 2, 0xFFFFFFFF);
        }
    }

    private static boolean isScenarioEditorHeld() {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null) {
            return false;
        }

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(JRMItems.scenarioEditor)) {
            return true;
        }

        ItemStack offHand = player.getOffhandItem();
        return offHand.is(JRMItems.scenarioEditor);
    }
}
