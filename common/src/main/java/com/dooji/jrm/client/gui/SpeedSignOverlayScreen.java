package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.SpeedSignOverlayPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class SpeedSignOverlayScreen extends AbstractContainerScreen<SpeedLimitSignMenu> {
    private static final ResourceLocation modelPickerTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/model_picker_base.png");

    private final List<ResourceLocation> overlayTextures = new ArrayList<>();
    private int selectedIndex = 0;
    private int scrollOffset = 0;
    private boolean selectionLoaded = false;
    private boolean saved = false;

    public SpeedSignOverlayScreen(SpeedLimitSignMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        loadOverlayTextures();
    }

    @Override
    protected void containerTick() {
        super.containerTick();

        if (!selectionLoaded && minecraft != null && minecraft.level != null) {
            BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getSignPos());
            if (blockEntity instanceof AbstractSpeedLimitSignBlockEntity sign) {
                String currentId = sign.getOverlayId();
                selectedIndex = 0;
                for (int index = 1; index < overlayTextures.size(); index++) {
                    if (overlayTextures.get(index).toString().equals(currentId)) {
                        selectedIndex = index;
                        break;
                    }
                }

                selectionLoaded = true;
            }
        }
    }

    @Override
    public void onClose() {
        save();
        returnToSpeedScreen();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scrollOffset -= 1;
            int maxOffset = Math.max(0, overlayTextures.size() - 3);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        if (scrollY < 0) {
            scrollOffset += 1;
            int maxOffset = Math.max(0, overlayTextures.size() - 3);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 169) / 2;

        if (button == 0) {
            for (int i = scrollOffset; i < scrollOffset + 3 && i < overlayTextures.size(); i++) {
                int index = i - scrollOffset;
                int x = guiLeft + 7;
                int y = guiTop + 29 + (37 * index);

                boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
                if (isHovered) {
                    selectedIndex = i;
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 169) / 2;
        guiGraphics.blit(modelPickerTexture, guiLeft, guiTop, 0, 0, 285, 169, 320, 320);

        int maxOffset = Math.max(0, overlayTextures.size() - 3);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);

        guiGraphics.enableScissor(guiLeft + 7, guiTop + 29, guiLeft + 149, guiTop + 139);
        for (int i = scrollOffset; i < scrollOffset + 3 && i < overlayTextures.size(); i++) {
            renderButton(guiGraphics, guiLeft, guiTop, mouseX, mouseY, i - scrollOffset, overlayTextures.get(i), i == selectedIndex);
        }
        guiGraphics.disableScissor();

        if (overlayTextures.size() > 3) {
            renderScrollbar(guiGraphics, guiLeft, guiTop);
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);
        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {}

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {}

    private void save() {
        if (saved || !selectionLoaded || minecraft == null || minecraft.player == null) {
            return;
        }

        ResourceLocation selected = selectedIndex > 0 && selectedIndex < overlayTextures.size() ? overlayTextures.get(selectedIndex) : null;
        Services.PLATFORM.sendToServer(new SpeedSignOverlayPayload(menu.getSignPos(), selected != null ? selected.toString() : ""));
        saved = true;
    }

    private void loadOverlayTextures() {
        overlayTextures.clear();
        overlayTextures.add(null);

        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        overlayTextures.addAll(resourceManager.listResources("textures/speed_sign_overlays", path -> path.getPath().endsWith(".png"))
                .keySet()
                .stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList());
    }

    private void renderButton(
            GuiGraphics guiGraphics, int guiLeft, int guiTop, int mouseX,
            int mouseY, int index, ResourceLocation overlay, boolean isActive
    ) {
        int x = guiLeft + 7;
        int y = guiTop + 29 + (37 * index);

        int iconX = x + 4;
        int iconY = y + 4;
        int detailsX = iconX + 29 + 1;

        boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
        if (isActive) {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 206, 143, 37, 320, 320);
        } else if (isHovered) {
            guiGraphics.blit(modelPickerTexture, x, y, 143, 169, 143, 37, 320, 320);
        } else {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 169, 143, 37, 320, 320);
        }

        guiGraphics.fill(iconX, iconY, iconX + 29, iconY + 29, 0xFFFFFFFF);
        if (overlay != null) {
            float scale = Math.min(29.0f / 136.0f, 29.0f / 50.0f);
            float previewWidth = 136.0f * scale;
            float previewHeight = 50.0f * scale;
            float previewX = iconX + (29.0f - previewWidth) * 0.5f;
            float previewY = iconY + (29.0f - previewHeight) * 0.5f;

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(previewX, previewY, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.blit(overlay, 0, 0, 0, 0, 136, 50, 136, 50);
            guiGraphics.pose().popPose();
        }

        String label;
        if (overlay == null) {
            label = "none";
        } else {
            String path = overlay.getPath();
            int slashIndex = path.lastIndexOf('/');
            int dotIndex = path.lastIndexOf('.');
            String trimmedPath = slashIndex >= 0 ? path.substring(slashIndex + 1) : path;
            if (dotIndex >= 0 && dotIndex > slashIndex) {
                trimmedPath = path.substring(slashIndex + 1, dotIndex);
            }

            if ("minecraft".equals(overlay.getNamespace()) || Constants.MOD_ID.equals(overlay.getNamespace())) {
                label = trimmedPath;
            } else {
                label = overlay.getNamespace() + ":" + trimmedPath;
            }
        }

        String clippedLabel = font.plainSubstrByWidth(label, 97);
        int labelX = detailsX + (105 - font.width(clippedLabel)) / 2;
        int labelY = iconY + (29 - font.lineHeight) / 2;
        guiGraphics.drawString(font, clippedLabel, labelX, labelY, 0xFFFFFF, true);
    }

    private void renderScrollbar(GuiGraphics guiGraphics, int guiLeft, int guiTop) {
        int total = overlayTextures.size();
        if (total <= 3) {
            return;
        }

        int trackX = guiLeft + 153;
        int trackY = guiTop + 29;
        int trackHeight = 111;

        int handleHeight = Math.max(3, (int) Math.round(trackHeight * (3 / (double) total)));
        int maxOffset = Math.max(0, total - 3);
        int travel = trackHeight - handleHeight;
        int handleY = trackY + (maxOffset == 0 ? 0 : (int) Math.round((scrollOffset / (double) maxOffset) * travel));

        guiGraphics.blit(modelPickerTexture, trackX, handleY, 285, 0, 9, 1, 320, 320);
        for (int pixelOffset = 0; pixelOffset < handleHeight - 2; pixelOffset++) {
            guiGraphics.blit(modelPickerTexture, trackX, handleY + 1 + pixelOffset, 285, 1, 9, 1, 320, 320);
        }

        guiGraphics.blit(modelPickerTexture, trackX, handleY + handleHeight - 1, 285, 2, 9, 1, 320, 320);
    }
    private void returnToSpeedScreen() {
        if (minecraft == null || minecraft.player == null) {
            return;
        }

        minecraft.setScreen(new SpeedLimitSignScreen(menu, minecraft.player.getInventory(), Component.translatable("block.jrm.speed_limit_sign")));
    }
}
