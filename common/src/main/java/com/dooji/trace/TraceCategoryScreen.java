package com.dooji.trace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class TraceCategoryScreen extends Screen {
    private final Screen parent;
    private final TraceCategory category;
    private final Component replay;

    public TraceCategoryScreen(Screen parent, TraceCategory category, Component replay) {
        super(category.title());
        this.parent = parent;
        this.category = category;
        this.replay = replay;
    }

    @Override
    protected void init() {
        addRenderableWidget(new GuideList(minecraft, category));
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(width / 2 - 75, height - 28, 150, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, (32 - font.lineHeight) / 2, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private final class GuideList extends ObjectSelectionList<GuideEntry> {
        private GuideList(Minecraft minecraft, TraceCategory category) {
            super(minecraft, TraceCategoryScreen.this.width, TraceCategoryScreen.this.height - 68, 32, 36);
            category.guides().forEach(guide -> addEntry(new GuideEntry(guide)));
        }

        @Override
        public int getRowWidth() {
            return Math.min(280, TraceCategoryScreen.this.width - 40);
        }
    }

    private final class GuideEntry extends ObjectSelectionList.Entry<GuideEntry> {
        private final TraceGuide guide;

        private GuideEntry(TraceGuide guide) {
            this.guide = guide;
        }

        @Override
        public Component getNarration() {
            return CommonComponents.joinForNarration(guide.title(), guide.description());
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            guiGraphics.drawString(font, font.plainSubstrByWidth(guide.title().getString(), rowWidth), x, y + 2, 0xFFFFFF, false);
            guiGraphics.drawString(font, font.plainSubstrByWidth(guide.description().getString(), rowWidth), x, y + 13, 0x808080, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }

            minecraft.setScreen(new TraceGuideScreen(TraceCategoryScreen.this, guide, replay));
            return true;
        }
    }
}
