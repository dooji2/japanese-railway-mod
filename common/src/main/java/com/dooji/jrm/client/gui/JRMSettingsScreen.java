package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.config.JRMClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class JRMSettingsScreen extends Screen {
    private final Screen parent;

    public JRMSettingsScreen(Screen parent) {
        super(Component.translatable("screen.jrm.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(new SettingsList(minecraft));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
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
        JRMClientConfig.save();
        minecraft.setScreen(parent);
    }

    private final class SettingsList extends ContainerObjectSelectionList<SettingEntry> {
        private SettingsList(Minecraft minecraft) {
            super(minecraft, JRMSettingsScreen.this.width, JRMSettingsScreen.this.height - 68, 32, 36);
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.track_render_distance"),
                    Component.translatable("screen.jrm.settings.track_render_distance.description"),
                    new DistanceSlider(JRMClientConfig.railRenderDistanceChunks(), false, JRMClientConfig::setRailRenderDistanceChunks)
            ));
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.train_render_distance"),
                    Component.translatable("screen.jrm.settings.train_render_distance.description"),
                    new DistanceSlider(JRMClientConfig.trainRenderDistanceChunks(), true, JRMClientConfig::setTrainRenderDistanceChunks)
            ));
            addEntry(new ToggleEntry(
                    Component.translatable("screen.jrm.settings.hide_current_consist"),
                    Component.translatable("screen.jrm.settings.hide_current_consist.description"),
                    JRMClientConfig.hideCurrentConsist(), JRMClientConfig::setHideCurrentConsist
            ));
            addEntry(new ToggleEntry(
                    Component.translatable("screen.jrm.settings.persistent_hints"),
                    Component.translatable("screen.jrm.settings.persistent_hints.description"),
                    JRMClientConfig.persistentHints(), JRMClientConfig::setPersistentHints
            ));
            addEntry(new ToggleEntry(
                    Component.translatable("screen.jrm.settings.text_driving_hud"),
                    Component.translatable("screen.jrm.settings.text_driving_hud.description"),
                    JRMClientConfig.textDrivingHud(), JRMClientConfig::setTextDrivingHud
            ));
            addEntry(new ToggleEntry(
                    Component.translatable("screen.jrm.settings.reduce_visual_effects"),
                    Component.translatable("screen.jrm.settings.reduce_visual_effects.description"),
                    JRMClientConfig.reduceVisualEffects(), JRMClientConfig::setReduceVisualEffects
            ));
            addEntry(new ToggleEntry(
                    Component.translatable("screen.jrm.settings.train_collision_boxes"),
                    Component.translatable("screen.jrm.settings.train_collision_boxes.description"),
                    JRMClientConfig.showTrainCollisionBoxes(), JRMClientConfig::setShowTrainCollisionBoxes
            ));
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.train_volume"),
                    Component.translatable("screen.jrm.settings.train_volume.description"),
                    new VolumeSlider(JRMClientConfig.trainVolume(), JRMClientConfig::setTrainVolume)
            ));
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.script_sound_volume"),
                    Component.translatable("screen.jrm.settings.script_sound_volume.description"),
                    new VolumeSlider(JRMClientConfig.scriptSoundVolume(), JRMClientConfig::setScriptSoundVolume)
            ));
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.sound_marker_volume"),
                    Component.translatable("screen.jrm.settings.sound_marker_volume.description"),
                    new VolumeSlider(JRMClientConfig.soundMarkerVolume(), JRMClientConfig::setSoundMarkerVolume)
            ));
            addEntry(new SliderEntry(
                    Component.translatable("screen.jrm.settings.railway_crossing_volume"),
                    Component.translatable("screen.jrm.settings.railway_crossing_volume.description"),
                    new VolumeSlider(JRMClientConfig.railwayCrossingVolume(), JRMClientConfig::setRailwayCrossingVolume)
            ));
        }

        @Override
        public int getRowWidth() {
            return Math.min(280, JRMSettingsScreen.this.width - 40);
        }
    }

    private abstract class SettingEntry extends ContainerObjectSelectionList.Entry<SettingEntry> {
        protected final AbstractWidget control;
        private final ScrollingText title;
        private final ScrollingText description;

        private SettingEntry(Component title, Component description, AbstractWidget control) {
            this.control = control;
            this.title = new ScrollingText(title, font, 0xFFFFFF);
            this.description = new ScrollingText(description, font, 0x808080);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(control);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(control);
        }

        protected void renderText(GuiGraphics guiGraphics, int x, int y, int width, int mouseX, int mouseY, float partialTick) {
            title.setRectangle(width, font.lineHeight, x, y - 1);
            description.setRectangle(width, font.lineHeight, x, y + 10);
            title.render(guiGraphics, mouseX, mouseY, partialTick);
            description.render(guiGraphics, mouseX, mouseY, partialTick);
        }
    }

    private final class ToggleEntry extends SettingEntry {
        private ToggleEntry(Component title, Component description, boolean selected, Consumer<Boolean> update) {
            super(title, description, Checkbox.builder(Component.empty(), JRMSettingsScreen.this.font)
                    .selected(selected)
                    .onValueChange((checkbox, value) -> update.accept(value))
                    .build());
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int boxSize = Checkbox.getBoxSize(font);
            control.setX(x);
            control.setY(y + 3);
            control.setWidth(rowWidth);
            control.render(guiGraphics, mouseX, mouseY, partialTick);
            renderText(guiGraphics, x + boxSize + 4, y + 2, rowWidth - boxSize - 4, mouseX, mouseY, partialTick);
        }
    }

    private final class SliderEntry extends SettingEntry {
        private SliderEntry(Component title, Component description, AbstractSliderButton slider) {
            super(title, description, slider);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            int textY = y + 2;
            control.setX(x + rowWidth - control.getWidth());
            control.setY(textY);
            control.render(guiGraphics, mouseX, mouseY, partialTick);
            renderText(guiGraphics, x, textY, rowWidth - control.getWidth() - 8, mouseX, mouseY, partialTick);
        }
    }

    private static final class ScrollingText extends AbstractStringWidget {
        private ScrollingText(Component text, Font font, int color) {
            super(0, 0, 0, font.lineHeight, text, font);
            setColor(color);
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            if (getFont().width(getMessage()) <= getWidth()) {
                guiGraphics.drawString(getFont(), getMessage(), getX(), getY() + 1, getColor(), false);
                return;
            }

            renderScrollingString(guiGraphics, getFont(), getMessage(), getX(), getX(), getY() - 1, getRight(), getBottom() + 1, getColor());
        }
    }

    private static final class DistanceSlider extends AbstractSliderButton {
        private final boolean includeDefault;
        private final IntConsumer update;

        private DistanceSlider(int distance, boolean includeDefault, IntConsumer update) {
            super(0, 0, 90, 20, Component.empty(), distance == 0 ? 1.0 : (distance - 2) / (double) (32 - 2 + (includeDefault ? 1 : 0)));
            this.includeDefault = includeDefault;
            this.update = update;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int distance = distance();
            setMessage(distance == 0 ? Component.translatable("screen.jrm.settings.minecraft_default") : Component.translatable("screen.jrm.settings.chunks", distance));
        }

        @Override
        protected void applyValue() {
            update.accept(distance());
        }

        private int distance() {
            int steps = 32 - 2 + (includeDefault ? 1 : 0);
            int step = (int) Math.round(value * steps);
            return includeDefault && step == steps ? 0 : 2 + step;
        }
    }

    private static final class VolumeSlider extends AbstractSliderButton {
        private final Consumer<Float> update;

        private VolumeSlider(float volume, Consumer<Float> update) {
            super(0, 0, 90, 20, Component.empty(), volume);
            this.update = update;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("screen.jrm.settings.percent", Math.round(value * 100.0)));
        }

        @Override
        protected void applyValue() {
            update.accept((float) value);
        }
    }
}
