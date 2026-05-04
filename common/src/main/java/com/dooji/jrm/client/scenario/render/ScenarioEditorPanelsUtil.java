package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.network.ScenarioRouteDeletePayload;
import com.dooji.jrm.network.SaveScenarioRoutePayload;
import com.dooji.jrm.network.ScenarioStationDeletePayload;
import com.dooji.jrm.network.SaveScenarioStationPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.RouteDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class ScenarioEditorPanelsUtil {
    static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/scenario_screen_base.png");
    static final ResourceLocation defaultTexture = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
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
    static final int trainRouteRows = 3;
    static final int trainRouteRowHeight = 27;
    static final int trainAvailableRouteRows = 5;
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
    static final int selectedRows = 4;
    static final int routeSelectedRows = 5;
    static final int pickerRows = 8;

    static final int tabInsetX = 4;
    static final int tabInsetY = 4;
    static final int tabGap = 2;
    static final int tabHeight = 24;
    static final int tabIconSize = 10;
    static final int tabIconInsetX = 5;
    static final int tabIconInsetY = 7;
    static final int tabTextInsetX = 18;

    static final int iconSize = 14;
    static final int iconInsetX = 5;
    static final int iconInsetY = 5;
    static final int iconTextInsetX = 22;

    static final int homeButtonOneY = 4;
    static final int homeButtonTwoY = homeButtonOneY + iconButtonHeight + 1;
    static final int homeButtonThreeY = homeButtonTwoY + iconButtonHeight + 1;
    static final int homeButtonFourY = homeButtonThreeY + iconButtonHeight + 1;
    static final int homeButtonFiveY = homeButtonFourY + iconButtonHeight + 1;

    static final int browseSearchY = 4;
    static final int browseListY = 27;
    static final int browsePagerY = 156;
    static final int browseAddY = 175;
    static final int browseBackY = browseAddY + actionButtonHeight + actionButtonGap;

    static final int editorTitleY = 7;
    static final int editorNameFieldY = 17;
    static final int editorListLabelY = 40;
    static final int editorSelectedListY = 51;
    static final int editorSelectedPagerY = 156;
    static final int editorSaveY = 175;
    static final int editorBackY = editorSaveY + actionButtonHeight + actionButtonGap;

    static final int pickerTitleY = 7;
    static final int pickerSearchY = 17;
    static final int pickerListY = 40;
    static final int pickerPagerY = 192;

    static final int mapHeight = bottomHeight - padding * 2;

    private ScenarioEditorPanelsUtil() {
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
        renderTab(guiGraphics, x, y, width, networkActive, translate("screen.jrm.scenario_editor.network"));
        x += width + tabGap;
        renderTab(guiGraphics, x, y, width, !networkActive, translate("screen.jrm.scenario_editor.markers"));
    }

    static void renderHome(GuiGraphics guiGraphics, int top, int mouseX, int mouseY) {
        int x = padding;
        renderIconButton(guiGraphics, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.stations"));
        renderIconButton(guiGraphics, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.routes"));
        renderIconButton(guiGraphics, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.tab.trains"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight);
    }

    static void renderTrains(GuiGraphics guiGraphics, int top, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int x = padding;
        drawCenteredBold(guiGraphics, font, translate("screen.jrm.scenario_editor.train_select"), x + sidebarWidth / 2, top + editorTitleY, 0xFFFFFFFF);
        renderActionButton(guiGraphics, x, top + browseBackY, sidebarWidth, hover(mouseX, mouseY, x, top + browseBackY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight);
    }

    static void renderTrainEditor(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, int routePage, int availableRoutePage, boolean depotPickerMode) {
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
        int detailLabelOneY = panelY + 38;
        int detailLabelTwoY = panelY + 72;
        int detailLabelThreeY = panelY + 106;
        int detailLabelFourY = panelY + 140;
        int listStartY = panelY + 66;
        int routeRows = trainRouteRows;
        int availableRouteRows = trainAvailableRouteRows;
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
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_type"), detailX + 2, detailLabelOneY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_name"), detailX + 2, detailLabelTwoY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_background"), detailX + 2, detailLabelThreeY, 0xFFAAAAAA, true);
        guiGraphics.drawString(font, translate("screen.jrm.scenario_editor.train_service_text_color"), detailX + 2, detailLabelFourY, 0xFFAAAAAA, true);

        drawCenteredBold(guiGraphics, font, translate("screen.jrm.scenario_editor.route_queue"), leftX + sidebarWidth / 2, panelY + 44, 0xFFFFFFFF);
        List<TrainTaskOption> selectedRoutes = selectedTrainTaskOptions();
        List<TrainTaskOption> routePageOptions = page(selectedRoutes, routePage, routeRows);
        for (int routeIndex = 0; routeIndex < routePageOptions.size(); routeIndex++) {
            TrainTaskOption routeOption = routePageOptions.get(routeIndex);
            int y = listStartY + routeIndex * trainRouteRowHeight;
            boolean hovered = hover(mouseX, mouseY, leftX, y, sidebarWidth, trainRouteRowHeight);
            int actualIndex = Math.clamp(routePage, 0, pages(selectedRoutes.size(), routeRows) - 1) * routeRows + routeIndex;
            boolean selected = actualIndex == ScenarioEditorClient.selectedTrainTaskIndex();
            drawTrainRouteRow(guiGraphics, leftX, y, hovered || selected);
            int titleWidth = routeOption.taskEntry().usesTimeField() ? sidebarWidth - 38 : sidebarWidth - 8;
            guiGraphics.drawString(font, fit(routeOption.displayName(), titleWidth), leftX + 4, y + 4, 0xFFFFFFFF, true);
            if (routeOption.taskEntry().usesDepotAssignment()) {
                guiGraphics.drawString(font, fit(routeOption.detailText(), sidebarWidth - 8), leftX + 4, y + 16, 0xFFFFFFFF, true);
            }

            if (hovered && !routeOption.taskEntry().isFixedTerminal()) {
                guiGraphics.drawString(font, "\u2191", leftX + sidebarWidth - 31, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "\u2193", leftX + sidebarWidth - 21, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "x", leftX + sidebarWidth - 11, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, leftX, pagerY, routePage, pages(selectedRoutes.size(), routeRows), mouseX, mouseY);

        drawCenteredBold(guiGraphics, font, translate(depotPickerMode ? "screen.jrm.scenario_editor.available_depots" : "screen.jrm.scenario_editor.available_tasks"), rightX + sidebarWidth / 2, panelY + 44, 0xFFFFFFFF);
        List<String> availableRoutePageLabels = depotPickerMode
                ? page(trainDepotOptions(), availableRoutePage, availableRouteRows).stream().map(DepotOption::displayName).toList()
                : page(trainAvailableTaskOptions(), availableRoutePage, availableRouteRows).stream().map(TrainAvailableTaskOption::displayName).toList();
        int availableCount = depotPickerMode ? trainDepotOptions().size() : trainAvailableTaskOptions().size();
        for (int routeIndex = 0; routeIndex < availableRoutePageLabels.size(); routeIndex++) {
            String routeLabel = availableRoutePageLabels.get(routeIndex);
            int y = listStartY + routeIndex * rowHeight;
            boolean hovered = hover(mouseX, mouseY, rightX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, rightX, y, hovered);
            guiGraphics.drawString(font, fit(routeLabel, sidebarWidth - 20), rightX + 4, y + 5, 0xFFFFFFFF, true);
            if (hovered) {
                guiGraphics.drawString(font, "+", rightX + sidebarWidth - 12, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, rightX, pagerY, availableRoutePage, pages(availableCount, availableRouteRows), mouseX, mouseY);
        renderActionButton(guiGraphics, startButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, startButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.start"));
        renderActionButton(guiGraphics, saveButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, saveButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.save"));
        renderActionButton(guiGraphics, backButtonX, buttonY, sidebarWidth, hover(mouseX, mouseY, backButtonX, buttonY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
    }

    static void renderMarkers(GuiGraphics guiGraphics, int top, int mouseX, int mouseY) {
        int x = padding;
        renderIconButton(guiGraphics, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.platform"));
        renderIconButton(guiGraphics, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.siding"));
        renderIconButton(guiGraphics, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonThreeY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.platform_door_marker"));
        renderIconButton(guiGraphics, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonFourY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.link_marker"));
        renderIconButton(guiGraphics, x, top + homeButtonFiveY, sidebarWidth, iconButtonHeight, hover(mouseX, mouseY, x, top + homeButtonFiveY, sidebarWidth, iconButtonHeight), translate("screen.jrm.scenario_editor.manage_markers"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight);
    }

    static void renderBrowse(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, List<String> names, int page, int totalPages) {
        Font font = Minecraft.getInstance().font;
        int x = padding;
        for (int i = 0; i < names.size(); i++) {
            int y = top + browseListY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, x, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, x, y, hovered);
            guiGraphics.drawString(font, fit(names.get(i), sidebarWidth - 34), x + 4, y + 5, 0xFFFFFFFF, true);

            if (hovered) {
                guiGraphics.drawString(font, "\u270E", x + sidebarWidth - 20, y + 5, 0xFFFFFFFF, true);
                guiGraphics.drawString(font, "x", x + sidebarWidth - 11, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, x, top + browsePagerY, page, totalPages, mouseX, mouseY);
        renderActionButton(guiGraphics, x, top + browseAddY, sidebarWidth, hover(mouseX, mouseY, x, top + browseAddY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.add"));
        renderActionButton(guiGraphics, x, top + browseBackY, sidebarWidth, hover(mouseX, mouseY, x, top + browseBackY, sidebarWidth, actionButtonHeight), translate("screen.jrm.scenario_editor.go_back"));
        renderMap(guiGraphics, padding + sidebarWidth + columnGap, top + padding, screenWidth - padding * 2 - sidebarWidth - columnGap, mapHeight);
    }

    static void renderEditor(GuiGraphics guiGraphics, int top, int mouseX, int mouseY, boolean stationsSection, boolean createMode, List<String> selectedNames, int selectedPage, int selectedPages, List<String> pickerNames, int pickerPage, int pickerPages) {
        Font font = Minecraft.getInstance().font;
        int primaryX = padding;
        int secondaryX = primaryX + sidebarWidth + columnGap;
        int mapX = secondaryX + sidebarWidth + columnGap;

        drawCenteredBold(guiGraphics, font, createMode ? translate(stationsSection ? "screen.jrm.scenario_editor.create_station" : "screen.jrm.scenario_editor.create_route") : translate(stationsSection ? "screen.jrm.scenario_editor.edit_station" : "screen.jrm.scenario_editor.edit_route"), primaryX + sidebarWidth / 2, top + editorTitleY, 0xFFFFFFFF);
        drawCenteredShadow(guiGraphics, font, translate(stationsSection ? "screen.jrm.scenario_editor.assigned_platforms" : "screen.jrm.scenario_editor.stops"), primaryX + sidebarWidth / 2, top + editorListLabelY, 0xFFFFFFFF);

        for (int i = 0; i < selectedNames.size(); i++) {
            int y = top + editorSelectedListY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, primaryX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, primaryX, y, hovered);
            guiGraphics.drawString(font, fit(selectedNames.get(i), stationsSection ? sidebarWidth - 20 : sidebarWidth - 58), primaryX + 4, y + 5, 0xFFFFFFFF, true);
            if (hovered && !stationsSection) {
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

        drawCenteredBold(guiGraphics, font, translate(stationsSection ? "screen.jrm.scenario_editor.available_platforms" : "screen.jrm.scenario_editor.all_platforms"), secondaryX + sidebarWidth / 2, top + pickerTitleY, 0xFFFFFFFF);
        for (int i = 0; i < pickerNames.size(); i++) {
            int y = top + pickerListY + i * rowHeight;
            boolean hovered = hover(mouseX, mouseY, secondaryX, y, sidebarWidth, rowHeight);
            drawListRow(guiGraphics, secondaryX, y, hovered);
            guiGraphics.drawString(font, fit(pickerNames.get(i), sidebarWidth - 20), secondaryX + 4, y + 5, 0xFFFFFFFF, true);

            if (hovered) {
                guiGraphics.drawString(font, "+", secondaryX + sidebarWidth - 12, y + 5, 0xFFFFFFFF, true);
            }
        }

        renderPager(guiGraphics, secondaryX, top + pickerPagerY, pickerPage, pickerPages, mouseX, mouseY);
        renderMap(guiGraphics, mapX, top + padding, screenWidth - mapX - padding, mapHeight);
    }

    static List<BrowseEntry> browseEntries(boolean stationsSection, String search) {
        String lowered = search.toLowerCase();
        if (stationsSection) {
            return stations().stream()
                    .filter(station -> lowered.isEmpty() || station.displayName().toLowerCase().contains(lowered))
                    .sorted(Comparator.comparing(StationDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                    .map(station -> new BrowseEntry(station.stationId(), station.displayName()))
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

    static List<PlatformOption> filteredPicker(boolean stationsSection, List<Integer> editingPlatformIds, String pickerSearch) {
        String lowered = pickerSearch.toLowerCase();
        List<PlatformOption> options = new ArrayList<>();
        for (PlatformOption option : ScenarioPlatformMarkerClient.platformOptions()) {
            if (stationsSection && editingPlatformIds.contains(option.markerId())) {
                continue;
            }

            String platformLabel = ScenarioPlatformMarkerClient.platformLabel(option);
            if (lowered.isEmpty() || platformLabel.toLowerCase().contains(lowered)) {
                options.add(option);
            }
        }

        return options;
    }

    static Draft loadDraft(boolean stationsSection, UUID id) {
        if (stationsSection) {
            for (StationDefinition station : stations()) {
                if (station.stationId().equals(id)) {
                    return new Draft(station.displayName(), station.platformMarkerIds());
                }
            }
        } else {
            for (RouteDefinition route : routes()) {
                if (route.routeId().equals(id)) {
                    return new Draft(route.displayName(), route.platformMarkerIds());
                }
            }
        }

        return new Draft("", List.of());
    }

    static void sendDelete(boolean stationsSection, UUID id) {
        if (stationsSection) {
            Services.PLATFORM.sendToServer(new ScenarioStationDeletePayload(id));
        } else {
            Services.PLATFORM.sendToServer(new ScenarioRouteDeletePayload(id));
        }
    }

    static void sendSave(boolean stationsSection, UUID editingId, String editName, List<Integer> editingPlatformIds) {
        UUID resolvedId = editingId != null ? editingId : UUID.randomUUID();
        String resolvedName = editName.trim();

        if (stationsSection) {
            Services.PLATFORM.sendToServer(new SaveScenarioStationPayload(new StationDefinition(resolvedId, resolvedName, List.copyOf(editingPlatformIds))));
        } else {
            Services.PLATFORM.sendToServer(new SaveScenarioRoutePayload(new RouteDefinition(resolvedId, resolvedName, List.copyOf(editingPlatformIds))));
        }
    }

    static void addMarker(boolean stationsSection, List<Integer> editingPlatformIds, int markerId) {
        if (stationsSection && editingPlatformIds.contains(markerId)) {
            return;
        }

        editingPlatformIds.add(markerId);
    }

    static void removeMarker(boolean stationsSection, List<Integer> editingPlatformIds, int markerId) {
        if (stationsSection) {
            editingPlatformIds.removeIf(id -> id == markerId);
            return;
        }

        for (int i = 0; i < editingPlatformIds.size(); i++) {
            if (editingPlatformIds.get(i) == markerId) {
                editingPlatformIds.remove(i);
                return;
            }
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

    static int currentSelectedRows(boolean stationsSection) {
        return stationsSection ? selectedRows : routeSelectedRows;
    }

    static List<TrainAvailableTaskOption> trainAvailableTaskOptions() {
        List<TrainAvailableTaskOption> options = new ArrayList<>();
        routes().stream()
                .sorted(Comparator.comparing(RouteDefinition::displayName, String.CASE_INSENSITIVE_ORDER))
                .forEach(route -> options.add(new TrainAvailableTaskOption(
                        ScenarioTrainRouteRegistry.TaskEntry.route(route.routeId(), ScenarioTrainRouteRegistry.defaultRouteTime()),
                        route.displayName()
                )));
        options.add(new TrainAvailableTaskOption(
                ScenarioTrainRouteRegistry.TaskEntry.goToDepot(null),
                translate("screen.jrm.scenario_editor.task_go_to_siding")
        ));
        return List.copyOf(options);
    }

    static List<TrainTaskOption> selectedTrainTaskOptions() {
        List<TrainTaskOption> options = new ArrayList<>();
        for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : ScenarioEditorClient.selectedTrainTaskEntries()) {
            switch (taskEntry.type()) {
                case ROUTE -> options.add(new TrainTaskOption(taskEntry, trainRouteName(taskEntry.routeId()), taskEntry.normalizedTimeText()));
                case GO_TO_DEPOT -> options.add(new TrainTaskOption(taskEntry, translate("screen.jrm.scenario_editor.task_go_to_siding"), depotAssignmentLabel(taskEntry.sidingMarkerId())));
                case RETURN_TO_DEPOT -> options.add(new TrainTaskOption(taskEntry, translate("screen.jrm.scenario_editor.task_return_to_depot"), depotAssignmentLabel(taskEntry.sidingMarkerId())));
            }
        }

        return options;
    }

    static List<DepotOption> trainDepotOptions() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return List.of();
        }

        return ScenarioSidingMarkerRegistry.get(client.level).markers().stream()
                .sorted(Comparator.comparing(ScenarioSidingMarkerRegistry.SidingMarker::displayName, String.CASE_INSENSITIVE_ORDER))
                .map(marker -> new DepotOption(marker.markerId(), marker.displayName()))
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

        for (DepotOption depotOption : trainDepotOptions()) {
            if (depotOption.markerId() == markerId) {
                return depotOption.displayName();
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

    static String fit(String text, int width) {
        Font font = Minecraft.getInstance().font;
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    static void renderTab(GuiGraphics guiGraphics, int x, int y, int width, boolean active, String text) {
        drawNine(guiGraphics, x, y, width, tabHeight, active ? 396 : 291, 32, 105, 22, 4);
        guiGraphics.blit(defaultTexture, x + tabIconInsetX, y + tabIconInsetY, 0, 0, tabIconSize, tabIconSize, 1, 1);
        guiGraphics.drawString(Minecraft.getInstance().font, text, x + tabTextInsetX, y + 8, 0xFFFFFFFF, true);
    }

    static void drawListRow(GuiGraphics guiGraphics, int x, int y, boolean hovered) {
        drawNine(guiGraphics, x, y, sidebarWidth, rowHeight, 323, hovered ? 91 : 76, 74, 15, 2);
    }

    static void drawTrainRouteRow(GuiGraphics guiGraphics, int x, int y, boolean hovered) {
        drawNine(guiGraphics, x, y, sidebarWidth, trainRouteRowHeight, 323, hovered ? 91 : 76, 74, 15, 2);
    }

    static void renderMap(GuiGraphics guiGraphics, int x, int y, int width, int height) {
        drawNine(guiGraphics, x, y, width, height, 291, 76, 32, 33, 2);
        ScenarioEditorMapRenderer.render(guiGraphics, x, y, width, height);
    }

    static void renderIconButton(GuiGraphics guiGraphics, int x, int y, int width, int height, boolean hovered, String text) {
        drawNine(guiGraphics, x, y, width, height, hovered ? 365 : 291, 54, 74, 22, 2);
        guiGraphics.blit(defaultTexture, x + iconInsetX, y + iconInsetY, 0, 0, iconSize, iconSize, 1, 1);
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
    record Draft(String name, List<Integer> markerIds) {}
    record TrainTaskOption(ScenarioTrainRouteRegistry.TaskEntry taskEntry, String displayName, String detailText) {}
    record TrainAvailableTaskOption(ScenarioTrainRouteRegistry.TaskEntry taskEntry, String displayName) {}
    record DepotOption(int markerId, String displayName) {}
}
