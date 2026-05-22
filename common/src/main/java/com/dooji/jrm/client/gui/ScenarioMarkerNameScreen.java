package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.ScenarioMarkerDeletePayload;
import com.dooji.jrm.network.ScenarioMarkerUpdatePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ScenarioMarkerNameScreen extends Screen {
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

        int imageWidth = 176;
        int imageHeight = imageHeight();
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;

        int padding = 12;
        int centerX = left + imageWidth / 2;
        int contentY = top + padding + 12;
        int inputWidth = 96;
        int inputHeight = 20;
        int buttonWidth = 52;
        int buttonHeight = 20;
        int gap = 8;
        int buttonStartX;

        if (showDisplayName) {
            nameInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            nameInput.setMaxLength(64);
            nameInput.setValue(initialName);
            nameInput.setFocused(true);
            addRenderableWidget(nameInput);
            contentY += 42;
        }

        if (showDwellSeconds) {
            dwellInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            dwellInput.setMaxLength(5);
            dwellInput.setValue(Integer.toString(initialDwellSeconds));
            addRenderableWidget(dwellInput);
            contentY += 42;

            minDwellInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            minDwellInput.setMaxLength(5);
            minDwellInput.setValue(Integer.toString(initialMinDwellSeconds));
            addRenderableWidget(minDwellInput);
            contentY += 42;

            platformNumberInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            platformNumberInput.setMaxLength(32);
            platformNumberInput.setValue(initialPlatformNumber);
            addRenderableWidget(platformNumberInput);
            contentY += 42;

            stopOffsetInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            stopOffsetInput.setMaxLength(16);
            stopOffsetInput.setValue(Double.toString(initialStopOffsetMeters));
            addRenderableWidget(stopOffsetInput);
            contentY += 42;
        }

        if (showSoundId) {
            soundIdInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            soundIdInput.setMaxLength(256);
            soundIdInput.setValue(initialSoundId);
            addRenderableWidget(soundIdInput);
            contentY += 42;
        }

        if (showSoundInterval) {
            soundIntervalInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            soundIntervalInput.setMaxLength(16);
            soundIntervalInput.setValue(Double.toString(initialSoundIntervalSeconds));
            addRenderableWidget(soundIntervalInput);
            contentY += 42;
        }

        if (showSoundHorizontalRadius) {
            soundHorizontalRadiusInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            soundHorizontalRadiusInput.setMaxLength(16);
            soundHorizontalRadiusInput.setValue(Double.toString(initialSoundHorizontalRadius));
            addRenderableWidget(soundHorizontalRadiusInput);
            contentY += 42;
        }

        if (showSoundVerticalTop) {
            soundVerticalTopInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            soundVerticalTopInput.setMaxLength(16);
            soundVerticalTopInput.setValue(Double.toString(initialSoundVerticalTop));
            addRenderableWidget(soundVerticalTopInput);
            contentY += 42;
        }

        if (showSoundVerticalBottom) {
            soundVerticalBottomInput = new EditBox(font, centerX - inputWidth / 2, contentY + 14, inputWidth, inputHeight, Component.empty());
            soundVerticalBottomInput.setMaxLength(16);
            soundVerticalBottomInput.setValue(Double.toString(initialSoundVerticalBottom));
            addRenderableWidget(soundVerticalBottomInput);
            contentY += 42;
        }

        int buttonY = contentY;
        buttonStartX = centerX - (buttonWidth * 3 + gap * 2) / 2;

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.scenario_marker_name.save"), button -> {
            save();
            onClose();
        }).bounds(buttonStartX, buttonY, buttonWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.scenario_marker_name.cancel"), button -> {
            cancelled = true;
            onClose();
        }).bounds(buttonStartX + buttonWidth + gap, buttonY, buttonWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.scenario_platform_marker_name.delete"), button -> {
            cancelled = true;
            deleted = true;
            Services.PLATFORM.sendToServer(new ScenarioMarkerDeletePayload(marker.markerType(), marker.markerId()));
            onClose();
        }).bounds(buttonStartX + (buttonWidth + gap) * 2, buttonY, buttonWidth, buttonHeight).build());

        if (showDisplayName) {
            setInitialFocus(nameInput);
        }
    }

    private void save() {
        if (saved) {
            return;
        }

        String displayName = showDisplayName && nameInput != null ? nameInput.getValue().trim() : marker.displayName();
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
                showSoundInterval ? parseDouble(soundIntervalInput, initialSoundIntervalSeconds, true) : marker.soundIntervalSeconds()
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
        return platformNumberInput == null ? initialPlatformNumber : platformNumberInput.getValue().trim();
    }

    private double parseStopOffsetMeters() {
        return parseDouble(stopOffsetInput, initialStopOffsetMeters, true);
    }

    private String parseSoundId() {
        return soundIdInput == null ? initialSoundId : soundIdInput.getValue().trim();
    }

    private double parseDouble(EditBox input, double fallback, boolean clampToZero) {
        if (input == null) {
            return fallback;
        }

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
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int imageWidth = 176;
        int imageHeight = imageHeight();
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;
        guiGraphics.drawCenteredString(font, title, left + imageWidth / 2, top + 8, 0xFFFFFF);
        int contentY = top + 24;
        if (showDisplayName) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.label"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showDwellSeconds) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.dwell"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.min_dwell"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.platform_number"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.stop_offset"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showSoundId) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_sound_marker_name.sound_id"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showSoundInterval) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_sound_marker_name.interval"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showSoundHorizontalRadius) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_sound_marker_name.horizontal_radius"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showSoundVerticalTop) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_sound_marker_name.vertical_top"), left + imageWidth / 2, contentY, 0xAAAAAA);
            contentY += 42;
        }
        if (showSoundVerticalBottom) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_sound_marker_name.vertical_bottom"), left + imageWidth / 2, contentY, 0xAAAAAA);
        }
    }

    private static String titleKey(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> "screen.jrm.scenario_platform_marker_name";
            case PLATFORM_DOOR -> "screen.jrm.scenario_platform_door_marker_name";
            case SIDING -> "screen.jrm.scenario_siding_marker_name";
            case LINK -> "screen.jrm.scenario_link_marker_name";
            case SOUND -> "screen.jrm.scenario_sound_marker_name";
        };
    }

    private int imageHeight() {
        int fieldCount = 0;
        if (showDisplayName) {
            fieldCount++;
        }
        if (showDwellSeconds) {
            fieldCount += 4;
        }
        if (showSoundId) {
            fieldCount++;
        }
        if (showSoundInterval) {
            fieldCount++;
        }
        if (showSoundHorizontalRadius) {
            fieldCount++;
        }
        if (showSoundVerticalTop) {
            fieldCount++;
        }
        if (showSoundVerticalBottom) {
            fieldCount++;
        }

        return 76 + fieldCount * 42;
    }
}
