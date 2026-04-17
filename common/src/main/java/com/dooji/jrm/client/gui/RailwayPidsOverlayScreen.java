package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.scenario.render.RailwayPidsScreen;
import com.dooji.jrm.network.RailwayPidsOverlayPayload;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Comparator;
import java.util.List;

public class RailwayPidsOverlayScreen extends AbstractOverlayPickerScreen<RailwayPidsMenu> {
    public RailwayPidsOverlayScreen(RailwayPidsMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected String currentOverlayId() {
        if (minecraft == null || minecraft.level == null) {
            return null;
        }

        BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getBlockPos());
        if (blockEntity instanceof ObjModelBlockEntity obj && obj.isRailwayPids()) {
            return obj.getRailwayPidsOverlayId();
        }

        return null;
    }

    @Override
    protected List<ResourceLocation> loadOverlayTextures(ResourceManager resourceManager) {
        return resourceManager.listResources("textures/pids_overlays", path -> path.getPath().endsWith(".png"))
                .keySet()
                .stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
    }

    @Override
    protected void renderPreview(GuiGraphics guiGraphics, int iconX, int iconY, ResourceLocation overlay) {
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
    }

    @Override
    protected void saveOverlay(String overlayId) {
        Services.PLATFORM.sendToServer(new RailwayPidsOverlayPayload(menu.getBlockPos(), overlayId));
    }

    @Override
    protected void afterClose() {
        if (minecraft == null || minecraft.player == null) {
            return;
        }

        minecraft.setScreen(new RailwayPidsScreen(menu, minecraft.player.getInventory(), Component.translatable("screen.jrm.railway_pids.title")));
    }
}
