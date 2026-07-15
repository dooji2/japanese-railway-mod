package com.dooji.trace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;

public class TraceScreen extends Screen {
    private final Screen parent;
    private final List<TraceCategory> categories;
    private final Component replay;

    public TraceScreen(Screen parent, Component title, List<TraceCategory> categories, Component replay) {
        super(title);
        this.parent = parent;
        this.categories = categories;
        this.replay = replay;
    }

    @Override
    protected void init() {
        addRenderableWidget(new CategoryList(minecraft));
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

    private final class CategoryList extends ObjectSelectionList<CategoryEntry> {
        private CategoryList(Minecraft minecraft) {
            super(minecraft, TraceScreen.this.width, TraceScreen.this.height - 68, 32, 36);
            categories.forEach(category -> addEntry(new CategoryEntry(category)));
        }

        @Override
        public int getRowWidth() {
            return Math.min(280, TraceScreen.this.width - 40);
        }
    }

    private final class CategoryEntry extends ObjectSelectionList.Entry<CategoryEntry> {
        private final TraceCategory category;

        private CategoryEntry(TraceCategory category) {
            this.category = category;
        }

        @Override
        public Component getNarration() {
            return CommonComponents.joinForNarration(category.title(), category.description());
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            guiGraphics.drawString(font, category.title(), x, y + 2, 0xFFFFFF, false);
            guiGraphics.drawString(font, category.description(), x, y + 13, 0x808080, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }

            minecraft.setScreen(new TraceCategoryScreen(TraceScreen.this, category, replay));
            return true;
        }
    }
}
