package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.client.scenario.render.ScenarioEditorPanelsState.Section;
import com.dooji.jrm.network.ScenarioMapDataPayload;
import com.dooji.jrm.network.ScenarioLineDeletePayload;
import com.dooji.jrm.network.SaveScenarioLinePayload;
import com.dooji.jrm.network.ScenarioRouteDeletePayload;
import com.dooji.jrm.network.SaveScenarioRoutePayload;
import com.dooji.jrm.network.ScenarioStationDeletePayload;
import com.dooji.jrm.network.SaveScenarioStationPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.LineDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.RouteDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ScenarioEditorPanels {
    static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/scenario_screen_base.png");
    static final ResourceLocation iconsTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/scenario_screen_icons.png");
    static final int textureWidth = 600;
    static final int textureHeight = 600;

    static final int screenWidth = 456;
    static final int bottomHeight = 212;
    static final int topHeight = 32;
    static final int contentGapY = 1;
    static final int screenHeight = topHeight + contentGapY + bottomHeight;

    static final int padding = 4;
    static final int columnGap = 1;
    static final int sidebarWidth = 123;
    static final int searchHeight = 20;
    static final int rowHeight = 17;
    static final int trainTaskRows = 3;
    static final int trainTaskRowHeight = 27;
    static final int trainAvailableRows = 5;
    static final int trainRouteTimeFieldHeight = 12;
    static final int trainRouteTimeFieldWidth = 46;
    static final int trainRouteTimeFieldInsetX = 4;
    static final int trainRouteTimeFieldInsetY = 13;
    static final int actionButtonHeight = 16;
    static final int actionButtonGap = 1;
    static final int pagerButtonWidth = 16;
    static final int pagerButtonHeight = 16;
    static final int iconButtonHeight = 24;

    static final int browseRows = 7;
    static final int sidingRows = 8;
    static final int selectedRows = 4;
    static final int routeSelectedRows = 5;
    static final int pickerRows = 7;
    static final int routePickerRows = 8;
    static final int stationNumberFieldHeight = 12;
    static final int stationNumberFieldWidth = 40;
    static final int stationNumberFieldInsetX = 4;
    static final int stationNumberFieldInsetY = 2;

    static final int tabInsetX = 4;
    static final int tabInsetY = 4;
    static final int tabGap = 2;
    static final int tabHeight = 24;
    static final int tabIconSize = 10;
    static final int tabIconInsetX = 7;
    static final int tabIconInsetY = 7;
    static final int tabTextInsetX = 20;

    static final int iconSize = 14;
    static final int iconInsetX = 5;
    static final int iconInsetY = 5;
    static final int iconTextInsetX = 22;
    static final int iconSourceSize = 16;

    static final int homeButtonOneY = 4;
    static final int homeButtonTwoY = homeButtonOneY + iconButtonHeight + 1;
    static final int homeButtonThreeY = homeButtonTwoY + iconButtonHeight + 1;
    static final int homeButtonFourY = homeButtonThreeY + iconButtonHeight + 1;
    static final int homeButtonFiveY = homeButtonFourY + iconButtonHeight + 1;
    static final int homeButtonSixY = homeButtonFiveY + iconButtonHeight + 1;
    static final int homeButtonSevenY = homeButtonSixY + iconButtonHeight + 1;

    static final int browseSearchY = 4;
    static final int browseListY = 27;
    static final int browsePagerY = 156;
    static final int browseAddY = 175;
    static final int browseBackY = browseAddY + actionButtonHeight + actionButtonGap;
    static final int sidingPagerY = browsePagerY + actionButtonHeight + actionButtonGap;

    static final int editorTitleY = 7;
    static final int editorNameFieldY = 17;
    static final int editorSelectedListY = 51;
    static final int editorLineFieldY = 40;
    static final int editorLineSelectedListY = 74;
    static final int editorSelectedPagerY = 156;
    static final int editorSaveY = 175;
    static final int editorBackY = editorSaveY + actionButtonHeight + actionButtonGap;

    static final int pickerTitleY = 7;
    static final int pickerSearchY = 17;
    static final int pickerListY = 40;
    static final int pickerActionY = 192;
    static final int pickerPagerY = pickerActionY - pagerButtonHeight - 3;
    static final int routePickerPagerY = pickerActionY;

    static final int mapHeight = bottomHeight - padding * 2;

    private ScenarioEditorPanels() {
    }

    static void renderBase(GuiGraphics guiGraphics) {
        int bottomY = topHeight + contentGapY;
        drawNine(guiGraphics, 0, bottomY, screenWidth, bottomHeight, 0, 0, 291, 141, 5);
        drawNine(guiGraphics, 0, 0, screenWidth, topHeight, 291, 0, 291, 32, 5);
    }

    static void renderTabs(GuiGraphics guiGraphics, boolean networkActive) {
        int width = (screenWidth - tabInsetX * 2 - tabGap) / 2;
        int x = tabInsetX;
        int y = tabInsetY;
        renderTab(guiGraphics, x, y, width, networkActive, translate("screen.jrm.scenario_editor.network"), 0, 0);
        x += width + tabGap;
        renderTab(guiGraphics, x, y, width, !networkActive, translate("screen.jrm.scenario_editor.markers"), 48, 0);
    }

    static void renderHome(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, ScenarioMapDataPayload mapData) {
        int x = padding;
        renderIconButton(guiGraphics, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.stations"), 16, 0);
        renderIconButton(guiGraphics, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.lines"), 32, 16);
        renderIconButton(guiGraphics, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.routes"), 0, 0);
        renderIconButton(guiGraphics, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.tab.trains"), 32, 0);
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight, mapData);
    }

    static void renderTrains(GuiGraphics guiGraphics, int top, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int x = padding;
        drawCenteredBold(guiGraphics, font, translate("screen.jrm.scenario_editor.train_select"), x + sidebarWidth / 2, top + editorTitleY, 0xFFFFFFFF);
        renderActionButton(guiGraphics, x, top + browseAddY, sidebarWidth, hover(mouseX, mouseY, x, top + browseAddY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.create_consist"));
        renderActionButton(guiGraphics, x, top + browseBackY, sidebarWidth, hover(mouseX, mouseY, x, top + browseBackY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight, null);
    }

    static void renderTrainEditor(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, int taskPage, int availablePage, boolean depotPickerMode) {
        Font font = Minecraft.getInstance().font;
        int panelX = padding;
        int panelY = top + padding;
        int panelWidth = screenWidth - padding * 2;
        int panelHeight = mapHeight;
        int columnsWidth = sidebarWidth * 3 + 20;
        int columnsX = panelX + (panelWidth - columnsWidth) / 2;
        int leftX = columnsX;
        int rightX = leftX + sidebarWidth + 10;
        int detailX = rightX + sidebarWidth + 10;
        int controlsY = panelY + 18;
        int operationNumberLabelY = panelY + 4;
        int detailLabelOneY = panelY + 38;
        int detailLabelTwoY = panelY + 72;
        int detailLabelThreeY = panelY + 106;
        int detailLabelFourY = panelY + 140;
        int listStartY = panelY + 66;
        int taskRows = trainTaskRows;
        int availableRows = trainAvailableRows;
        int pagerY = panelY + 153;
        int buttonGap = 10;
        int buttonsWidth = sidebarWidth * 3 + buttonGap * 2;
        int startButtonX = panelX + (panelWidth - buttonsWidth) / 2;
        int saveButtonX = startButtonX + sidebarWidth + buttonGap;
        int backButtonX = saveButtonX + sidebarWidth + buttonGap;
        int buttonY = panelY + panelHeight - actionButtonHeight - 12;
        drawNine(guiGraphics, panelX, panelY, panelWidth, panelHeight, 291, 76, 32, 33, 2);
        drawCenteredBold(guiGraphics, font, translate("screen.jrm.scenario_editor.tab.trains"), panelX + panelWidth / 2, top + editorTitleY, 0xFFFFFFFF);

        String driverKey = ScenarioEditorClient.selectedTrainDriverEnabled() ? "screen.jrm.scenario_editor.driver_ai_on" : "screen.jrm.scenario_editor.driver_ai_off";
        String loopKey = ScenarioEditorClient.selectedTrainLoopRoute() ? "screen.jrm.scenario_editor.loop_route_on" : "screen.jrm.scenario_editor.loop_route_off";
        renderActionButton(guiGraphics, leftX, controlsY, sidebarWidth, hover(mouseX, mouseY, leftX, controlsY, sidebarWidth, actionButtonHeight), translate(driverKey));
        renderActionButton(guiGraphics, rightX, controlsY, sidebarWidth, hover(mouseX, mouseY, rightX, controlsY, sidebarWidth, actionButtonHeight), translate(loopKey));
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_operation_number"), detailX + 2, operationNumberLabelY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_type"), detailX + 2, detailLabelOneY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_name"), detailX + 2, detailLabelTwoY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_background"), detailX + 2, detailLabelThreeY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_text_color"), detailX + 2, detailLabelFourY, 0xFFAAAAAA, true);

        drawCenteredBold(guiGraphics, font, translate("screen.jrm.scenario_editor.route_queue"), leftX + sidebarWidth / 2, panelY + 44, 0xFFFFFFFF);
        List<TrainTask> tasks = trainTasks();
        List<TrainTask> shownTasks = page(tasks, taskPage, taskRows);
        for (int taskIndex = 0; taskIndex < shownTasks.size(); taskIndex++) {
            TrainTask task = shownTasks.get(taskIndex);
            int y = listStartY + taskIndex * trainTaskRowHeight;
            boolean hovered = hover(mouseX, mouseY, leftX, y, sidebarWidth, trainTaskRowHeight);
            boolean detailHovered = hovered && task.taskEntry().usesDepotAssignment() && mouseY >= y + 16;
            int actualIndex = Math.clamp(taskPage, 0, pages(tasks.size(), taskRows) - 1) * taskRows + taskIndex;
            boolean selected = actualIndex == ScenarioEditorClient.selectedTrainTaskIndex();
            drawTrainTaskRow(guiGraphics, leftX, y, hovered || selected);
            int titleWidth = task.taskEntry().usesTimeField() ? sidebarWidth - 38 : sidebarWidth - 8;
            guiGraphics.drawString(font, fit(task.displayName(), titleWidth, hovered && !detailHovered), leftX + 4, y + 4, 0xFFFFFFFF, true);
            if (task.taskEntry().usesDepotAssignment()) {
                guiGraphics.drawString(font, fit(task.detailText(), sidebarWidth - 8, detailHovered), leftX + 4, y + 16, 0xFFFFFFFF, true);
            }

            if (hovered && !task.taskEntry().isFixedTerminal()) {
                guiGraphics.drawString(font, "\u2191", leftX + sidebarWidth - 31, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "\u2193", leftX + sidebarWidth - 21, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "x", leftX + sidebarWidth - 11, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, leftX, pagerY, taskPage, pages(tasks.size(), taskRows), mouseX, mouseY);

        drawCenteredBold(guiGraphics, font, translate(depotPickerMode ? "screen.jrm.scenario_editor.available_depots" : "screen.jrm.scenario_editor.available_tasks"), rightX + sidebarWidth / 2, panelY + 44, 0xFFFFFFFF);
        List<String> labels = depotPickerMode
                ? page(filteredSidings(""), availablePage, availableRows).stream().map(SidingMarker::displayName).toList()
                : page(availableTrainTasks(), availablePage, availableRows).stream().map(AvailableTrainTask::displayName).toList();
        int availableCount = depotPickerMode ? filteredSidings("").size() : availableTrainTasks().size();
        for (int i = 0; i < labels.size(); i++) {
            String label = labels.get(i);
            int y = listStartY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, rightX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, rightX, y, hovered);
            guiGraphics.drawString(font, fit(label, sidebarWidth - 20, hovered), rightX + 4, y + 5, 0xFFFFFFFF, true);
            if (hovered) {
                guiGraphics.drawString(font, "+", rightX + sidebarWidth - 12, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, rightX, pagerY, availablePage, pages(availableCount, availableRows), mouseX, mouseY);
        renderActionButton(guiGraphics, startButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, startButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.start"));
        renderActionButton(guiGraphics, saveButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, saveButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.save"));
        renderActionButton(guiGraphics, backButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, backButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
    }

    static void renderMarkers(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, ScenarioMapDataPayload mapData) {
        int x = padding;
        renderIconButton(guiGraphics, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.platform"), 48, 0);
        renderIconButton(guiGraphics, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.siding"), 80, 0);
        renderIconButton(guiGraphics, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.platform_door_marker"), 64, 0);
        renderIconButton(guiGraphics, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.link_marker"), 96, 0);
        renderIconButton(guiGraphics, x, top + homeButtonFiveY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonFiveY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.sound_marker"), 112, 0);
        renderIconButton(guiGraphics, x, top + homeButtonSixY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonSixY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.gantry_marker"), 16, 16);
        renderIconButton(guiGraphics, x, top + homeButtonSevenY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonSevenY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.manage_markers"), 0, 16);
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight, mapData);
    }

    static void renderBrowse(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, List<String> names, int page, int totalPages, boolean sidingPicker) {
        Font font = Minecraft.getInstance().font;
        int x = padding;
        for (int i = 0; i < names.size(); i++) {
            int y = top + browseListY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, x, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, x, y, hovered);
            guiGraphics.drawString(font, fit(names.get(i), sidebarWidth - (sidingPicker ? 8 : 34), hovered), x + 4, y + 5, 0xFFFFFFFF, true);

            if (hovered && !sidingPicker) {
                guiGraphics.drawString(font, "\u270E", x + sidebarWidth - 20, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "x", x + sidebarWidth - 11, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, x, top + (sidingPicker ? sidingPagerY : browsePagerY), page, totalPages, mouseX, mouseY);
        if (!sidingPicker) {
            renderActionButton(guiGraphics, x, top + browseAddY, sidebarWidth, hover(mouseX, mouseY, x, top + browseAddY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.add"));
        } else if (names.isEmpty()) {
            drawCenteredShadow(guiGraphics, font, translate("screen.jrm.scenario_editor.no_sidings"), x + sidebarWidth / 2, top + browseListY + 5, 0xFFFFFFFF);
        }
        renderActionButton(guiGraphics, x, top + browseBackY, sidebarWidth, hover(mouseX, mouseY, x, top + browseBackY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight, null);
    }

    static void renderEditor(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, Section section, boolean major, boolean stationNumberMode, boolean createMode, List<String> selectedNames, int selectedPage, int selectedPages, List<String> pickerNames, int pickerPage, int pickerPages) {
        Font font = Minecraft.getInstance().font;
        int primaryX = padding;
        int secondaryX = primaryX + sidebarWidth + columnGap;
        int mapX = secondaryX + sidebarWidth + columnGap;

        boolean route = section == Section.ROUTES;
        boolean line = section == Section.LINES;
        int listStartY = top + (line ? editorLineSelectedListY : editorSelectedListY);
        String titleKey = switch (section) {
            case STATIONS -> createMode ? "screen.jrm.scenario_editor.create_station" : "screen.jrm.scenario_editor.edit_station";
            case LINES -> createMode ? "screen.jrm.scenario_editor.create_line" : "screen.jrm.scenario_editor.edit_line";
            default -> createMode ? "screen.jrm.scenario_editor.create_route" : "screen.jrm.scenario_editor.edit_route";
        };

        drawCenteredBold(guiGraphics, font, translate(titleKey), primaryX + sidebarWidth / 2, top + editorTitleY, 0xFFFFFFFF);
        drawCenteredShadow(guiGraphics, font, translate(route ? "screen.jrm.scenario_editor.stops" : "screen.jrm.scenario_editor.assigned_platforms"), primaryX + sidebarWidth / 2, listStartY - 11, 0xFFFFFFFF);

        for (int i = 0; i < selectedNames.size(); i++) {
            int y = listStartY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, primaryX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, primaryX, y, hovered);
            guiGraphics.drawString(font, fit(selectedNames.get(i), route ? sidebarWidth - 58 : sidebarWidth - 20, hovered), primaryX + 4, y + 5, 0xFFFFFFFF, true);
            if (hovered && route) {
                guiGraphics.drawString(font, "\u2191", primaryX + sidebarWidth - 31, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "\u2193", primaryX + sidebarWidth - 21, y + 5, 0xFFFFFFFF, true);
            }

            if (hovered) {
                guiGraphics.drawString(font, "x", primaryX + sidebarWidth - 11, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, primaryX, top + editorSelectedPagerY, selectedPage, selectedPages, mouseX, mouseY);
        renderActionButton(guiGraphics, primaryX, top + editorSaveY, sidebarWidth, hover(mouseX, mouseY, primaryX, top + editorSaveY, sidebarWidth, actionButtonHeight), translate(createMode ? "screen.jrm.scenario_editor.create" : "screen.jrm.scenario_editor.save"));
        renderActionButton(guiGraphics, primaryX, top + editorBackY, sidebarWidth, hover(mouseX, mouseY, primaryX, top + editorBackY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));

        drawCenteredBold(guiGraphics, font, translate(stationNumberMode ? "screen.jrm.scenario_editor.station_numbers" : route ? "screen.jrm.scenario_editor.all_platforms" : "screen.jrm.scenario_editor.available_platforms"), secondaryX + sidebarWidth / 2, top + pickerTitleY, 0xFFFFFFFF);
        for (int i = 0; i < pickerNames.size(); i++) {
            int y = top + pickerListY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, secondaryX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, secondaryX, y, hovered);
            guiGraphics.drawString(font, fit(pickerNames.get(i), stationNumberMode ? sidebarWidth - stationNumberFieldWidth - 12 : sidebarWidth - 20, hovered), secondaryX + 4, y + 5, 0xFFFFFFFF, true);

            if (hovered && !stationNumberMode) {
                guiGraphics.drawString(font, "+", secondaryX + sidebarWidth - 12, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, secondaryX, top + (route ? routePickerPagerY : pickerPagerY), pickerPage, pickerPages, mouseX, mouseY);
        if (section == Section.STATIONS) {
            String majorKey = major ? "screen.jrm.scenario_editor.major_station_on" : "screen.jrm.scenario_editor.major_station_off";
            renderActionButton(guiGraphics, secondaryX, top + pickerActionY, sidebarWidth, hover(mouseX, mouseY, secondaryX, top + pickerActionY, sidebarWidth, actionButtonHeight), translate(majorKey));
        } else if (line) {
            renderActionButton(guiGraphics, secondaryX, top + pickerActionY, sidebarWidth, hover(mouseX, mouseY, secondaryX, top + pickerActionY, sidebarWidth, actionButtonHeight), translate(stationNumberMode ? "screen.jrm.scenario_editor.platforms" : "screen.jrm.scenario_editor.station_numbers"));
        }

        renderMap(guiGraphics, mapX, top + padding, screenWidth - mapX - padding, mapHeight, null);
    }

    static List<BrowseEntry> browseEntries(Section section, String search) {
        String lowered = search.toLowerCase();
        if (section == Section.STATIONS) {
            return stations().stream()
                    .filter(station -> lowered.isEmpty() || station.displayName().toLowerCase().contains(lowered))
                    .sorted(Comparator.comparing(StationDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                    .map(station -> new BrowseEntry(station.stationId(), station.displayName()))
                    .toList();
        }

        if (section == Section.LINES) {
            return lines().stream()
                    .filter(line -> lowered.isEmpty() || line.displayName().toLowerCase().contains(lowered))
                    .sorted(Comparator.comparing(LineDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                    .map(line -> new BrowseEntry(line.lineId(), line.displayName()))
                    .toList();
        }

        return routes().stream()
                .filter(route -> lowered.isEmpty() || route.displayName().toLowerCase().contains(lowered))
                .sorted(Comparator.comparing(RouteDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                .map(route -> new BrowseEntry(route.routeId(), route.displayName()))
                .toList();
    }

    static List<PlatformOption> filteredSelected(List<Integer> editingPlatformIds) {
        List<PlatformOption> options = new ArrayList<>();
        for (Integer markerId : editingPlatformIds) {
            PlatformOption option = ScenarioPlatformMarkerClient.platformOption(markerId);
            if (option != null) {
                options.add(option);
                continue;
            }

            options.add(new PlatformOption(markerId, translate("screen.jrm.scenario_editor.platform_number", markerId), ""));
        }

        return options;
    }

    static List<PlatformOption> filteredPicker(Section section, List<Integer> editingPlatformIds, String pickerSearch) {
        String lowered = pickerSearch.toLowerCase();
        List<PlatformOption> options = new ArrayList<>();
        for (PlatformOption option : ScenarioPlatformMarkerClient.platformOptions()) {
            if (section != Section.ROUTES && editingPlatformIds.contains(option.markerId())) {
                continue;
            }

            String platformLabel = ScenarioPlatformMarkerClient.platformLabel(option);
            if (lowered.isEmpty() || platformLabel.toLowerCase().contains(lowered)) {
                options.add(option);
            }
        }

        return options;
    }

    static List<StationDefinition> filteredLineStations(List<Integer> editingPlatformIds, String search) {
        String lowered = search.toLowerCase();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || editingPlatformIds.isEmpty()) {
            return List.of();
        }

        Map<Integer, StationDefinition> stationsByPlatformMarkerId = ScenarioNetworkRegistry.get(client.level).stationsByPlatformMarkerId();
        return ScenarioPlatformMarkerRegistry.get(client.level).markers().stream()
                .filter(marker -> editingPlatformIds.contains(marker.markerId()))
                .map(marker -> stationsByPlatformMarkerId.get(marker.markerId()))
                .filter(station -> station != null && (lowered.isEmpty() || station.displayName().toLowerCase().contains(lowered)))
                .distinct()
                .sorted(Comparator.comparing(StationDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    static Draft loadDraft(Section section, UUID id) {
        if (section == Section.STATIONS) {
            for (StationDefinition station : stations()) {
                if (station.stationId().equals(id)) {
                    return new Draft(station.displayName(), station.platformMarkerIds(), "", 0xFFFFFF, station.major(), Map.of());
                }
            }
        } else if (section == Section.LINES) {
            Minecraft client = Minecraft.getInstance();
            if (client.level != null) {
                LineDefinition line = ScenarioNetworkRegistry.get(client.level).line(id);
                if (line != null) {
                    return new Draft(line.displayName(), line.platformMarkerIds(), line.code(), line.color(), false, line.stationNumbers());
                }
            }
        } else {
            for (RouteDefinition route : routes()) {
                if (route.routeId().equals(id)) {
                    return new Draft(route.displayName(), route.platformMarkerIds(), "", 0xFFFFFF, false, Map.of());
                }
            }
        }

        return new Draft("", List.of(), "", 0xFFFFFF, false, Map.of());
    }

    static void sendDelete(Section section, UUID id) {
        if (section == Section.STATIONS) {
            Services.PLATFORM.sendToServer(new ScenarioStationDeletePayload(id));
        } else if (section == Section.LINES) {
            Services.PLATFORM.sendToServer(new ScenarioLineDeletePayload(id));
        } else {
            Services.PLATFORM.sendToServer(new ScenarioRouteDeletePayload(id));
        }
    }

    static void sendSave(Section section, UUID editingId, String editName, List<Integer> editingPlatformIds, String editLineCode, int editLineColor, boolean editMajor, Map<UUID, String> editStationNumbers) {
        UUID resolvedId = editingId != null ? editingId : UUID.randomUUID();
        String resolvedName = editName.trim();

        if (section == Section.STATIONS) {
            Services.PLATFORM.sendToServer(new SaveScenarioStationPayload(new StationDefinition(resolvedId, resolvedName, List.copyOf(editingPlatformIds), null, editMajor)));
        } else if (section == Section.LINES) {
            Services.PLATFORM.sendToServer(new SaveScenarioLinePayload(new LineDefinition(resolvedId, resolvedName, editLineCode, editLineColor, List.copyOf(editingPlatformIds), Map.copyOf(editStationNumbers))));
        } else {
            Services.PLATFORM.sendToServer(new SaveScenarioRoutePayload(new RouteDefinition(resolvedId, resolvedName, List.copyOf(editingPlatformIds))));
        }
    }

    static void moveMarker(List<Integer> editingPlatformIds, int markerId, int delta) {
        for (int i = 0; i < editingPlatformIds.size(); i++) {
            if (editingPlatformIds.get(i) != markerId) {
                continue;
            }

            int target = Math.clamp(i + delta, 0, editingPlatformIds.size() - 1);
            if (target == i) {
                return;
            }

            Integer value = editingPlatformIds.remove(i);
            editingPlatformIds.add(target, value);
            return;
        }
    }

    static int currentSelectedRows(Section section) {
        return section == Section.ROUTES ? routeSelectedRows : selectedRows;
    }

    static int currentPickerRows(Section section) {
        return section == Section.ROUTES ? routePickerRows : pickerRows;
    }

    static List<AvailableTrainTask> availableTrainTasks() {
        List<AvailableTrainTask> options = new ArrayList<>();
        routes().stream()
                .sorted(Comparator.comparing(RouteDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                .forEach(route -> options.add(new AvailableTrainTask(
                        ScenarioTrainRouteRegistry.TaskEntry.route(route.routeId(), ScenarioTrainRouteRegistry.defaultRouteTime()),
                        route.displayName()
                )));
        options.add(new AvailableTrainTask(
                ScenarioTrainRouteRegistry.TaskEntry.goToDepot(null),
                translate("screen.jrm.scenario_editor.task_go_to_siding")
        ));
        return List.copyOf(options);
    }

    static List<TrainTask> trainTasks() {
        List<TrainTask> options = new ArrayList<>();
        for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : ScenarioEditorClient.selectedTrainTaskEntries()) {
            switch (taskEntry.type()) {
                case ROUTE -> options.add(new TrainTask(taskEntry, trainRouteName(taskEntry.routeId()), taskEntry.normalizedTimeText()));
                case GO_TO_DEPOT -> options.add(new TrainTask(taskEntry, translate("screen.jrm.scenario_editor.task_go_to_siding"), depotAssignmentLabel(taskEntry.sidingMarkerId())));
                case RETURN_TO_DEPOT -> options.add(new TrainTask(taskEntry, translate("screen.jrm.scenario_editor.task_return_to_depot"), depotAssignmentLabel(taskEntry.sidingMarkerId())));
            }
        }

        return options;
    }

    static List<SidingMarker> filteredSidings(String search) {
        String lowered = search.toLowerCase();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return List.of();
        }

        return ScenarioSidingMarkerRegistry.get(client.level).markers().stream()
                .filter(marker -> lowered.isEmpty() || marker.displayName().toLowerCase().contains(lowered))
                .sorted(Comparator.comparing(SidingMarker::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    static String trainRouteName(UUID routeId) {
        for (RouteDefinition route : routes()) {
            if (route.routeId().equals(routeId)) {
                return route.displayName();
            }
        }

        return translate("screen.jrm.scenario_editor.route_unknown");
    }

    static String sidingName(Integer markerId) {
        if (markerId == null) {
            return translate("screen.jrm.scenario_editor.task_no_siding_selected");
        }

        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            SidingMarker siding = ScenarioSidingMarkerRegistry.get(client.level).marker(markerId);
            if (siding != null) {
                return siding.displayName();
            }
        }

        return translate("screen.jrm.scenario_editor.depot_unknown");
    }

    private static String depotAssignmentLabel(Integer markerId) {
        return markerId == null ? translate("screen.jrm.scenario_editor.task_no_siding_selected") : sidingName(markerId);
    }

    static boolean hover(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    static float layoutScale(int guiWidth, int guiHeight) {
        float widthScale = (guiWidth - 8.0F) / screenWidth;
        float heightScale = (guiHeight - 8.0F) / screenHeight;
        return Math.max(0.1F, Math.min(1.0F, Math.min(widthScale, heightScale)));
    }

    static int layoutLeft(int guiWidth, float scale) {
        return (guiWidth - scaled(screenWidth, scale)) / 2;
    }

    static int layoutTop(int guiHeight, float scale) {
        return (guiHeight - scaled(screenHeight, scale)) / 2;
    }

    static int scaled(int value, float scale) {
        return Math.round(value * scale);
    }

    static int pages(int size, int pageSize) {
        return Math.max(1, (size + pageSize - 1) / pageSize);
    }

    static <T> List<T> page(List<T> values, int page, int pageSize) {
        if (values.isEmpty()) {
            return List.of();
        }

        int start = Math.clamp(page, 0, pages(values.size(), pageSize) - 1) * pageSize;
        return values.subList(start, Math.min(values.size(), start + pageSize));
    }

    static List<StationDefinition> stations() {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? List.of() : ScenarioNetworkRegistry.get(client.level).stations();
    }

    static List<RouteDefinition> routes() {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? List.of() : ScenarioNetworkRegistry.get(client.level).routes();
    }

    static List<LineDefinition> lines() {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? List.of() : ScenarioNetworkRegistry.get(client.level).lines();
    }

    static String fit(String text, int width, boolean hovered) {
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        if (font.width(text) <= width) {
            return text;
        }

        if (hovered) {
            client.screen.setTooltipForNextRenderPass(Component.literal(text));
        }

        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    static void renderTab(GuiGraphics guiGraphics, int x, int y, int width, boolean active, String text, int iconU, int iconV) {
        drawNine(guiGraphics, x, y, width, tabHeight, active ? 396 : 291, 32, 105, 22, 4);
        guiGraphics.blit(iconsTexture, x + tabIconInsetX, y + tabIconInsetY, tabIconSize, tabIconSize, iconU, iconV, iconSourceSize, iconSourceSize, 128, 128);
        guiGraphics.drawString(Minecraft.getInstance().font, text, x + tabTextInsetX, y + 8, 0xFFFFFFFF, true);
    }

    static void drawListRow(GuiGraphics guiGraphics, int x, int y, boolean hovered) {
        drawNine(guiGraphics, x, y, sidebarWidth, rowHeight, 323, hovered ? 91 : 76, 74, 15, 2);
    }

    static void drawTrainTaskRow(GuiGraphics guiGraphics, int x, int y, boolean hovered) {
        drawNine(guiGraphics, x, y, sidebarWidth, trainTaskRowHeight, 323, hovered ? 91 : 76, 74, 15, 2);
    }

    static void renderMap(GuiGraphics guiGraphics, int x, int y, int width, int height, ScenarioMapDataPayload mapData) {
        drawNine(guiGraphics, x, y, width, height, 291, 76, 32, 33, 2);
        ScenarioEditorMapRenderer.render(guiGraphics, x, y, width, height, mapData);
    }

    static void renderIconButton(GuiGraphics guiGraphics, int x, int y, int width, int height, boolean hovered, String text, int iconU, int iconV) {
        drawNine(guiGraphics, x, y, width, height, hovered ? 365 : 291, 54, 74, 22, 2);
        guiGraphics.blit(iconsTexture, x + iconInsetX, y + iconInsetY, iconSize, iconSize, iconU, iconV, iconSourceSize, iconSourceSize, 128, 128);
        guiGraphics.drawString(Minecraft.getInstance().font, text, x + iconTextInsetX, y + 8, 0xFFFFFFFF, true);
    }

    static void renderActionButton(GuiGraphics guiGraphics, int x, int y, int width, boolean hovered, String text) {
        drawNine(guiGraphics, x, y, width, actionButtonHeight, hovered ? 365 : 291, 54, 74, 22, 2);
        drawCenteredShadow(guiGraphics, Minecraft.getInstance().font, text, x + width / 2, y + 4, 0xFFFFFFFF);
    }

    static void renderPager(GuiGraphics guiGraphics, int x, int y, int page, int pages, int mouseX, int mouseY) {
        renderPagerButton(guiGraphics, x, y, hover(mouseX, mouseY, x, y, pagerButtonWidth, pagerButtonHeight), "\u2039");
        renderPagerButton(guiGraphics, x + sidebarWidth - pagerButtonWidth, y, hover(mouseX, mouseY, x + sidebarWidth - pagerButtonWidth, y, pagerButtonWidth, pagerButtonHeight), "\u203A");
        drawCenteredShadow(guiGraphics, Minecraft.getInstance().font, (page + 1) + "/" + pages, x + sidebarWidth / 2, y + 4, 0xFFFFFFFF);
    }

    static void renderPagerButton(GuiGraphics guiGraphics, int x, int y, boolean hovered, String text) {
        drawNine(guiGraphics, x, y, pagerButtonWidth, pagerButtonHeight, hovered ? 365 : 291, 54, 74, 22, 2);
        drawCenteredShadow(guiGraphics, Minecraft.getInstance().font, text, x + pagerButtonWidth / 2, y + 4, 0xFFFFFFFF);
    }

    static void drawCenteredShadow(GuiGraphics guiGraphics, Font font, String text, int centerX, int y, int color) {
        guiGraphics.drawString(font, text, centerX - font.width(text) / 2, y, color, true);
    }

    static void drawCenteredBold(GuiGraphics guiGraphics, Font font, String text, int centerX, int y, int color) {
        int x = centerX - font.width(text) / 2;
        guiGraphics.drawString(font, text, x, y, color, true);
        guiGraphics.drawString(font, text, x + 1, y, color, true);
    }

    static String translate(String key, Object... args) {
        return I18n.get(key, args);
    }

    static void drawNine(GuiGraphics guiGraphics, int x, int y, int width, int height, int u, int v, int w, int h, int corner) {
        int edgeWidth = Math.max(0, width - corner * 2);
        int edgeHeight = Math.max(0, height - corner * 2);
        int centerU = u + Math.min(corner, w - 1);
        int centerV = v + Math.min(corner, h - 1);

        guiGraphics.blit(texture, x, y, u, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y, u + w - corner, v, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x, y + height - corner, u, v + h - corner, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y + height - corner, u + w - corner, v + h - corner, corner, corner, textureWidth, textureHeight);
        if (edgeWidth > 0) {
            guiGraphics.blit(texture, x + corner, y, edgeWidth, corner, centerU, v, 1, corner, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + corner, y + height - corner, edgeWidth, corner, centerU, v + h - corner, 1, corner, textureWidth, textureHeight);
        }

        if (edgeHeight > 0) {
            guiGraphics.blit(texture, x, y + corner, corner, edgeHeight, u, centerV, corner, 1, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + width - corner, y + corner, corner, edgeHeight, u + w - corner, centerV, corner, 1, textureWidth, textureHeight);
        }

        if (edgeWidth > 0 && edgeHeight > 0) {
            guiGraphics.blit(texture, x + corner, y + corner, edgeWidth, edgeHeight, centerU, centerV, 1, 1, textureWidth, textureHeight);
        }
    }

    record BrowseEntry(UUID id, String name) {}
    record Draft(String name, List<Integer> markerIds, String code, int color, boolean major, Map<UUID, String> stationNumbers) {}
    record TrainTask(ScenarioTrainRouteRegistry.TaskEntry taskEntry, String displayName, String detailText) {}
    record AvailableTrainTask(ScenarioTrainRouteRegistry.TaskEntry taskEntry, String displayName) {}
}
