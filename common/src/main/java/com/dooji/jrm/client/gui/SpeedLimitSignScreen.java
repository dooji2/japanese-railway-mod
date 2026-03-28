package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.SpeedLimitSignPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

public class SpeedLimitSignScreen extends AbstractContainerScreen<SpeedLimitSignMenu> {
    private EditBox speedInput;
    private Button saveButton;
    private boolean valueLoaded = false;
    private boolean saved = false;
    private boolean cancelled = false;

    public SpeedLimitSignScreen(SpeedLimitSignMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 90;
    }

    @Override
    protected void init() {
        super.init();

        int padding = 12;
        int centerX = leftPos + imageWidth / 2;
        int labelY = topPos + padding + 6;
        int inputY = labelY + 18;
        int buttonY = inputY + 28;
        int inputWidth = 96;
        int inputHeight = 20;
        int buttonWidth = 46;
        int buttonHeight = 20;
        int gap = 8;

        speedInput = new EditBox(font, centerX - inputWidth / 2, inputY, inputWidth, inputHeight, Component.empty());
        speedInput.setMaxLength(3);
        speedInput.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
        speedInput.setEditable(false);
        speedInput.setHint(Component.translatable("screen.jrm.speed_limit_sign.loading"));
        addRenderableWidget(speedInput);

        saveButton = addRenderableWidget(Button.builder(Component.translatable("screen.jrm.speed_limit_sign.save"), button -> {
            save();
            minecraft.player.closeContainer();
        }).bounds(centerX - buttonWidth * 3 / 2 - gap, buttonY, buttonWidth, buttonHeight).build());
        saveButton.active = false;

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.speed_limit_sign.overlays"), button -> {
            if (minecraft != null && minecraft.player != null) {
                minecraft.setScreen(new SpeedSignOverlayScreen(menu, minecraft.player.getInventory(), Component.translatable("screen.jrm.speed_sign_overlay.title")));
            }
        }).bounds(centerX - buttonWidth / 2, buttonY, buttonWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.speed_limit_sign.cancel"), button -> {
            cancelled = true;
            minecraft.player.closeContainer();
        }).bounds(centerX + buttonWidth / 2 + gap, buttonY, buttonWidth, buttonHeight).build());

        setInitialFocus(speedInput);
    }

    @Override
    protected void containerTick() {
        super.containerTick();

        if (!valueLoaded && minecraft != null && minecraft.level != null) {
            BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getSignPos());
            if (blockEntity instanceof AbstractSpeedLimitSignBlockEntity sign) {
                speedInput.setValue(String.valueOf(sign.getSpeedLimit()));
                speedInput.setEditable(true);
                speedInput.setHint(null);
                speedInput.setFocused(true);
                saveButton.active = true;
                valueLoaded = true;
            }
        }
    }

    private void save() {
        if (saved) {
            return;
        }

        if (!valueLoaded) {
            return;
        }

        try {
            int speed = speedInput.getValue().isEmpty() ? 0 : Integer.parseInt(speedInput.getValue());
            Services.PLATFORM.sendToServer(new SpeedLimitSignPayload(menu.getSignPos(), speed));
            saved = true;
        } catch (NumberFormatException ignoredException) {
        }
    }

    @Override
    public void onClose() {
        if (!cancelled) {
            save();
        }

        super.onClose();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(font, title, leftPos + imageWidth / 2, topPos + 8, 0xFFFFFF);
        guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.speed_limit_sign.speed_label"), leftPos + imageWidth / 2, topPos + 24, 0xAAAAAA);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {}

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {}
}
