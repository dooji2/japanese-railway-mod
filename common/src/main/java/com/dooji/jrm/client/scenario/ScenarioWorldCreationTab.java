package com.dooji.jrm.client.scenario;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class ScenarioWorldCreationTab extends GridLayoutTab {
    private static final Component routeTabTitle = Component.translatable("screen.jrm.create_world.tab.route");
    private static final Component scenarioTabTitle = Component.translatable("screen.jrm.create_world.tab.scenario");
    private static final Component routeModeText = Component.translatable("screen.jrm.create_world.route_mode");
    private static final Component routeModeInfo = Component.translatable("screen.jrm.create_world.route_mode.info");
    private static final Component routeTitleText = Component.translatable("screen.jrm.create_world.route_title");
    private static final Component routeDescriptionText = Component.translatable("screen.jrm.create_world.route_description");
    private static final Component routeIconText = Component.translatable("screen.jrm.create_world.route_icon");
    private static final Component routeAddIconText = Component.translatable("screen.jrm.create_world.route_add_icon");
    private static final Component scenarioTitleText = Component.translatable("screen.jrm.create_world.scenario_title");
    private static final Component scenarioDescriptionText = Component.translatable("screen.jrm.create_world.scenario_description");
    private static final Component startTimeText = Component.translatable("screen.jrm.create_world.scenario_start_time");
    private static final Component scenarioIconText = Component.translatable("screen.jrm.create_world.scenario_icon");
    private static final Component scenarioAddIconText = Component.translatable("screen.jrm.create_world.scenario_add_icon");
    private static final Component pngText = Component.translatable("screen.jrm.create_world.scenario_icon_png");
    private static final ResourceLocation unknownPackTexture = ResourceLocation.withDefaultNamespace("textures/misc/unknown_pack.png");
    private static int nextPreviewTextureId;

    private final CycleButton<Boolean> modeButton;
    private final EditBox titleBox;
    private final EditBox descriptionBox;
    private final StringWidget startTimeLabel;
    private final EditBox hourBox;
    private final EditBox minuteBox;
    private final EditBox secondBox;
    private final IconPreview iconPreview;
    private final Button iconButton;
    private final Component titleText;
    private final Component descriptionText;
    private final Component iconText;
    private final boolean showStartTime;
    private Path iconPath;
    private DynamicTexture iconTexture;

    public ScenarioWorldCreationTab(Font font) {
        this(font, true);
    }

    ScenarioWorldCreationTab(Font font, boolean routeTab) {
        super(routeTab ? routeTabTitle : scenarioTabTitle);
        this.titleText = routeTab ? routeTitleText : scenarioTitleText;
        this.descriptionText = routeTab ? routeDescriptionText : scenarioDescriptionText;
        this.iconText = routeTab ? routeIconText : scenarioIconText;
        this.showStartTime = !routeTab;

        GridLayout.RowHelper rowHelper = layout.rowSpacing(8).createRowHelper(1);
        LayoutSettings centered = rowHelper.newCellSettings().alignHorizontallyCenter();

        if (routeTab) {
            modeButton = rowHelper.addChild(CycleButton.onOffBuilder(false)
                    .withTooltip(value -> Tooltip.create(routeModeInfo))
                    .create(0, 0, 208, 20, routeModeText, (button, value) -> updateWidgets()), centered);
        } else {
            modeButton = null;
        }

        titleBox = new EditBox(font, 208, 20, titleText);
        titleBox.setMaxLength(64);
        titleBox.setSuggestion(titleText.getString());
        titleBox.setResponder(value -> titleBox.setSuggestion(value.isEmpty() ? titleText.getString() : null));
        rowHelper.addChild(titleBox, centered);

        descriptionBox = new EditBox(font, 208, 20, descriptionText);
        descriptionBox.setMaxLength(120);
        descriptionBox.setSuggestion(descriptionText.getString());
        descriptionBox.setResponder(value -> descriptionBox.setSuggestion(value.isEmpty() ? descriptionText.getString() : null));
        rowHelper.addChild(descriptionBox, centered);

        if (showStartTime) {
            hourBox = timeBox(font, 64, "08");
            minuteBox = timeBox(font, 64, "00");
            secondBox = timeBox(font, 64, "00");
            startTimeLabel = new StringWidget(startTimeText, font);
            LinearLayout timeLayout = LinearLayout.vertical().spacing(4);
            LinearLayout boxes = LinearLayout.horizontal().spacing(8);
            timeLayout.addChild(startTimeLabel);
            boxes.addChild(hourBox);
            boxes.addChild(minuteBox);
            boxes.addChild(secondBox);
            timeLayout.addChild(boxes);
            rowHelper.addChild(timeLayout, centered);
        } else {
            hourBox = null;
            minuteBox = null;
            secondBox = null;
            startTimeLabel = null;
        }

        iconPreview = new IconPreview(32, 32, iconText, this::pickIcon);
        iconButton = Button.builder(routeTab ? routeAddIconText : scenarioAddIconText, button -> pickIcon()).bounds(0, 0, 168, 34).build();
        LinearLayout iconLayout = LinearLayout.horizontal().spacing(8);
        LayoutSettings middle = LayoutSettings.defaults().alignVerticallyMiddle();
        iconLayout.addChild(iconPreview, middle);
        iconLayout.addChild(iconButton, middle);
        rowHelper.addChild(iconLayout, centered);

        updateWidgets();
    }

    public boolean enabled() {
        return modeButton == null || modeButton.getValue();
    }

    public String title() {
        return titleBox.getValue().trim();
    }

    public String description() {
        return descriptionBox.getValue().trim();
    }

    public int startSeconds() {
        if (!showStartTime) {
            return ScenarioWorldMetadata.defaultStartSeconds;
        }

        return timePart(hourBox, 23) * 3600 + timePart(minuteBox, 59) * 60 + timePart(secondBox, 59);
    }

    public Path iconPath() {
        return iconPath;
    }

    private void updateWidgets() {
        boolean enabled = enabled();
        int labelColor = enabled ? 0xFFFFFF : 0x707070;
        if (showStartTime) {
            startTimeLabel.setColor(labelColor);
        }

        titleBox.active = enabled;
        titleBox.setEditable(enabled);
        descriptionBox.active = enabled;
        descriptionBox.setEditable(enabled);
        if (showStartTime) {
            hourBox.active = enabled;
            hourBox.setEditable(enabled);
            minuteBox.active = enabled;
            minuteBox.setEditable(enabled);
            secondBox.active = enabled;
            secondBox.setEditable(enabled);
        }

        iconPreview.active = enabled;
        iconButton.active = enabled;
    }

    private static EditBox timeBox(Font font, int width, String value) {
        EditBox box = new EditBox(font, width, 20, startTimeText);
        box.setMaxLength(2);
        box.setFilter(ScenarioWorldCreationTab::timeInput);
        box.setValue(value);
        return box;
    }

    private void pickIcon() {
        String selectedPath;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer filters = stack.pointers(stack.UTF8("*.png"));
            selectedPath = TinyFileDialogs.tinyfd_openFileDialog(
                    iconText.getString(),
                    null,
                    filters,
                    pngText.getString(),
                    false
            );
        }

        if (selectedPath == null) {
            return;
        }

        Path path = Path.of(selectedPath).toAbsolutePath().normalize();
        try {
            loadIcon(path);
        } catch (IOException exception) {
            Constants.LOGGER.warn("Failed to load scenario icon preview {}", path, exception);
            return;
        }

        iconPath = path;
        iconButton.setMessage(Component.literal(path.getFileName().toString()));
    }

    private void loadIcon(Path path) throws IOException {
        try (InputStream stream = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(stream);
            int textureWidth = image.getWidth();
            int textureHeight = image.getHeight();

            if (iconTexture != null) {
                iconTexture.close();
            }

            ResourceLocation textureLocation = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/scenario_icon_preview/" + nextPreviewTextureId++);
            iconTexture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(textureLocation, iconTexture);
            iconPreview.setTexture(textureLocation, textureWidth, textureHeight);
        }
    }

    private static boolean timeInput(String value) {
        if (value.length() > 2) {
            return false;
        }

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }

        return true;
    }

    private static int timePart(EditBox box, int max) {
        String value = box.getValue().trim();
        return value.isEmpty() ? 0 : Math.min(max, Integer.parseInt(value));
    }

    private static final class IconPreview extends AbstractWidget {
        private ResourceLocation texture;
        private int textureWidth = 32;
        private int textureHeight = 32;
        private final Runnable onPress;

        private IconPreview(int width, int height, Component message, Runnable onPress) {
            super(0, 0, width, height, message);
            this.onPress = onPress;
        }

        private void setTexture(ResourceLocation texture, int textureWidth, int textureHeight) {
            this.texture = texture;
            this.textureWidth = textureWidth;
            this.textureHeight = textureHeight;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            if (texture == null) {
                guiGraphics.blit(unknownPackTexture, getX(), getY(), 0.0F, 0.0F, getWidth(), getHeight(), getWidth(), getHeight());
            } else {
                guiGraphics.blit(texture, getX(), getY(), getWidth(), getHeight(), 0.0F, 0.0F, textureWidth, textureHeight, textureWidth, textureHeight);
            }

            guiGraphics.renderOutline(getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, active ? 0xFF707070 : 0xFF404040);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (active) {
                onPress.run();
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            defaultButtonNarrationText(narrationElementOutput);
        }
    }
}
