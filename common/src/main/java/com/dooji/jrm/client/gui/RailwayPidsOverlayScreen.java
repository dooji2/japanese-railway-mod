package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.scenario.render.RailwayPidsScreen;
import com.dooji.jrm.network.RailwayPidsOverlayPayload;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class RailwayPidsOverlayScreen extends AbstractContainerScreen<RailwayPidsMenu> {
    private final List<ResourceLocation> overlayTextures = new ArrayList<>();
    private int selectedIndex = 0;
    private double scrollAmount = 0.0;
    private boolean selectionLoaded = false;
    private boolean saved = false;
    private boolean cancelled = false;

    public RailwayPidsOverlayScreen(RailwayPidsMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = 308;
        imageHeight = 320;
    }

    @Override
    protected void init() {
        super.init();
        loadOverlayTextures();

        int sidePadding = 14;
        int buttonGap = 8;
        int buttonHeight = 24;
        int buttonWidth = imageWidth - sidePadding * 2;
        int cancelY = topPos + imageHeight - sidePadding - buttonHeight;
        int saveY = cancelY - buttonGap - buttonHeight;
        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.railway_pids_overlay.save"), button -> {
            save();
            returnToPidsScreen();
        }).bounds(leftPos + sidePadding, saveY, buttonWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.railway_pids_overlay.cancel"), button -> {
            cancelled = true;
            returnToPidsScreen();
        }).bounds(leftPos + sidePadding, cancelY, buttonWidth, buttonHeight).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();

        if (!selectionLoaded && minecraft != null && minecraft.level != null) {
            BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getBlockPos());
            if (blockEntity instanceof ObjModelBlockEntity obj && obj.isRailwayPids()) {
                String currentId = obj.getRailwayPidsOverlayId();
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
        if (!cancelled) {
            save();
        }

        returnToPidsScreen();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int contentHeight = contentHeight();
        int viewHeight = gridViewportHeight();
        int maxScroll = Math.max(0, contentHeight - viewHeight);
        scrollAmount = Math.max(0.0, Math.min(maxScroll, scrollAmount - scrollY * 20.0));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int sidePadding = 14;
            int gridTop = 14;
            int tileWidth = 136;
            int tileHeight = 50;
            int tileGap = 10;
            int listLeft = leftPos + sidePadding;
            int listRight = leftPos + imageWidth - sidePadding;
            int viewTop = topPos + gridTop;
            int viewBottom = viewTop + gridViewportHeight();
            if (mouseX >= listLeft && mouseX <= listRight && mouseY >= viewTop && mouseY <= viewBottom) {
                int relativeY = (int) (mouseY - viewTop + scrollAmount);
                int row = relativeY / (tileHeight + tileGap);
                int column = mouseX < listLeft + tileWidth ? 0 : 1;
                int index = row * 2 + column;
                if (column == 1 && mouseX > listLeft + tileWidth + tileGap + tileWidth) {
                    index = -1;
                }

                if (index >= 0 && index < overlayTextures.size() && isInsideTile(mouseX, mouseY, index)) {
                    selectedIndex = index;
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int sidePadding = 14;
        int gridTop = 14;
        int tileWidth = 136;
        int tileHeight = 50;
        int tileGap = 10;
        int listLeft = leftPos + sidePadding;
        int listRight = leftPos + imageWidth - sidePadding;
        int viewTop = topPos + gridTop;
        int viewBottom = viewTop + gridViewportHeight();

        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.enableScissor(listLeft, viewTop, listRight, viewBottom);

        for (int index = 0; index < overlayTextures.size(); index++) {
            int row = index / 2;
            int column = index % 2;
            int tileLeft = listLeft + column * (tileWidth + tileGap);
            int tileTop = viewTop + row * (tileHeight + tileGap) - (int) scrollAmount;
            int tileBottom = tileTop + tileHeight;
            if (tileBottom < viewTop || tileTop > viewBottom) {
                continue;
            }

            guiGraphics.fill(tileLeft, tileTop, tileLeft + tileWidth, tileTop + tileHeight, 0xFFFFFFFF);

            ResourceLocation overlay = overlayTextures.get(index);
            if (index != 0 && overlay != null) {
                guiGraphics.blit(overlay, tileLeft, tileTop, 0, 0, tileWidth, tileHeight, tileWidth, tileHeight);
            }
        }

        guiGraphics.disableScissor();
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
        Services.PLATFORM.sendToServer(new RailwayPidsOverlayPayload(menu.getBlockPos(), selected != null ? selected.toString() : ""));
        saved = true;
    }

    private void loadOverlayTextures() {
        overlayTextures.clear();
        overlayTextures.add(null);

        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        overlayTextures.addAll(resourceManager.listResources("textures/pids_overlays", path -> path.getPath().endsWith(".png"))
                .keySet()
                .stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList());
    }

    private int gridViewportHeight() {
        return imageHeight - 14 - 14 - 8 - 24 * 2 - 8;
    }

    private int contentHeight() {
        int tileHeight = 50;
        int tileGap = 10;
        int rows = Math.max(1, (overlayTextures.size() + 1) / 2);
        return rows * tileHeight + Math.max(0, rows - 1) * tileGap;
    }

    private boolean isInsideTile(double mouseX, double mouseY, int index) {
        int sidePadding = 14;
        int gridTop = 14;
        int tileWidth = 136;
        int tileHeight = 50;
        int tileGap = 10;
        int row = index / 2;
        int column = index % 2;
        int tileLeft = leftPos + sidePadding + column * (tileWidth + tileGap);
        int tileTop = topPos + gridTop + row * (tileHeight + tileGap) - (int) scrollAmount;
        int tileRight = tileLeft + tileWidth;
        int tileBottom = tileTop + tileHeight;
        return mouseX >= tileLeft && mouseX <= tileRight && mouseY >= tileTop && mouseY <= tileBottom;
    }

    private void returnToPidsScreen() {
        if (minecraft == null || minecraft.player == null) {
            return;
        }

        minecraft.setScreen(new RailwayPidsScreen(menu, minecraft.player.getInventory(), Component.translatable("screen.jrm.railway_pids.title")));
    }
}
