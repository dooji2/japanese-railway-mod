package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.gui.JRMLearnSceneRenderer;
import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.network.ScenarioTrainSpawnPayload;
import com.dooji.jrm.network.ScenarioTrainSpawnPayload.Car;
import com.dooji.jrm.network.ScenarioTrainSpawnResultPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ScenarioTrainConsistScreen extends Screen {
    private static final int trainRows = 6;
    private static final int carsPerPage = 3;
    private static final int panelGap = 2;
    private static final int previewX = ScenarioEditorPanels.padding + ScenarioEditorPanels.sidebarWidth + panelGap;
    private static final int previewWidth = ScenarioEditorPanels.screenWidth - previewX - ScenarioEditorPanels.padding;
    private static final int listY = ScenarioEditorPanels.browseListY;
    private static final int addY = listY + trainRows * ScenarioEditorPanels.rowHeight + 2;
    private static final int addButtonWidth = (previewWidth - ScenarioEditorPanels.actionButtonGap * 2) / 3;
    private static final int addFrontX = previewX;
    private static final int insertX = addFrontX + addButtonWidth + ScenarioEditorPanels.actionButtonGap;
    private static final int addBackX = insertX + addButtonWidth + ScenarioEditorPanels.actionButtonGap;
    private static final int addBackWidth = previewX + previewWidth - addBackX;
    private static final int bottomY = ScenarioEditorPanels.screenHeight - ScenarioEditorPanels.padding - ScenarioEditorPanels.actionButtonHeight;
    private static final int carY = addY + ScenarioEditorPanels.actionButtonHeight + panelGap;
    private static final int carWidth = (ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.padding * 2 - panelGap * (carsPerPage - 1)) / carsPerPage;
    private static final int carHeight = bottomY - carY - 7;
    private static final int controlsY = carY + carHeight - ScenarioEditorPanels.actionButtonHeight - ScenarioEditorPanels.padding;
    private static final int rotateX = ScenarioEditorPanels.padding + ScenarioEditorPanels.pagerButtonWidth + ScenarioEditorPanels.actionButtonGap;
    private static final int rotateWidth = (carWidth - ScenarioEditorPanels.padding * 2 - ScenarioEditorPanels.pagerButtonWidth * 2 - ScenarioEditorPanels.actionButtonGap * 3) / 2;
    private static final int deleteX = rotateX + rotateWidth + ScenarioEditorPanels.actionButtonGap;
    private static final int rightArrowX = carWidth - ScenarioEditorPanels.padding - ScenarioEditorPanels.pagerButtonWidth;
    private static final int deleteWidth = rightArrowX - deleteX - ScenarioEditorPanels.actionButtonGap;
    private static final int pagerX = (ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.sidebarWidth) / 2;

    private static int nextSpawnRequestId = 1;

    private final List<Car> cars = new ArrayList<>();
    private SidingMarker siding;
    private double sidingLength;
    private double consistLength;
    private List<TrainDefinition> trains;
    private EditBox searchBox;
    private Car previewCar;
    private int selectedCarIndex = -1;
    private int trainPage;
    private int carPage;
    private int pendingSpawnRequestId;
    private long flashStartTime;
    private float scale;
    private int left;
    private int top;

    public ScenarioTrainConsistScreen(SidingMarker siding) {
        super(Component.translatable("screen.jrm.scenario_editor.create_consist"));
        this.siding = siding;
        this.sidingLength = ScenarioRailPathing.sectionsLength(siding.pathSections());
    }

    public static void applySpawnResult(ScenarioTrainSpawnResultPayload payload) {
        if (!(Minecraft.getInstance().screen instanceof ScenarioTrainConsistScreen screen) || screen.pendingSpawnRequestId != payload.requestId()) {
            return;
        }

        screen.pendingSpawnRequestId = 0;
        if (!payload.spawned()) {
            screen.flashStartTime = Util.getMillis();
        }
    }

    @Override
    protected void init() {
        scale = ScenarioEditorPanels.layoutScale(width, height);
        left = ScenarioEditorPanels.layoutLeft(width, scale);
        top = ScenarioEditorPanels.layoutTop(height, scale);
        String search = searchBox == null ? "" : searchBox.getValue();
        searchBox = new EditBox(font, left + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale), top + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.searchHeight, scale), Component.empty());
        searchBox.setHint(Component.translatable("screen.jrm.scenario_editor.find_trains"));
        searchBox.setMaxLength(64);
        searchBox.setValue(search);
        searchBox.setResponder(value -> {
            trainPage = 0;
            updateFilter(value);
        });
        addWidget(searchBox);

        updateFilter(search);
        if (previewCar == null && !trains.isEmpty()) {
            previewCar = new Car(trains.getFirst().id(), false);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(new ScenarioEditorScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (!ScenarioEditorClient.isHoldingScenarioEditor(minecraft.player)) {
            super.onClose();
            return;
        }

        SidingMarker current = ScenarioSidingMarkerRegistry.get(minecraft.level).marker(siding.markerId());
        if (current == null) {
            onClose();
        } else if (current != siding) {
            siding = current;
            sidingLength = ScenarioRailPathing.sectionsLength(current.pathSections());
        }
    }

    private void updateFilter(String search) {
        String lowered = search.toLowerCase(Locale.ROOT);
        trains = TrainModelRegistry.listOptions().stream()
                .map(option -> TrainRegistry.get(option.modelId()))
                .filter(definition -> lowered.isEmpty() || definition.displayName().toLowerCase(Locale.ROOT).contains(lowered))
                .toList();
    }

    private void selectCar(int index) {
        selectedCarIndex = Math.clamp(index, -1, cars.size() - 1);
        carPage = selectedCarIndex / carsPerPage;
        if (selectedCarIndex >= 0) {
            previewCar = cars.get(selectedCarIndex);
        }
    }

    private boolean canAdd() {
        return previewCar != null && consistLength + TrainRegistry.get(previewCar.modelId()).coupledLength() <= sidingLength + 1.0e-6;
    }

    private boolean canSpawn() {
        return pendingSpawnRequestId == 0 && !cars.isEmpty() && consistLength <= sidingLength + 1.0e-6;
    }

    private void updateLength() {
        consistLength = 0.0;
        for (Car car : cars) {
            consistLength += TrainRegistry.get(car.modelId()).coupledLength();
        }
    }

    private void renderActionButton(GuiGraphics guiGraphics, int x, int y, int width, int mouseX, int mouseY, boolean active, String key) {
        ScenarioEditorPanels.renderActionButton(guiGraphics, x, y, width, active && ScenarioEditorPanels.hover(mouseX, mouseY, x, y, width, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate(key));
        if (!active) {
            guiGraphics.fill(x, y, x + width, y + ScenarioEditorPanels.actionButtonHeight, 0x88000000);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(left, top, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);
        ScenarioEditorPanels.drawNine(guiGraphics, 0, 0, ScenarioEditorPanels.screenWidth, ScenarioEditorPanels.screenHeight, 0, 0, 291, 141, 5);

        List<TrainDefinition> visibleTrains = ScenarioEditorPanels.page(trains, trainPage, trainRows);
        for (int i = 0; i < visibleTrains.size(); i++) {
            TrainDefinition definition = visibleTrains.get(i);
            int rowY = listY + i * ScenarioEditorPanels.rowHeight;
            boolean selected = previewCar != null && previewCar.modelId().equals(definition.id());
            boolean hovered = ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding, rowY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight);
            ScenarioEditorPanels.drawListRow(guiGraphics, ScenarioEditorPanels.padding, rowY, selected || hovered);
            guiGraphics.drawString(font, ScenarioEditorPanels.fit(definition.displayName(), ScenarioEditorPanels.sidebarWidth - 8, hovered), ScenarioEditorPanels.padding + 4, rowY + 5, 0xFFFFFFFF, true);
        }

        ScenarioEditorPanels.renderPager(guiGraphics, ScenarioEditorPanels.padding, addY, trainPage, ScenarioEditorPanels.pages(trains.size(), trainRows), localMouseX, localMouseY);
        int previewHeight = addY - ScenarioEditorPanels.padding - panelGap;
        ScenarioEditorPanels.drawNine(guiGraphics, previewX, ScenarioEditorPanels.padding, previewWidth, previewHeight, 291, 76, 32, 33, 2);
        if (previewCar != null) {
            TrainDefinition definition = TrainRegistry.get(previewCar.modelId());
            JRMLearnSceneRenderer.renderTrainPreview(guiGraphics, definition, previewCar.inverted(), previewX + 6, ScenarioEditorPanels.padding + 6, previewWidth - 12, previewHeight - 12);
        }

        boolean canAdd = canAdd();
        renderActionButton(guiGraphics, addFrontX, addY, addButtonWidth, localMouseX, localMouseY, canAdd, "screen.jrm.scenario_editor.add_front");
        renderActionButton(guiGraphics, insertX, addY, addButtonWidth, localMouseX, localMouseY, canAdd, "screen.jrm.scenario_editor.insert");
        renderActionButton(guiGraphics, addBackX, addY, addBackWidth, localMouseX, localMouseY, canAdd, "screen.jrm.scenario_editor.add_back");

        for (int i = 0; i < carsPerPage && carPage * carsPerPage + i < cars.size(); i++) {
            int index = carPage * carsPerPage + i;
            int carX = ScenarioEditorPanels.padding + i * (carWidth + panelGap);
            Car car = cars.get(index);
            TrainDefinition definition = TrainRegistry.get(car.modelId());
            boolean selected = selectedCarIndex == index;
            ScenarioEditorPanels.drawNine(guiGraphics, carX, carY, carWidth, carHeight, 323, selected ? 91 : 76, 74, 15, 2);
            JRMLearnSceneRenderer.renderTrainPreview(guiGraphics, definition, car.inverted(), carX + 4, carY + 4, carWidth - 8, controlsY - carY - 8);
            ScenarioEditorPanels.renderPagerButton(guiGraphics, carX + ScenarioEditorPanels.padding, controlsY, index > 0 && ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + ScenarioEditorPanels.padding, controlsY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight), "\u2039");
            ScenarioEditorPanels.renderActionButton(guiGraphics, carX + rotateX, controlsY, rotateWidth, ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + rotateX, controlsY, rotateWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.scenario_editor.rotate"));
            ScenarioEditorPanels.renderActionButton(guiGraphics, carX + deleteX, controlsY, deleteWidth, ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + deleteX, controlsY, deleteWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.scenario_editor.delete"));
            ScenarioEditorPanels.renderPagerButton(guiGraphics, carX + rightArrowX, controlsY, index < cars.size() - 1 && ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + rightArrowX, controlsY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight), "\u203A");
        }

        ScenarioEditorPanels.renderActionButton(guiGraphics, ScenarioEditorPanels.padding, bottomY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding, bottomY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.scenario_editor.go_back"));
        ScenarioEditorPanels.renderPager(guiGraphics, pagerX, bottomY, carPage, ScenarioEditorPanels.pages(cars.size(), carsPerPage), localMouseX, localMouseY);
        int spawnX = ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.padding - ScenarioEditorPanels.sidebarWidth;
        boolean canSpawn = canSpawn();
        long elapsed = Util.getMillis() - flashStartTime;
        if (flashStartTime > 0L && elapsed < 2000L && (JRMClientConfig.reduceVisualEffects() || elapsed / 200L % 2L == 0L)) {
            ScenarioEditorPanels.drawNine(guiGraphics, spawnX, bottomY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight, 397, 76, 74, 15, 2);
            ScenarioEditorPanels.drawCenteredShadow(guiGraphics, font, ScenarioEditorPanels.translate("screen.jrm.scenario_editor.spawn"), spawnX + ScenarioEditorPanels.sidebarWidth / 2, bottomY + 4, 0xFFFFFFFF);
            if (!canSpawn) {
                guiGraphics.fill(spawnX, bottomY, spawnX + ScenarioEditorPanels.sidebarWidth, bottomY + ScenarioEditorPanels.actionButtonHeight, 0x88000000);
            }
        } else {
            renderActionButton(guiGraphics, spawnX, bottomY, ScenarioEditorPanels.sidebarWidth, localMouseX, localMouseY, canSpawn, "screen.jrm.scenario_editor.spawn");
        }

        guiGraphics.pose().popPose();
        searchBox.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        int localMouseX = Math.round(((float) mouseX - left) / scale);
        int localMouseY = Math.round(((float) mouseY - top) / scale);
        List<TrainDefinition> visibleTrains = ScenarioEditorPanels.page(trains, trainPage, trainRows);
        for (int i = 0; i < visibleTrains.size(); i++) {
            if (ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding, listY + i * ScenarioEditorPanels.rowHeight, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                previewCar = new Car(visibleTrains.get(i).id(), false);
                return true;
            }
        }

        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding, addY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            trainPage = Math.max(0, trainPage - 1);
            return true;
        }

        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding + ScenarioEditorPanels.sidebarWidth - ScenarioEditorPanels.pagerButtonWidth, addY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            trainPage = Math.min(ScenarioEditorPanels.pages(trains.size(), trainRows) - 1, trainPage + 1);
            return true;
        }

        int insertIndex = -1;
        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, addFrontX, addY, addButtonWidth, ScenarioEditorPanels.actionButtonHeight)) {
            insertIndex = 0;
        } else if (ScenarioEditorPanels.hover(localMouseX, localMouseY, insertX, addY, addButtonWidth, ScenarioEditorPanels.actionButtonHeight)) {
            insertIndex = selectedCarIndex + 1;
        } else if (ScenarioEditorPanels.hover(localMouseX, localMouseY, addBackX, addY, addBackWidth, ScenarioEditorPanels.actionButtonHeight)) {
            insertIndex = cars.size();
        }

        if (insertIndex >= 0) {
            if (canAdd()) {
                cars.add(insertIndex, previewCar);
                selectCar(insertIndex);
                updateLength();
            }

            return true;
        }

        for (int i = 0; i < carsPerPage && carPage * carsPerPage + i < cars.size(); i++) {
            int index = carPage * carsPerPage + i;
            int carX = ScenarioEditorPanels.padding + i * (carWidth + panelGap);
            if (!ScenarioEditorPanels.hover(localMouseX, localMouseY, carX, carY, carWidth, carHeight)) {
                continue;
            }

            if (ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + ScenarioEditorPanels.padding, controlsY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight) && index > 0) {
                Collections.swap(cars, index, index - 1);
                index--;
            } else if (ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + rotateX, controlsY, rotateWidth, ScenarioEditorPanels.actionButtonHeight)) {
                Car car = cars.get(index);
                cars.set(index, new Car(car.modelId(), !car.inverted()));
            } else if (ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + deleteX, controlsY, deleteWidth, ScenarioEditorPanels.actionButtonHeight)) {
                cars.remove(index);
                updateLength();
            } else if (ScenarioEditorPanels.hover(localMouseX, localMouseY, carX + rightArrowX, controlsY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight) && index < cars.size() - 1) {
                Collections.swap(cars, index, index + 1);
                index++;
            }

            selectCar(index);
            return true;
        }

        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, pagerX, bottomY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            carPage = Math.max(0, carPage - 1);
            return true;
        }

        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, pagerX + ScenarioEditorPanels.sidebarWidth - ScenarioEditorPanels.pagerButtonWidth, bottomY, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            carPage = Math.min(ScenarioEditorPanels.pages(cars.size(), carsPerPage) - 1, carPage + 1);
            return true;
        }

        if (ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.padding, bottomY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            onClose();
            return true;
        }

        if (canSpawn() && ScenarioEditorPanels.hover(localMouseX, localMouseY, ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.padding - ScenarioEditorPanels.sidebarWidth, bottomY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            Map<ResourceLocation, CompoundTag> profiles = new HashMap<>();
            if (!minecraft.hasSingleplayerServer() && minecraft.player.hasPermissions(4)) {
                for (Car car : cars) {
                    if (!TrainRegistry.isBuiltIn(car.modelId())) {
                        profiles.computeIfAbsent(car.modelId(), modelId -> TrainRuntimeProfile.save(TrainRegistry.get(modelId)));
                    }
                }
            }

            pendingSpawnRequestId = nextSpawnRequestId++;
            flashStartTime = 0L;
            Services.PLATFORM.sendToServer(new ScenarioTrainSpawnPayload(pendingSpawnRequestId, siding.markerId(), List.copyOf(cars), profiles));
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }
}
