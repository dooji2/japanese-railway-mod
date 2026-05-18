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
    private final int initialDwellSeconds;
    private final String initialPlatformNumber;
    private final double initialStopOffsetMeters;
    private EditBox nameInput;
    private EditBox dwellInput;
    private EditBox platformNumberInput;
    private EditBox stopOffsetInput;
    private boolean saved;
    private boolean cancelled;
    private boolean deleted;

    public ScenarioMarkerNameScreen(ScenarioMarkerData marker) {
        super(Component.translatable(titleKey(marker.markerType())));
        this.marker = marker;
        this.initialName = marker.displayName();
        this.showDisplayName = marker.markerType() == MarkerType.PLATFORM || marker.markerType() == MarkerType.SIDING;
        this.showDwellSeconds = marker.markerType() == MarkerType.PLATFORM;
        this.showPlatformNumber = marker.markerType() == MarkerType.PLATFORM;
        this.showStopOffset = marker.markerType() == MarkerType.PLATFORM;
        this.initialDwellSeconds = marker.dwellSeconds();
        this.initialPlatformNumber = marker.platformNumber();
        this.initialStopOffsetMeters = marker.stopOffsetMeters();
    }

    @Override
    protected void init() {
        super.init();

        int imageWidth = 176;
        int imageHeight = showStopOffset ? 202 : (showDisplayName ? 92 : 72);
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;

        int padding = 12;
        int centerX = left + imageWidth / 2;
        int labelY = top + padding + 6;
        int inputY = labelY + 18;
        int buttonY = showDisplayName ? inputY + 28 : labelY + 18;
        int inputWidth = 96;
        int inputHeight = 20;
        int buttonWidth = 52;
        int buttonHeight = 20;
        int gap = 8;
        int buttonStartX = centerX - (buttonWidth * 3 + gap * 2) / 2;

        if (showDisplayName) {
            nameInput = new EditBox(font, centerX - inputWidth / 2, inputY, inputWidth, inputHeight, Component.empty());
            nameInput.setMaxLength(64);
            nameInput.setValue(initialName);
            nameInput.setFocused(true);
            addRenderableWidget(nameInput);
        }

        if (showDwellSeconds) {
            int dwellLabelY = inputY + 28;
            int dwellInputY = dwellLabelY + 14;
            buttonY = dwellInputY + 28;
            dwellInput = new EditBox(font, centerX - inputWidth / 2, dwellInputY, inputWidth, inputHeight, Component.empty());
            dwellInput.setMaxLength(5);
            dwellInput.setValue(Integer.toString(initialDwellSeconds));
            addRenderableWidget(dwellInput);

            int platformLabelY = dwellInputY + 28;
            int platformInputY = platformLabelY + 14;
            buttonY = platformInputY + 28;
            platformNumberInput = new EditBox(font, centerX - inputWidth / 2, platformInputY, inputWidth, inputHeight, Component.empty());
            platformNumberInput.setMaxLength(32);
            platformNumberInput.setValue(initialPlatformNumber);
            addRenderableWidget(platformNumberInput);

            int stopOffsetLabelY = platformInputY + 28;
            int stopOffsetInputY = stopOffsetLabelY + 14;
            buttonY = stopOffsetInputY + 28;
            stopOffsetInput = new EditBox(font, centerX - inputWidth / 2, stopOffsetInputY, inputWidth, inputHeight, Component.empty());
            stopOffsetInput.setMaxLength(16);
            stopOffsetInput.setValue(Double.toString(initialStopOffsetMeters));
            addRenderableWidget(stopOffsetInput);
        }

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
                showPlatformNumber ? parsePlatformNumber() : marker.platformNumber(),
                showStopOffset ? parseStopOffsetMeters() : marker.stopOffsetMeters(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint(),
                marker.linkedBlockPos(),
                marker.platformMarkerId(),
                marker.stopAreaSide()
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

    private String parsePlatformNumber() {
        return platformNumberInput == null ? initialPlatformNumber : platformNumberInput.getValue().trim();
    }

    private double parseStopOffsetMeters() {
        if (stopOffsetInput == null) {
            return initialStopOffsetMeters;
        }

        String raw = stopOffsetInput.getValue().trim();
        if (raw.isEmpty()) {
            return initialStopOffsetMeters;
        }

        try {
            double parsed = Double.parseDouble(raw);
            return Double.isFinite(parsed) ? Math.max(0.0, parsed) : initialStopOffsetMeters;
        } catch (NumberFormatException exception) {
            return initialStopOffsetMeters;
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
        int imageHeight = showStopOffset ? 202 : (showDisplayName ? 92 : 72);
        int left = (width - imageWidth) / 2;
        int top = (height - imageHeight) / 2;
        guiGraphics.drawCenteredString(font, title, left + imageWidth / 2, top + 8, 0xFFFFFF);
        if (showDisplayName) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.label"), left + imageWidth / 2, top + 24, 0xAAAAAA);
        }
        if (showDwellSeconds) {
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.dwell"), left + imageWidth / 2, top + 64, 0xAAAAAA);
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.platform_number"), left + imageWidth / 2, top + 106, 0xAAAAAA);
            guiGraphics.drawCenteredString(font, Component.translatable("screen.jrm.scenario_platform_marker_name.stop_offset"), left + imageWidth / 2, top + 148, 0xAAAAAA);
        }
    }

    private static String titleKey(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> "screen.jrm.scenario_platform_marker_name";
            case PLATFORM_DOOR -> "screen.jrm.scenario_platform_door_marker_name";
            case SIDING -> "screen.jrm.scenario_siding_marker_name";
            case LINK -> "screen.jrm.scenario_link_marker_name";
        };
    }
}
