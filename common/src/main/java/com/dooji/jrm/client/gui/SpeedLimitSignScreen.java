package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.SpeedLimitSignPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

public class SpeedLimitSignScreen extends AbstractContainerScreen<SpeedLimitSignMenu> {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/scenario_screen_base.png");
    private static final int textureWidth = 600;
    private static final int textureHeight = 600;
    private static final int screenWidth = 211;
    private static final int screenHeight = 67;
    private static final int padding = 4;
    private static final int fieldStartY = 8;
    private static final int inputOffsetY = 11;
    private static final int inputWidth = 96;
    private static final int inputHeight = 20;
    private static final int actionButtonY = 47;
    private static final int actionButtonHeight = 16;
    private static final int actionButtonGap = 1;

    private EditBox speedInput;
    private boolean valueLoaded;
    private boolean saved;
    private boolean cancelled;

    public SpeedLimitSignScreen(SpeedLimitSignMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = screenWidth;
        imageHeight = screenHeight;
        inventoryLabelY = imageHeight + 1000;
        titleLabelY = imageHeight + 1000;
    }

    @Override
    protected void init() {
        String speed = valueLoaded ? speedInput.getValue() : "";
        super.init();

        int centerX = leftPos + imageWidth / 2;

        speedInput = new EditBox(font, centerX - inputWidth / 2, topPos + fieldStartY + inputOffsetY, inputWidth, inputHeight, Component.empty());
        speedInput.setMaxLength(3);
        speedInput.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
        speedInput.setValue(speed);
        speedInput.setEditable(valueLoaded);
        if (!valueLoaded) {
            speedInput.setHint(Component.translatable("screen.jrm.speed_limit_sign.loading"));
        }
        addRenderableWidget(speedInput);

        setInitialFocus(speedInput);
    }

    @Override
    protected void containerTick() {
        super.containerTick();

        if (!valueLoaded && minecraft.level != null) {
            BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getSignPos());
            if (blockEntity instanceof AbstractSpeedLimitSignBlockEntity sign) {
                speedInput.setValue(String.valueOf(sign.getSpeedLimit()));
                speedInput.setEditable(true);
                speedInput.setHint(null);
                speedInput.setFocused(true);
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
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.speed_limit_sign.speed_label"), leftPos + imageWidth / 2, topPos + fieldStartY, 0xFFFFFFFF);

        int contentWidth = screenWidth - padding * 2;
        int buttonWidth = (contentWidth - actionButtonGap * 2) / 3;
        int saveX = leftPos + padding;
        int overlaysX = saveX + buttonWidth + actionButtonGap;
        int cancelX = overlaysX + buttonWidth + actionButtonGap;
        int cancelWidth = leftPos + screenWidth - padding - cancelX;
        int buttonY = topPos + actionButtonY;
        renderActionButton(guiGraphics, saveX, buttonY, buttonWidth, hover(mouseX, mouseY, saveX, buttonY, buttonWidth, actionButtonHeight), valueLoaded, Component.translatable("screen.jrm.speed_limit_sign.save"));
        renderActionButton(guiGraphics, overlaysX, buttonY, buttonWidth, hover(mouseX, mouseY, overlaysX, buttonY, buttonWidth, actionButtonHeight), true, Component.translatable("screen.jrm.speed_limit_sign.overlays"));
        renderActionButton(guiGraphics, cancelX, buttonY, cancelWidth, hover(mouseX, mouseY, cancelX, buttonY, cancelWidth, actionButtonHeight), true, Component.translatable("screen.jrm.speed_limit_sign.cancel"));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int contentWidth = screenWidth - padding * 2;
            int buttonWidth = (contentWidth - actionButtonGap * 2) / 3;
            int saveX = leftPos + padding;
            int overlaysX = saveX + buttonWidth + actionButtonGap;
            int cancelX = overlaysX + buttonWidth + actionButtonGap;
            int cancelWidth = leftPos + screenWidth - padding - cancelX;
            int buttonY = topPos + actionButtonY;

            if (valueLoaded && hover(mouseX, mouseY, saveX, buttonY, buttonWidth, actionButtonHeight)) {
                save();
                minecraft.player.closeContainer();
                return true;
            }

            if (hover(mouseX, mouseY, overlaysX, buttonY, buttonWidth, actionButtonHeight)) {
                minecraft.setScreen(new SpeedSignOverlayScreen(menu, minecraft.player.getInventory(), Component.translatable("screen.jrm.speed_sign_overlay.title")));
                return true;
            }

            if (hover(mouseX, mouseY, cancelX, buttonY, cancelWidth, actionButtonHeight)) {
                cancelled = true;
                minecraft.player.closeContainer();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void renderActionButton(GuiGraphics guiGraphics, int x, int y, int width, boolean hovered, boolean active, Component text) {
        drawNine(guiGraphics, x, y, width, actionButtonHeight, active && hovered ? 365 : 291, 54, 74, 22, 2);
        int color = active ? 0xFFFFFFFF : 0xFF707070;
        guiGraphics.drawString(font, text, x + (width - font.width(text)) / 2, y + 4, color, true);
    }

    private static boolean hover(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void drawNine(GuiGraphics guiGraphics, int x, int y, int width, int height, int u, int v, int textureRegionWidth, int textureRegionHeight, int corner) {
        int edgeWidth = Math.max(0, width - corner * 2);
        int edgeHeight = Math.max(0, height - corner * 2);
        int centerU = u + Math.min(corner, textureRegionWidth - 1);
        int centerV = v + Math.min(corner, textureRegionHeight - 1);

        guiGraphics.blit(texture, x, y, u, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y, u + textureRegionWidth - corner, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x, y + height - corner, u, v + textureRegionHeight - corner, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y + height - corner, u + textureRegionWidth - corner, v + textureRegionHeight - corner, corner, corner, textureWidth, textureHeight);
        if (edgeWidth > 0) {
            guiGraphics.blit(texture, x + corner, y, edgeWidth, corner, centerU, v, 1, corner, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + corner, y + height - corner, edgeWidth, corner, centerU, v + textureRegionHeight - corner, 1, corner, textureWidth, textureHeight);
        }

        if (edgeHeight > 0) {
            guiGraphics.blit(texture, x, y + corner, corner, edgeHeight, u, centerV, corner, 1, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + width - corner, y + corner, corner, edgeHeight, u + textureRegionWidth - corner, centerV, corner, 1, textureWidth, textureHeight);
        }

        if (edgeWidth > 0 && edgeHeight > 0) {
            guiGraphics.blit(texture, x + corner, y + corner, edgeWidth, edgeHeight, centerU, centerV, 1, 1, textureWidth, textureHeight);
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        drawNine(guiGraphics, leftPos, topPos, screenWidth, screenHeight, 0, 0, 291, 141, 5);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {}
}
