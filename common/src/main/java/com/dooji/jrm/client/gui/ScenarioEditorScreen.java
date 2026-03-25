package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioEditorMap;
import com.dooji.jrm.client.scenario.render.ScenarioEditorMapRenderer;
import com.dooji.jrm.client.scenario.render.ScenarioEditorPanelsRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ScenarioEditorScreen extends Screen {
    public ScenarioEditorScreen() {
        super(Component.translatable("screen.jrm.scenario_editor"));
    }

    @Override
    protected void init() {
        super.init();
        ScenarioEditorMap.captureCenterAtScreenOpen(Minecraft.getInstance());
        ScenarioEditorMapRenderer.onScreenOpened();
        ScenarioEditorPanelsRenderer.initScreen(this);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        ScenarioEditorPanelsRenderer.renderInteraction(guiGraphics, mouseX, mouseY, partialTick);
        ScenarioEditorPanelsRenderer.renderWidgets(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        ScenarioEditorMapRenderer.onScreenClosed();
        super.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ScenarioEditorClient.isToggleKey(keyCode, scanCode)) {
            this.onClose();
            return true;
        }

        if (ScenarioEditorPanelsRenderer.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (ScenarioEditorPanelsRenderer.mouseClicked((int) mouseX, (int) mouseY, button)) {
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (ScenarioEditorPanelsRenderer.mouseDragged((int) mouseX, (int) mouseY, button, dragX, dragY)) {
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (ScenarioEditorPanelsRenderer.mouseReleased(button)) {
            return true;
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (ScenarioEditorPanelsRenderer.mouseScrolled((int) mouseX, (int) mouseY, scrollY)) {
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    public void resetScenarioWidgets() {
        clearWidgets();
    }

    public <T extends GuiEventListener & Renderable & NarratableEntry> T addScenarioWidget(T widget) {
        return addRenderableWidget(widget);
    }
}
