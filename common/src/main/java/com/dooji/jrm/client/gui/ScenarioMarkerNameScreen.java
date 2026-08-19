package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.ScenarioMarkerDeletePayload;
import com.dooji.jrm.network.ScenarioMarkerUpdatePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class ScenarioMarkerNameScreen extends Screen {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/scenario_screen_base.png");
    private static final int textureWidth = 600;
    private static final int textureHeight = 600;
    private static final int screenWidth = 289;
    private static final int padding = 4;
    private static final int columnGap = 1;
    private static final int fieldStartY = 8;
    private static final int fieldRowHeight = 36;
    private static final int inputOffsetY = 11;
    private static final int inputHeight = 20;
    private static final int actionButtonHeight = 16;
    private static final int actionButtonGap = 1;
    private static final int actionButtonStartY = 11;

    private final ScenarioMarkerData marker;
    private final String initialName;
    private final boolean showDisplayName;
    private final boolean showDwellSeconds;
    private final boolean showPlatformNumber;
    private final boolean showStopOffset;
    private final boolean showSoundId;
    private final boolean showSoundInterval;
    private final boolean showSoundHorizontalRadius;
    private final boolean showSoundVerticalTop;
    private final boolean showSoundVerticalBottom;
    private final int initialDwellSeconds;
    private final int initialMinDwellSeconds;
    private final String initialPlatformNumber;
    private final double initialStopOffsetMeters;
    private final String initialSoundId;
    private final double initialSoundIntervalSeconds;
    private final double initialSoundHorizontalRadius;
    private final double initialSoundVerticalTop;
    private final double initialSoundVerticalBottom;
    private EditBox nameInput;
    private EditBox dwellInput;
    private EditBox minDwellInput;
    private EditBox platformNumberInput;
    private EditBox stopOffsetInput;
    private EditBox soundIdInput;
    private EditBox soundIntervalInput;
    private EditBox soundHorizontalRadiusInput;
    private EditBox soundVerticalTopInput;
    private EditBox soundVerticalBottomInput;
    private boolean saved;
    private boolean cancelled;
    private boolean deleted;

    public ScenarioMarkerNameScreen(ScenarioMarkerData marker) {
        super(Component.translatable(titleKey(marker.markerType())));
        this.marker = marker;
        this.initialName = marker.displayName();
        this.showDisplayName = marker.markerType() == MarkerType.PLATFORM || marker.markerType() == MarkerType.SIDING || marker.markerType() == MarkerType.SOUND;
        this.showDwellSeconds = marker.markerType() == MarkerType.PLATFORM;
        this.showPlatformNumber = marker.markerType() == MarkerType.PLATFORM;
        this.showStopOffset = marker.markerType() == MarkerType.PLATFORM;
        this.showSoundId = marker.markerType() == MarkerType.SOUND;
        this.showSoundInterval = marker.markerType() == MarkerType.SOUND;
        this.showSoundHorizontalRadius = marker.markerType() == MarkerType.SOUND;
        this.showSoundVerticalTop = marker.markerType() == MarkerType.SOUND;
        this.showSoundVerticalBottom = marker.markerType() == MarkerType.SOUND;
        this.initialDwellSeconds = marker.dwellSeconds();
        this.initialMinDwellSeconds = marker.minDwellSeconds();
        this.initialPlatformNumber = marker.platformNumber();
        this.initialStopOffsetMeters = marker.stopOffsetMeters();
        this.initialSoundId = marker.soundId();
        this.initialSoundIntervalSeconds = marker.soundIntervalSeconds();
        this.initialSoundHorizontalRadius = marker.soundHorizontalRadius();
        this.initialSoundVerticalTop = marker.soundVerticalTop();
        this.initialSoundVerticalBottom = marker.soundVerticalBottom();
    }

    @Override
    protected void init() {
        super.init();

        int left = (width - screenWidth) / 2;
        int top = (height - imageHeight()) / 2;
        int contentWidth = screenWidth - padding * 2;
        int columnWidth = (contentWidth - columnGap) / 2;
        int leftColumnX = left + padding;
        int rightColumnX = leftColumnX + columnWidth + columnGap;
        int row = 0;

        if (showDisplayName) {
            nameInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, contentWidth, 64, initialName);
            row++;
        }

        if (showDwellSeconds) {
            dwellInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 5, Integer.toString(initialDwellSeconds));
            minDwellInput = addInput(rightColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 5, Integer.toString(initialMinDwellSeconds));
            row++;
            platformNumberInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 32, initialPlatformNumber);
            stopOffsetInput = addInput(rightColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 16, Double.toString(initialStopOffsetMeters));
            row++;
        }

        if (showSoundId) {
            soundIdInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, contentWidth, 256, initialSoundId);
            row++;
        }

        if (showSoundInterval) {
            soundIntervalInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 16, Double.toString(initialSoundIntervalSeconds));
            soundHorizontalRadiusInput = addInput(rightColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 16, Double.toString(initialSoundHorizontalRadius));
            row++;
        }

        if (showSoundVerticalTop) {
            soundVerticalTopInput = addInput(leftColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 16, Double.toString(initialSoundVerticalTop));
            soundVerticalBottomInput = addInput(rightColumnX, top + fieldStartY + row * fieldRowHeight + inputOffsetY, columnWidth, 16, Double.toString(initialSoundVerticalBottom));
        }

        if (showDisplayName) {
            setInitialFocus(nameInput);
        }
    }

    private EditBox addInput(int x, int y, int width, int maxLength, String value) {
        EditBox input = new EditBox(font, x, y, width, inputHeight, Component.empty());
        input.setMaxLength(maxLength);
        input.setValue(value);
        addWidget(input);
        return input;
    }

    private void save() {
        if (saved) {
            return;
        }

        String displayName = showDisplayName ? nameInput.getValue().trim() : marker.displayName();
        Services.PLATFORM.sendToServer(new ScenarioMarkerUpdatePayload(new ScenarioMarkerData(
                marker.markerType(),
                marker.markerId(),
                displayName,
                showDwellSeconds ? parseDwellSeconds() : marker.dwellSeconds(),
                showDwellSeconds ? parseMinDwellSeconds() : marker.minDwellSeconds(),
                showPlatformNumber ? parsePlatformNumber() : marker.platformNumber(),
                showStopOffset ? parseStopOffsetMeters() : marker.stopOffsetMeters(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint(),
                marker.linkedBlockPos(),
                marker.platformMarkerId(),
                marker.stopAreaSide(),
                marker.soundSupportBlockPos(),
                marker.soundPosition(),
                showSoundHorizontalRadius ? parseDouble(soundHorizontalRadiusInput, initialSoundHorizontalRadius, true) : marker.soundHorizontalRadius(),
                showSoundVerticalTop ? parseDouble(soundVerticalTopInput, initialSoundVerticalTop, true) : marker.soundVerticalTop(),
                showSoundVerticalBottom ? parseDouble(soundVerticalBottomInput, initialSoundVerticalBottom, true) : marker.soundVerticalBottom(),
                showSoundId ? parseSoundId() : marker.soundId(),
                showSoundInterval ? parseDouble(soundIntervalInput, initialSoundIntervalSeconds, true) : marker.soundIntervalSeconds(),
                marker.gantryMarker()
        )));
        saved = true;
    }

    private int parseDwellSeconds() {
        String raw = dwellInput.getValue().trim();
        if (raw.isEmpty()) {
            return initialDwellSeconds;
        }

        try {
            return Math.max(0, Integer.parseInt(raw));
        } catch (NumberFormatException exception) {
            return initialDwellSeconds;
        }
    }

    private int parseMinDwellSeconds() {
        String raw = minDwellInput.getValue().trim();
        if (raw.isEmpty()) {
            return initialMinDwellSeconds;
        }

        try {
            return Math.max(0, Integer.parseInt(raw));
        } catch (NumberFormatException exception) {
            return initialMinDwellSeconds;
        }
    }

    private String parsePlatformNumber() {
        return platformNumberInput.getValue().trim();
    }

    private double parseStopOffsetMeters() {
        return parseDouble(stopOffsetInput, initialStopOffsetMeters, true);
    }

    private String parseSoundId() {
        return soundIdInput.getValue().trim();
    }

    private double parseDouble(EditBox input, double fallback, boolean clampToZero) {
        String raw = input.getValue().trim();
        if (raw.isEmpty()) {
            return fallback;
        }

        try {
            double parsed = Double.parseDouble(raw);
            if (!Double.isFinite(parsed)) {
                return fallback;
            }

            return clampToZero ? Math.max(0.0, parsed) : parsed;
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    @Override
    public void onClose() {
        if (!cancelled && !deleted) {
            save();
        }

        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int left = (width - screenWidth) / 2;
            int top = (height - imageHeight()) / 2;
            int contentWidth = screenWidth - padding * 2;
            int buttonY = top + actionButtonY();
            int buttonWidth = (contentWidth - actionButtonGap * 2) / 3;
            int saveX = left + padding;
            int cancelX = saveX + buttonWidth + actionButtonGap;
            int deleteX = cancelX + buttonWidth + actionButtonGap;
            int deleteWidth = left + screenWidth - padding - deleteX;

            if (hover(mouseX, mouseY, saveX, buttonY, buttonWidth, actionButtonHeight)) {
                save();
                onClose();
                return true;
            }

            if (hover(mouseX, mouseY, cancelX, buttonY, buttonWidth, actionButtonHeight)) {
                cancelled = true;
                onClose();
                return true;
            }

            if (hover(mouseX, mouseY, deleteX, buttonY, deleteWidth, actionButtonHeight)) {
                cancelled = true;
                deleted = true;
                Services.PLATFORM.sendToServer(new ScenarioMarkerDeletePayload(marker.markerType(), marker.markerId()));
                onClose();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - screenWidth) / 2;
        int top = (height - imageHeight()) / 2;
        int contentWidth = screenWidth - padding * 2;
        int columnWidth = (contentWidth - columnGap) / 2;
        int leftColumnX = left + padding;
        int rightColumnX = leftColumnX + columnWidth + columnGap;
        int row = 0;

        super.render(guiGraphics, mouseX, mouseY, partialTick);
        drawNine(guiGraphics, left, top, screenWidth, imageHeight(), 0, 0, 291, 141, 5);

        if (showDisplayName) {
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_platform_marker_name.label"), leftColumnX, contentWidth, top, row);
            row++;
        }

        if (showDwellSeconds) {
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_platform_marker_name.dwell"), leftColumnX, columnWidth, top, row);
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_platform_marker_name.min_dwell"), rightColumnX, columnWidth, top, row);
            row++;
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_platform_marker_name.platform_number"), leftColumnX, columnWidth, top, row);
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_platform_marker_name.stop_offset"), rightColumnX, columnWidth, top, row);
            row++;
        }

        if (showSoundId) {
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_sound_marker_name.sound_id"), leftColumnX, contentWidth, top, row);
            row++;
        }

        if (showSoundInterval) {
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_sound_marker_name.interval"), leftColumnX, columnWidth, top, row);
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_sound_marker_name.horizontal_radius"), rightColumnX, columnWidth, top, row);
            row++;
        }

        if (showSoundVerticalTop) {
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_sound_marker_name.vertical_top"), leftColumnX, columnWidth, top, row);
            drawFieldLabel(guiGraphics, Component.translatable("screen.jrm.scenario_sound_marker_name.vertical_bottom"), rightColumnX, columnWidth, top, row);
        }

        if (showDisplayName) {
            nameInput.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (showDwellSeconds) {
            dwellInput.render(guiGraphics, mouseX, mouseY, partialTick);
            minDwellInput.render(guiGraphics, mouseX, mouseY, partialTick);
            platformNumberInput.render(guiGraphics, mouseX, mouseY, partialTick);
            stopOffsetInput.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (showSoundId) {
            soundIdInput.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (showSoundInterval) {
            soundIntervalInput.render(guiGraphics, mouseX, mouseY, partialTick);
            soundHorizontalRadiusInput.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (showSoundVerticalTop) {
            soundVerticalTopInput.render(guiGraphics, mouseX, mouseY, partialTick);
            soundVerticalBottomInput.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        int buttonY = top + actionButtonY();
        int buttonWidth = (contentWidth - actionButtonGap * 2) / 3;
        int saveX = left + padding;
        int cancelX = saveX + buttonWidth + actionButtonGap;
        int deleteX = cancelX + buttonWidth + actionButtonGap;
        int deleteWidth = left + screenWidth - padding - deleteX;
        renderActionButton(guiGraphics, saveX, buttonY, buttonWidth, hover(mouseX, mouseY, saveX, buttonY, buttonWidth, actionButtonHeight), Component.translatable("screen.jrm.scenario_marker_name.save"));
        renderActionButton(guiGraphics, cancelX, buttonY, buttonWidth, hover(mouseX, mouseY, cancelX, buttonY, buttonWidth, actionButtonHeight), Component.translatable("screen.jrm.scenario_marker_name.cancel"));
        renderActionButton(guiGraphics, deleteX, buttonY, deleteWidth, hover(mouseX, mouseY, deleteX, buttonY, deleteWidth, actionButtonHeight), Component.translatable("screen.jrm.scenario_platform_marker_name.delete"));
    }

    private void drawFieldLabel(GuiGraphics guiGraphics, Component label, int x, int width, int top, int row) {
        guiGraphics.drawCenteredString(font, label, x + width / 2, top + fieldStartY + row * fieldRowHeight, 0xFFFFFFFF);
    }

    private void renderActionButton(GuiGraphics guiGraphics, int x, int y, int width, boolean hovered, Component text) {
        drawNine(guiGraphics, x, y, width, actionButtonHeight, hovered ? 365 : 291, 54, 74, 22, 2);
        guiGraphics.drawString(font, text, x + (width - font.width(text)) / 2, y + 4, 0xFFFFFFFF, true);
    }

    private static boolean hover(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void drawNine(GuiGraphics guiGraphics, int x, int y, int width, int height, int u, int v, int textureRegionWidth, int textureRegionHeight, int corner) {
        int edgeWidth = Math.max(0, width - corner * 2);
        int edgeHeight = Math.max(0, height - corner * 2);
        int centerU = u + Math.min(corner, textureRegionWidth - 1);
        int centerV = v + Math.min(corner, textureRegionHeight - 1);

        guiGraphics.blit(texture, x, y, u, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y, u + textureRegionWidth - corner, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x, y + height - corner, u, v + textureRegionHeight - corner, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y + height - corner, u + textureRegionWidth - corner, v + textureRegionHeight - corner, corner, corner, textureWidth, textureHeight);
        if (edgeWidth > 0) {
            guiGraphics.blit(texture, x + corner, y, edgeWidth, corner, centerU, v, 1, corner, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + corner, y + height - corner, edgeWidth, corner, centerU, v + textureRegionHeight - corner, 1, corner, textureWidth, textureHeight);
        }

        if (edgeHeight > 0) {
            guiGraphics.blit(texture, x, y + corner, corner, edgeHeight, u, centerV, corner, 1, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + width - corner, y + corner, corner, edgeHeight, u + textureRegionWidth - corner, centerV, corner, 1, textureWidth, textureHeight);
        }

        if (edgeWidth > 0 && edgeHeight > 0) {
            guiGraphics.blit(texture, x + corner, y + corner, edgeWidth, edgeHeight, centerU, centerV, 1, 1, textureWidth, textureHeight);
        }
    }

    private static String titleKey(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> "screen.jrm.scenario_platform_marker_name";
            case PLATFORM_DOOR -> "screen.jrm.scenario_platform_door_marker_name";
            case SIDING -> "screen.jrm.scenario_siding_marker_name";
            case LINK -> "screen.jrm.scenario_link_marker_name";
            case SOUND -> "screen.jrm.scenario_sound_marker_name";
            case GANTRY -> "screen.jrm.scenario_gantry_marker.delete.title";
        };
    }

    private int imageHeight() {
        return actionButtonY() + actionButtonHeight + padding;
    }

    private int actionButtonY() {
        return actionButtonStartY + fieldRowCount() * fieldRowHeight;
    }

    private int fieldRowCount() {
        int rows = 0;
        if (showDisplayName) {
            rows++;
        }

        if (showDwellSeconds) {
            rows += 2;
        }

        if (showSoundId) {
            rows++;
        }

        if (showSoundInterval) {
            rows++;
        }

        if (showSoundVerticalTop) {
            rows++;
        }

        return rows;
    }
}
