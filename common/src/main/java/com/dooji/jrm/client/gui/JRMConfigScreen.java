package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.api.CompatibleModule;
import com.dooji.jrm.api.JRMApiClient;
import com.dooji.trace.TraceScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public class JRMConfigScreen extends Screen {
    private static final ResourceLocation icon = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "icon.png");
    private static final ResourceLocation configIcon = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/config_icon.png");
    private static final ResourceLocation learnIcon = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/learn_icon.png");
    private static final int contentWidth = 240;
    private static final int addonRowHeight = 24;
    private static final int maxAddonListHeight = 120;

    private final Screen parent;
    private final String version;
    private int headerY;
    private int actionButtonY;

    public JRMConfigScreen(Screen parent, String version) {
        super(Component.empty());
        this.parent = parent;
        this.version = version;
    }

    @Override
    protected void init() {
        List<CompatibleModule> addons = JRMApiClient.compatibleModules();

        int iconSize = 29;
        int headerGap = 12;
        int buttonGap = 8;
        int backButtonGap = 4;
        int listHeight = addons.isEmpty() ? 0 : maxAddonListHeight;
        int contentHeight = iconSize + headerGap + listHeight + (addons.isEmpty() ? 0 : buttonGap) + 20 + backButtonGap + 20;
        headerY = (height - contentHeight) / 2;
        int listTop = headerY + iconSize + headerGap;
        if (!addons.isEmpty()) {
            AddonList list = new AddonList(minecraft, contentWidth, listHeight, listTop, addons);
            list.setX(width / 2 - contentWidth / 2);
            addRenderableWidget(list);
        }

        int buttonWidth = (contentWidth - 4) / 2;
        int buttonX = width / 2 - contentWidth / 2;
        int buttonY = listTop + listHeight + (addons.isEmpty() ? 0 : buttonGap);
        actionButtonY = buttonY;
        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.config.configuration"), button -> minecraft.setScreen(new JRMSettingsScreen(this)))
                .bounds(buttonX, buttonY, buttonWidth, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.config.learn"), button -> minecraft.setScreen(new TraceScreen(
                this,
                Component.translatable("screen.jrm.learn.title"),
                JRMLearnScenes.categories(),
                Component.translatable("screen.jrm.learn.replay")
        )))
                .bounds(buttonX + buttonWidth + 4, buttonY, buttonWidth, 20)
                .build()).active = minecraft.level != null;
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(buttonX, buttonY + 20 + backButtonGap, contentWidth, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int iconSize = 29;
        int textWidth = Math.max(font.width(Constants.MOD_NAME), font.width("v" + version));
        int headerX = width / 2 - (iconSize + 6 + textWidth) / 2;
        int textY = headerY + (iconSize - font.lineHeight * 2) / 2;
        guiGraphics.blit(icon, headerX, headerY, 0, 0, iconSize, iconSize, iconSize, iconSize);
        guiGraphics.drawString(font, Constants.MOD_NAME, headerX + iconSize + 6, textY, 0xFFFFFF, false);
        guiGraphics.drawString(font, "v" + version, headerX + iconSize + 6, textY + font.lineHeight, 0x808080, false);

        int buttonWidth = (contentWidth - 4) / 2;
        int buttonX = width / 2 - contentWidth / 2;
        guiGraphics.blit(configIcon, buttonX + 4, actionButtonY + 2, 0, 0, 16, 16, 16, 16);
        guiGraphics.blit(learnIcon, buttonX + buttonWidth + 8, actionButtonY + 1, 0, 0, 17, 17, 17, 17);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private static String fit(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    private static final class AddonList extends ObjectSelectionList<AddonEntry> {
        private AddonList(Minecraft minecraft, int width, int height, int top, List<CompatibleModule> addons) {
            super(minecraft, width, height, top, addonRowHeight);
            addons.forEach(addon -> addEntry(new AddonEntry(addon)));
        }

        @Override
        public int getRowWidth() {
            return width;
        }
    }

    private static final class AddonEntry extends ObjectSelectionList.Entry<AddonEntry> {
        private final CompatibleModule addon;

        private AddonEntry(CompatibleModule addon) {
            this.addon = addon;
        }

        @Override
        public Component getNarration() {
            return CommonComponents.joinForNarration(Component.literal(addon.name()), Component.literal(addon.description()));
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            ResourceLocation addonIcon = ResourceLocation.tryParse(addon.iconPath());
            if (addonIcon != null) {
                guiGraphics.blit(addonIcon, x + 4, y + 4, 0, 0, 16, 16, 16, 16);
            }

            Font font = Minecraft.getInstance().font;
            int textX = x + 22;
            int textWidth = rowWidth - 24;
            int textY = y + (rowHeight - font.lineHeight * 2) / 2;
            guiGraphics.drawString(font, fit(font, addon.name(), textWidth), textX, textY, 0xFFFFFF, false);
            guiGraphics.drawString(font, fit(font, addon.description(), textWidth), textX, textY + font.lineHeight, 0x808080, false);
        }
    }
}
