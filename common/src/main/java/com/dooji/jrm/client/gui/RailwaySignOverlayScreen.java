package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.RailwaySignOverlayPayload;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.menu.RailwaySignOverlayMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Comparator;
import java.util.List;

public class RailwaySignOverlayScreen extends AbstractOverlayPickerScreen<RailwaySignOverlayMenu> {
    public RailwaySignOverlayScreen(RailwaySignOverlayMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected String currentOverlayId() {
        if (minecraft == null || minecraft.level == null) {
            return null;
        }

        BlockEntity blockEntity = minecraft.level.getBlockEntity(menu.getSignPos());
        if (blockEntity instanceof ObjModelBlockEntity obj && obj.isRailwaySign()) {
            return obj.getRailwaySignOverlayId();
        }

        return null;
    }

    @Override
    protected List<ResourceLocation> loadOverlayTextures(ResourceManager resourceManager) {
        return resourceManager.listResources("textures/railway_sign_overlays", path -> path.getPath().endsWith(".png"))
                .keySet()
                .stream()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
    }

    @Override
    protected void renderPreview(GuiGraphics guiGraphics, int iconX, int iconY, ResourceLocation overlay) {
        if (overlay != null) {
            guiGraphics.blit(overlay, iconX, iconY, 0, 0, 29, 29, 29, 29);
        }
    }

    @Override
    protected void saveOverlay(String overlayId) {
        Services.PLATFORM.sendToServer(new RailwaySignOverlayPayload(menu.getSignPos(), overlayId));
    }
}
