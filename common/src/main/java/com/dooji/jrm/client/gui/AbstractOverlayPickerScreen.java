package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.ArrayList;
import java.util.List;

abstract class AbstractOverlayPickerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    protected static final ResourceLocation modelPickerTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/model_picker_base.png");

    private final List<ResourceLocation> overlayTextures = new ArrayList<>();
    private int selectedIndex = 0;
    private int scrollOffset = 0;
    private boolean selectionLoaded = false;
    private boolean saved = false;

    protected AbstractOverlayPickerScreen(T menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        overlayTextures.clear();
        overlayTextures.add(null);
        overlayTextures.addAll(loadOverlayTextures(Minecraft.getInstance().getResourceManager()));
        selectedIndex = 0;
        scrollOffset = 0;
        selectionLoaded = false;
        saved = false;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (selectionLoaded || minecraft == null || minecraft.level == null) {
            return;
        }

        String currentOverlayId = currentOverlayId();
        if (currentOverlayId == null) {
            return;
        }

        selectedIndex = 0;
        for (int index = 1; index < overlayTextures.size(); index++) {
            if (overlayTextures.get(index).toString().equals(currentOverlayId)) {
                selectedIndex = index;
                break;
            }
        }

        selectionLoaded = true;
    }

    @Override
    public void onClose() {
        save();
        afterClose();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scrollOffset--;
            clampScrollOffset();
            return true;
        }

        if (scrollY < 0) {
            scrollOffset++;
            clampScrollOffset();
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiLeft = (this.width - 169) / 2;
        int guiTop = (this.height - 125) / 2;

        if (button == 0) {
            for (int i = scrollOffset; i < scrollOffset + 3 && i < overlayTextures.size(); i++) {
                int index = i - scrollOffset;
                int x = guiLeft + 7;
                int y = guiTop + 7 + (37 * index);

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
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int guiLeft = (this.width - 169) / 2;
        int guiTop = (this.height - 125) / 2;
        guiGraphics.blit(modelPickerTexture, guiLeft, guiTop, 0, 0, 163, 125, 320, 320);
        guiGraphics.blit(modelPickerTexture, guiLeft + 163, guiTop, 279, 0, 6, 125, 320, 320);

        clampScrollOffset();
        guiGraphics.enableScissor(guiLeft + 7, guiTop + 7, guiLeft + 150, guiTop + 118);
        for (int i = scrollOffset; i < scrollOffset + 3 && i < overlayTextures.size(); i++) {
            renderButton(guiGraphics, guiLeft, guiTop, mouseX, mouseY, i - scrollOffset, overlayTextures.get(i), i == selectedIndex);
        }
        guiGraphics.disableScissor();

        if (overlayTextures.size() > 3) {
            renderScrollbar(guiGraphics, guiLeft, guiTop);
        }

        super.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
    }

    protected void afterClose() {
        super.onClose();
    }

    protected abstract String currentOverlayId();

    protected abstract List<ResourceLocation> loadOverlayTextures(ResourceManager resourceManager);

    protected abstract void renderPreview(GuiGraphics guiGraphics, int iconX, int iconY, ResourceLocation overlay);

    protected abstract void saveOverlay(String overlayId);

    private void save() {
        if (saved || !selectionLoaded || minecraft == null || minecraft.player == null) {
            return;
        }

        ResourceLocation selected = selectedIndex > 0 && selectedIndex < overlayTextures.size() ? overlayTextures.get(selectedIndex) : null;
        saveOverlay(selected != null ? selected.toString() : "");
        saved = true;
    }

    private void clampScrollOffset() {
        int maxOffset = Math.max(0, overlayTextures.size() - 3);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
    }

    private void renderButton(
            GuiGraphics guiGraphics, int guiLeft, int guiTop, int mouseX,
            int mouseY, int index, ResourceLocation overlay, boolean isActive
    ) {
        int x = guiLeft + 7;
        int y = guiTop + 7 + (37 * index);
        int iconX = x + 4;
        int iconY = y + 4;
        int detailsX = iconX + 29 + 1;

        boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
        if (isActive) {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 162, 143, 37, 320, 320);
        } else if (isHovered) {
            guiGraphics.blit(modelPickerTexture, x, y, 143, 125, 143, 37, 320, 320);
        } else {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 125, 143, 37, 320, 320);
        }

        renderPreview(guiGraphics, iconX, iconY, overlay);

        String clippedLabel = font.plainSubstrByWidth(overlayLabel(overlay), 97);
        int labelX = detailsX + (105 - font.width(clippedLabel)) / 2;
        int labelY = iconY + (29 - font.lineHeight) / 2;
        guiGraphics.drawString(font, clippedLabel, labelX, labelY, 0xFFFFFF, true);
    }

    private void renderScrollbar(GuiGraphics guiGraphics, int guiLeft, int guiTop) {
        int total = overlayTextures.size();
        if (total <= 3) {
            return;
        }

        int trackX = guiLeft + 152;
        int trackY = guiTop + 7;
        int trackHeight = 111;

        int handleHeight = Math.max(3, (int) Math.round(trackHeight * (3 / (double) total)));
        int maxOffset = Math.max(0, total - 3);
        int travel = trackHeight - handleHeight;
        int handleY = trackY + (maxOffset == 0 ? 0 : (int) Math.round((scrollOffset / (double) maxOffset) * travel));

        guiGraphics.blit(modelPickerTexture, trackX, handleY, 284, 0, 10, 1, 320, 320);
        for (int pixelOffset = 0; pixelOffset < handleHeight - 2; pixelOffset++) {
            guiGraphics.blit(modelPickerTexture, trackX, handleY + 1 + pixelOffset, 284, 1, 10, 1, 320, 320);
        }

        guiGraphics.blit(modelPickerTexture, trackX, handleY + handleHeight - 1, 284, 2, 10, 1, 320, 320);
    }

    private static String overlayLabel(ResourceLocation overlay) {
        if (overlay == null) {
            return "none";
        }

        String path = overlay.getPath();
        int slashIndex = path.lastIndexOf('/');
        int dotIndex = path.lastIndexOf('.');
        String trimmedPath = slashIndex >= 0 ? path.substring(slashIndex + 1) : path;
        if (dotIndex >= 0 && dotIndex > slashIndex) {
            trimmedPath = path.substring(slashIndex + 1, dotIndex);
        }

        if ("minecraft".equals(overlay.getNamespace()) || Constants.MOD_ID.equals(overlay.getNamespace())) {
            return trimmedPath;
        }

        return overlay.getNamespace() + ":" + trimmedPath;
    }
}
