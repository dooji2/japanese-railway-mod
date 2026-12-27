package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

final class ScenarioEditorPanelsState {
    static Tab activeTab = Tab.NETWORK;
    static Section activeSection = Section.HOME;
    static Mode activeMode = Mode.BROWSE;

    static String browseSearch = "";
    static String editName = "";
    static String pickerSearch = "";

    static UUID editingId;
    static final List<Integer> editingPlatformIds = new ArrayList<>();
    static int browsePage;
    static int selectedPage;
    static int pickerPage;
    static int trainTaskPage;
    static int trainAvailablePage;
    static int trainDepotPickerTaskIndex = -1;

    static ScenarioEditorScreen currentScreen;
    static EditBox browseSearchBox;
    static EditBox nameBox;
    static EditBox pickerSearchBox;
    static EditBox trainOperationNumberBox;
    static EditBox trainServiceTypeBox;
    static EditBox trainServiceNameBox;
    static EditBox trainServiceBackgroundColorBox;
    static EditBox trainServiceTextColorBox;
    static final List<EditBox> trainRouteTimeBoxes = new ArrayList<>();
    static final Map<Integer, String> trainRouteTimeDrafts = new HashMap<>();
    static UUID trainEditorConsistId;
    static ScenarioTrainRouteRegistry.TaskEntry trainEditorTaskEntry;

    private ScenarioEditorPanelsState() {
    }

    static void initScreen(ScenarioEditorScreen screen) {
        currentScreen = screen;
        screen.resetScenarioWidgets();

        Font font = Minecraft.getInstance().font;
        browseSearchBox = createBox(screen, font, 32, value -> {
            browseSearch = value;
            browsePage = 0;
        });

        nameBox = createBox(screen, font, 64, value -> editName = value);
        pickerSearchBox = createBox(screen, font, 32, value -> {
            pickerSearch = value;
            pickerPage = 0;
        });
        trainOperationNumberBox = createBox(screen, font, 64, ScenarioEditorClient::setSelectedTrainOperationNumber);
        trainServiceTypeBox = createBox(screen, font, 32, value -> updateTrainService());
        trainServiceNameBox = createBox(screen, font, 64, value -> updateTrainService());
        trainServiceBackgroundColorBox = createBox(screen, font, 16, value -> updateTrainService());
        trainServiceTextColorBox = createBox(screen, font, 16, value -> updateTrainService());
        trainRouteTimeBoxes.clear();
        trainRouteTimeDrafts.clear();
        for (int i = 0; i < ScenarioEditorPanels.trainTaskRows; i++) {
            int visibleIndex = i;
            EditBox timeBox = createBox(screen, font, 5, value -> updateVisibleTrainRouteTime(visibleIndex, value));
            timeBox.setFilter(ScenarioEditorPanelsState::isRouteTimeInput);
            trainRouteTimeBoxes.add(timeBox);
        }

        browseSearchBox.setValue(browseSearch);
        nameBox.setValue(editName);
        pickerSearchBox.setValue(pickerSearch);
        trainEditorTaskEntry = null;
        syncTrainEditorState();
        applyWidgetLayout();
    }

    static void renderWidgets(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (browseSearchBox != null && browseSearchBox.visible) {
            browseSearchBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (nameBox != null && nameBox.visible) {
            nameBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (pickerSearchBox != null && pickerSearchBox.visible) {
            pickerSearchBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (trainOperationNumberBox != null && trainOperationNumberBox.visible) {
            trainOperationNumberBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (trainServiceTypeBox != null && trainServiceTypeBox.visible) {
            trainServiceTypeBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (trainServiceNameBox != null && trainServiceNameBox.visible) {
            trainServiceNameBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (trainServiceBackgroundColorBox != null && trainServiceBackgroundColorBox.visible) {
            trainServiceBackgroundColorBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (trainServiceTextColorBox != null && trainServiceTextColorBox.visible) {
            trainServiceTextColorBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        for (EditBox timeBox : trainRouteTimeBoxes) {
            if (timeBox != null && timeBox.visible) {
                timeBox.render(guiGraphics, mouseX, mouseY, partialTick);
            }
        }
    }

    static boolean hitVisibleBox(int mouseX, int mouseY, EditBox box) {
        return box != null && box.visible && box.isMouseOver(mouseX, mouseY);
    }

    static void edit(UUID id) {
        editingId = id;
        editingPlatformIds.clear();
        ScenarioEditorPanels.Draft draft = ScenarioEditorPanels.loadDraft(activeSection == Section.STATIONS, id);
        editName = draft.name();
        editingPlatformIds.addAll(draft.markerIds());
        pickerSearch = "";
        selectedPage = 0;
        pickerPage = 0;
        activeMode = Mode.EDIT;
        syncEditBoxes();
        focus(nameBox);
    }

    static void exitEditor() {
        activeMode = Mode.BROWSE;
        editingId = null;
        editName = "";
        pickerSearch = "";
        editingPlatformIds.clear();
        syncEditBoxes();
        focus(browseSearchBox);
    }

    static void syncTrainEditorState() {
        UUID selectedTrainConsistId = ScenarioEditorClient.selectedTrainConsistId();
        if (selectedTrainConsistId == null) {
            trainEditorConsistId = null;
            trainEditorTaskEntry = null;
            trainDepotPickerTaskIndex = -1;
            trainRouteTimeDrafts.clear();
            return;
        }

        if (!selectedTrainConsistId.equals(trainEditorConsistId)) {
            trainEditorConsistId = selectedTrainConsistId;
            trainEditorTaskEntry = null;
            trainDepotPickerTaskIndex = -1;
            trainRouteTimeDrafts.clear();
        }

        String operationNumber = ScenarioEditorClient.selectedTrainOperationNumber();
        if (!Objects.equals(trainOperationNumberBox.getValue(), operationNumber)) {
            trainOperationNumberBox.setValue(operationNumber);
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = ScenarioEditorClient.selectedTrainTaskEntry();
        if (taskEntry == trainEditorTaskEntry) {
            return;
        }

        trainServiceTypeBox.setFocused(false);
        trainServiceNameBox.setFocused(false);
        trainServiceBackgroundColorBox.setFocused(false);
        trainServiceTextColorBox.setFocused(false);
        boolean route = taskEntry != null && taskEntry.type() == ScenarioTrainRouteRegistry.TaskType.ROUTE;
        trainServiceTypeBox.setEditable(route);
        trainServiceNameBox.setEditable(route);
        trainServiceBackgroundColorBox.setEditable(route);
        trainServiceTextColorBox.setEditable(route);
        trainServiceTypeBox.setValue(route ? taskEntry.serviceType() : "");
        trainServiceNameBox.setValue(route ? taskEntry.serviceName() : "");
        trainServiceBackgroundColorBox.setValue(route ? formatHexColor(taskEntry.serviceBackgroundColor()) : "");
        trainServiceTextColorBox.setValue(route ? formatHexColor(taskEntry.serviceTextColor()) : "");
        trainEditorTaskEntry = taskEntry;
    }

    static void applyWidgetLayout() {
        if (currentScreen == null) {
            return;
        }

        float scale = ScenarioEditorPanels.layoutScale(currentScreen.width, currentScreen.height);
        int left = ScenarioEditorPanels.layoutLeft(currentScreen.width, scale);
        int top = ScenarioEditorPanels.layoutTop(currentScreen.height, scale);
        int bottomY = top + ScenarioEditorPanels.scaled(ScenarioEditorPanels.topHeight + ScenarioEditorPanels.contentGapY, scale);

        boolean networkEditor = activeSection == Section.STATIONS || activeSection == Section.ROUTES;
        boolean showBrowse = activeTab == Tab.NETWORK && (networkEditor || activeSection == Section.SIDINGS) && activeMode == Mode.BROWSE;
        boolean showEditor = activeTab == Tab.NETWORK && networkEditor && activeMode == Mode.EDIT;
        boolean showTrainFields = activeTab == Tab.NETWORK
                && activeSection == Section.TRAINS
                && ScenarioEditorClient.selectedTrainConsistId() != null;

        if (showBrowse) {
            show(browseSearchBox, left + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale), bottomY + ScenarioEditorPanels.scaled(ScenarioEditorPanels.browseSearchY, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.searchHeight, scale),
                    activeSection == Section.SIDINGS ? Component.translatable("screen.jrm.scenario_editor.find_sidings").withStyle(ChatFormatting.GRAY) : null);
        } else {
            hide(browseSearchBox);
        }

        if (showEditor) {
            show(nameBox, left + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale), bottomY + ScenarioEditorPanels.scaled(ScenarioEditorPanels.editorNameFieldY, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.station_name" : "screen.jrm.scenario_editor.route_name").withStyle(ChatFormatting.GRAY));
            show(pickerSearchBox, left + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding + ScenarioEditorPanels.sidebarWidth + ScenarioEditorPanels.columnGap, scale), bottomY + ScenarioEditorPanels.scaled(ScenarioEditorPanels.pickerSearchY, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth, scale), ScenarioEditorPanels.scaled(ScenarioEditorPanels.searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.find_platforms" : "screen.jrm.scenario_editor.find_all").withStyle(ChatFormatting.GRAY));
        } else {
            hide(nameBox);
            hide(pickerSearchBox);
        }

        if (showTrainFields) {
            int panelX = left + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale);
            int panelY = bottomY + ScenarioEditorPanels.scaled(ScenarioEditorPanels.padding, scale);
            int panelWidth = ScenarioEditorPanels.scaled(ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.padding * 2, scale);
            int columnsWidth = ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth * 3 + 20, scale);
            int columnsX = panelX + (panelWidth - columnsWidth) / 2;
            int leftX = columnsX;
            int detailX = columnsX + ScenarioEditorPanels.scaled((ScenarioEditorPanels.sidebarWidth + 10) * 2, scale);
            int operationNumberY = panelY + ScenarioEditorPanels.scaled(14, scale);
            int firstFieldY = panelY + ScenarioEditorPanels.scaled(48, scale);
            int secondFieldY = panelY + ScenarioEditorPanels.scaled(82, scale);
            int thirdFieldY = panelY + ScenarioEditorPanels.scaled(116, scale);
            int fourthFieldY = panelY + ScenarioEditorPanels.scaled(150, scale);
            int taskListY = panelY + ScenarioEditorPanels.scaled(66, scale);
            int fieldWidth = ScenarioEditorPanels.scaled(ScenarioEditorPanels.sidebarWidth, scale);
            int fieldHeight = ScenarioEditorPanels.scaled(20, scale);
            show(trainOperationNumberBox, detailX, operationNumberY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_operation_number").withStyle(ChatFormatting.GRAY));
            show(trainServiceTypeBox, detailX, firstFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_type").withStyle(ChatFormatting.GRAY));
            show(trainServiceNameBox, detailX, secondFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_name").withStyle(ChatFormatting.GRAY));
            show(trainServiceBackgroundColorBox, detailX, thirdFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_background").withStyle(ChatFormatting.GRAY));
            show(trainServiceTextColorBox, detailX, fourthFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_text_color").withStyle(ChatFormatting.GRAY));
            List<ScenarioEditorPanels.TrainTask> tasks = ScenarioEditorPanels.page(ScenarioEditorPanels.trainTasks(), trainTaskPage, ScenarioEditorPanels.trainTaskRows);
            for (int i = 0; i < trainRouteTimeBoxes.size(); i++) {
                EditBox timeBox = trainRouteTimeBoxes.get(i);
                if (i >= tasks.size() || !tasks.get(i).taskEntry().usesTimeField()) {
                    hide(timeBox);
                    continue;
                }

                show(
                        timeBox,
                        leftX + ScenarioEditorPanels.scaled(ScenarioEditorPanels.trainRouteTimeFieldInsetX, scale),
                        taskListY + ScenarioEditorPanels.scaled(i * ScenarioEditorPanels.trainTaskRowHeight + ScenarioEditorPanels.trainRouteTimeFieldInsetY, scale),
                        ScenarioEditorPanels.scaled(ScenarioEditorPanels.trainRouteTimeFieldWidth, scale),
                        ScenarioEditorPanels.scaled(ScenarioEditorPanels.trainRouteTimeFieldHeight, scale),
                        Component.literal(ScenarioTrainRouteRegistry.defaultRouteTime()).withStyle(ChatFormatting.GRAY)
                );
            }
        } else {
            hide(trainOperationNumberBox);
            hide(trainServiceTypeBox);
            hide(trainServiceNameBox);
            hide(trainServiceBackgroundColorBox);
            hide(trainServiceTextColorBox);
            for (EditBox timeBox : trainRouteTimeBoxes) {
                hide(timeBox);
            }
        }

        syncTrainRouteTimeBoxes();
    }

    static int currentMapX() {
        if (activeTab == Tab.NETWORK && activeSection != Section.HOME && activeMode == Mode.EDIT) {
            return ScenarioEditorPanels.padding + ScenarioEditorPanels.sidebarWidth + ScenarioEditorPanels.columnGap + ScenarioEditorPanels.sidebarWidth + ScenarioEditorPanels.columnGap;
        }

        return ScenarioEditorPanels.padding + ScenarioEditorPanels.sidebarWidth + ScenarioEditorPanels.columnGap;
    }

    static int currentMapY(int top) {
        return top + ScenarioEditorPanels.padding;
    }

    static int currentMapWidth() {
        return ScenarioEditorPanels.screenWidth - currentMapX() - ScenarioEditorPanels.padding;
    }

    private static EditBox createBox(ScenarioEditorScreen screen, Font font, int maxLength, Consumer<String> responder) {
        EditBox box = new EditBox(font, 0, 0, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.searchHeight, Component.empty());
        box.setBordered(true);
        box.setCanLoseFocus(true);
        box.setTextColor(0xFFFFFFFF);
        box.setTextColorUneditable(0xFFFFFFFF);
        box.setMaxLength(maxLength);
        box.setResponder(responder);
        return screen.addScenarioWidget(box);
    }

    private static boolean isRouteTimeInput(String value) {
        if (value == null || value.length() > 5) {
            return false;
        }

        int colonCount = 0;
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character >= '0' && character <= '9') {
                continue;
            }

            if (character == ':' && index == 2) {
                colonCount++;
                if (colonCount <= 1) {
                    continue;
                }
            }

            return false;
        }

        return true;
    }

    private static void updateVisibleTrainRouteTime(int visibleIndex, String value) {
        int taskIndex = visibleTrainTaskIndex(visibleIndex);
        if (taskIndex < 0) {
            return;
        }

        trainRouteTimeDrafts.put(taskIndex, value == null ? "" : value);
        if (isCompleteRouteTime(value)) {
            ScenarioEditorClient.setSelectedTrainTaskTimeText(taskIndex, value);
        }
    }

    private static void syncTrainRouteTimeBoxes() {
        if (trainRouteTimeBoxes.isEmpty()) {
            return;
        }

        List<ScenarioEditorPanels.TrainTask> tasks = ScenarioEditorPanels.page(ScenarioEditorPanels.trainTasks(), trainTaskPage, ScenarioEditorPanels.trainTaskRows);
        for (int i = 0; i < trainRouteTimeBoxes.size(); i++) {
            EditBox timeBox = trainRouteTimeBoxes.get(i);
            int taskIndex = visibleTrainTaskIndex(i);
            String nextValue;
            if (taskIndex >= 0 && i < tasks.size() && tasks.get(i).taskEntry().usesTimeField()) {
                String saved = tasks.get(i).detailText();
                String draft = trainRouteTimeDrafts.get(taskIndex);
                if (timeBox.isFocused() && draft != null) {
                    nextValue = draft;
                } else {
                    nextValue = saved;
                    trainRouteTimeDrafts.remove(taskIndex);
                }
            } else {
                nextValue = "";
            }

            if (!Objects.equals(timeBox.getValue(), nextValue)) {
                timeBox.setValue(nextValue);
            }
        }
    }

    private static int visibleTrainTaskIndex(int visibleIndex) {
        int pageCount = ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows);
        int taskStart = Math.clamp(trainTaskPage, 0, pageCount - 1) * ScenarioEditorPanels.trainTaskRows;
        int taskIndex = taskStart + visibleIndex;
        return taskIndex < ScenarioEditorPanels.trainTasks().size() ? taskIndex : -1;
    }

    private static boolean isCompleteRouteTime(String value) {
        if (value == null || value.length() != 5 || value.charAt(2) != ':') {
            return false;
        }

        int hourTens = Character.digit(value.charAt(0), 10);
        int hourOnes = Character.digit(value.charAt(1), 10);
        int minuteTens = Character.digit(value.charAt(3), 10);
        int minuteOnes = Character.digit(value.charAt(4), 10);
        if (hourTens < 0 || hourOnes < 0 || minuteTens < 0 || minuteOnes < 0) {
            return false;
        }

        int hour = hourTens * 10 + hourOnes;
        int minute = minuteTens * 10 + minuteOnes;
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
    }

    private static void show(EditBox box, int x, int y, int width, int height, Component hint) {
        if (box == null) {
            return;
        }

        box.setX(x);
        box.setY(y);
        box.setWidth(width);
        box.setHeight(height);
        box.setHint(hint == null ? Component.empty() : hint);
        box.visible = true;
        box.active = true;
    }

    private static void hide(EditBox box) {
        if (box == null) {
            return;
        }

        if (box.isFocused()) {
            box.setFocused(false);
        }

        box.visible = false;
        box.active = false;
    }

    static void focus(EditBox box) {
        if (browseSearchBox != null) {
            browseSearchBox.setFocused(false);
        }

        if (nameBox != null) {
            nameBox.setFocused(false);
        }

        if (pickerSearchBox != null) {
            pickerSearchBox.setFocused(false);
        }

        for (EditBox timeBox : trainRouteTimeBoxes) {
            if (timeBox != null) {
                timeBox.setFocused(false);
            }
        }

        if (box != null) {
            box.setFocused(true);
            if (currentScreen != null) {
                currentScreen.setFocused(box);
            }
        }
    }

    static void syncEditBoxes() {
        if (nameBox != null) {
            nameBox.setValue(editName);
        }

        if (pickerSearchBox != null) {
            pickerSearchBox.setValue(pickerSearch);
        }
    }

    private static void updateTrainService() {
        ScenarioTrainRouteRegistry.TaskEntry taskEntry = ScenarioEditorClient.selectedTrainTaskEntry();
        if (taskEntry == null || taskEntry != trainEditorTaskEntry) {
            return;
        }

        Integer backgroundColor = parseHexColor(trainServiceBackgroundColorBox.getValue());
        Integer textColor = parseHexColor(trainServiceTextColorBox.getValue());
        ScenarioEditorClient.setSelectedTrainTaskService(
                trainServiceTypeBox.getValue(),
                trainServiceNameBox.getValue(),
                backgroundColor != null ? backgroundColor : taskEntry.serviceBackgroundColor(),
                textColor != null ? textColor : taskEntry.serviceTextColor()
        );
        trainEditorTaskEntry = ScenarioEditorClient.selectedTrainTaskEntry();
    }

    private static Integer parseHexColor(String value) {
        String trimmedValue = value == null ? "" : value.trim();
        String normalizedValue = trimmedValue.startsWith("#") ? trimmedValue.substring(1) : trimmedValue;
        if (normalizedValue.length() != 6) {
            return null;
        }

        try {
            return Integer.parseInt(normalizedValue, 16);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String formatHexColor(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }

    enum Tab {
        NETWORK,
        MARKERS
    }

    enum Section {
        HOME,
        STATIONS,
        ROUTES,
        TRAINS,
        SIDINGS
    }

    enum Mode {
        BROWSE,
        EDIT
    }

    enum PagerTarget {
        BROWSE,
        SELECTED,
        PICKER
    }

    enum TrainPagerTarget {
        TASK,
        AVAILABLE
    }
}
