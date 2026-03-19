package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.ScenarioPlatformMarkerDeletePayload;
import com.dooji.jrm.network.ScenarioPlatformMarkerRenamePayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ScenarioPlatformMarkerNameScreen extends Screen {
    private final int markerId;
    private final String initialName;
    private EditBox nameInput;
    private boolean saved;
    private boolean cancelled;
    private boolean deleted;

    public ScenarioPlatformMarkerNameScreen(int markerId, String initialName) {
        super(Component.translatable("screen.jrm.scenario_platform_marker_name"));
        this.markerId = markerId;
        this.initialName = initialName;
    }

    @Override
    protected void init() {
        super.init();

        int imageWidth = 176;
        int imageHeight = 90;
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;

        int padding = 12;
        int centerX = left + imageWidth / 2;
        int labelY = top + padding + 6;
        int inputY = labelY + 18;
        int buttonY = inputY + 28;
        int inputWidth = 96;
        int inputHeight = 20;
        int buttonWidth = 52;
        int buttonHeight = 20;
        int gap = 8;
        int buttonStartX = centerX - (buttonWidth * 3 + gap * 2) / 2;

        nameInput = new EditBox(font, centerX - inputWidth / 2, inputY, inputWidth, inputHeight, Component.empty());
        nameInput.setMaxLength(64);
        nameInput.setValue(initialName);
        nameInput.setFocused(true);
        addRenderableWidget(nameInput);

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.speed_limit_sign.save"), button -> {
            save();
            onClose();
        }).bounds(buttonStartX, buttonY, buttonWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.speed_limit_sign.cancel"), button -> {
            cancelled = true;
            onClose();
        }).bounds(buttonStartX + buttonWidth + gap, buttonY, buttonWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.scenario_platform_marker_name.delete"), button -> {
            cancelled = true;
            deleted = true;
            Services.PLATFORM.sendToServer(new ScenarioPlatformMarkerDeletePayload(markerId));
            onClose();
        }).bounds(buttonStartX + (buttonWidth + gap) * 2, buttonY, buttonWidth, buttonHeight).build());

        setInitialFocus(nameInput);
    }

    private void save() {
        if (saved) {
            return;
        }

        String displayName = nameInput.getValue().trim();
        Services.PLATFORM.sendToServer(new ScenarioPlatformMarkerRenamePayload(markerId, displayName));
        saved = true;
    }

    @Override
    public void onClose() {
        if (!cancelled && !deleted) {
            save();
        }

        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int imageWidth = 176;
        int imageHeight = 90;
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;
        guiGraphics.drawCenteredString(font, title, left + imageWidth / 2, top + 8, 0xFFFFFF);
        guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.label"), left + imageWidth / 2, top + 24, 0xAAAAAA);
    }
}
