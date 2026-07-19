package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;

public final class JRMConfigButton extends AbstractButton {
    private static final ResourceLocation icon = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/settings_icon.png");
    private final Screen parent;
    private final String version;

    public JRMConfigButton(Screen parent, String version, int x, int y) {
        super(x, y, 12, 12, Component.empty());
        this.parent = parent;
        this.version = version;
        setTooltip(Tooltip.create(Component.translatable("screen.jrm.config.configure")));
    }

    public static boolean isJRMTab(CreativeModeTab tab) {
        ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return id != null && Constants.MOD_ID.equals(id.getNamespace());
    }

    @Override
    public void onPress() {
        Minecraft.getInstance().setScreen(new JRMConfigScreen(parent, version));
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.blit(icon, getX() + 2, getY() + 2, 8, 8, 0.0f, 0.0f, 12, 12, 12, 12);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
        narrationElementOutput.add(NarratedElementType.TITLE, Component.translatable("screen.jrm.config.configure"));
    }
}
