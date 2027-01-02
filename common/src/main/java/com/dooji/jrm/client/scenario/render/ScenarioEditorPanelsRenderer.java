package com.dooji.jrm.client.scenario.render;

import static com.dooji.jrm.client.scenario.render.ScenarioEditorPanelsState.*;

import com.dooji.jrm.client.gui.ModelPickerScreen;
import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.network.ScenarioMapDataPayload;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class ScenarioEditorPanelsRenderer {
    private ScenarioEditorPanelsRenderer() {
    }

    static boolean isTrainSection() {
        return activeTab == Tab.NETWORK && activeSection == Section.TRAINS;
    }

    public static void initScreen(ScenarioEditorScreen screen) {
        ScenarioEditorPanelsState.initScreen(screen);
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, ScenarioMapDataPayload mapData, boolean markers) {
        if (mapData == null) {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
                return;
            }

            applyWidgetLayout();
            syncTrainEditorState();
            markers = activeTab == Tab.MARKERS;
        }

        float scale = ScenarioEditorPanels.layoutScale(guiGraphics.guiWidth(), guiGraphics.guiHeight());
        int left = ScenarioEditorPanels.layoutLeft(guiGraphics.guiWidth(), scale);
        int top = ScenarioEditorPanels.layoutTop(guiGraphics.guiHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        ScenarioEditorMapRenderer.setRenderTransform(left, top, scale);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(left, top, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);

        int bottomY = ScenarioEditorPanels.topHeight + ScenarioEditorPanels.contentGapY;

        ScenarioEditorPanels.renderBase(guiGraphics);
        ScenarioEditorPanels.renderTabs(guiGraphics, !markers);

        if (markers) {
            ScenarioEditorPanels.renderMarkers(guiGraphics, bottomY, localMouseX, localMouseY, mapData);
            guiGraphics.pose().popPose();
            return;
        }

        if (mapData != null || activeSection == Section.HOME) {
            ScenarioEditorPanels.renderHome(guiGraphics, bottomY, localMouseX, localMouseY, mapData);
            guiGraphics.pose().popPose();
            return;
        }

        if (activeSection == Section.TRAINS) {
            if (ScenarioEditorClient.selectedTrainConsistId() == null) {
                ScenarioEditorPanels.renderTrains(guiGraphics, bottomY, localMouseX, localMouseY);
            } else {
                trainTaskPage = Math.clamp(trainTaskPage, 0, ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows) - 1);
                int availableCount = trainDepotPickerTaskIndex >= 0 ? ScenarioEditorPanels.filteredSidings("").size() : ScenarioEditorPanels.availableTrainTasks().size();
                trainAvailablePage = Math.clamp(trainAvailablePage, 0, ScenarioEditorPanels.pages(availableCount, ScenarioEditorPanels.trainAvailableRows) - 1);
                ScenarioEditorPanels.renderTrainEditor(guiGraphics, bottomY, localMouseX, localMouseY, trainTaskPage, trainAvailablePage, trainDepotPickerTaskIndex >= 0);
            }
            
            guiGraphics.pose().popPose();
            return;
        }

        if (activeMode == Mode.BROWSE) {
            boolean sidingPicker = activeSection == Section.SIDINGS;
            List<String> names;
            int pages;
            if (sidingPicker) {
                List<SidingMarker> sidings = ScenarioEditorPanels.filteredSidings(browseSearch);
                pages = ScenarioEditorPanels.pages(sidings.size(), ScenarioEditorPanels.sidingRows);
                names = ScenarioEditorPanels.page(sidings, browsePage, ScenarioEditorPanels.sidingRows).stream().map(SidingMarker::displayName).toList();
            } else {
                List<ScenarioEditorPanels.BrowseEntry> entries = ScenarioEditorPanels.browseEntries(activeSection, browseSearch);
                pages = ScenarioEditorPanels.pages(entries.size(), ScenarioEditorPanels.browseRows);
                names = ScenarioEditorPanels.page(entries, browsePage, ScenarioEditorPanels.browseRows).stream().map(ScenarioEditorPanels.BrowseEntry::name).toList();
            }

            browsePage = Math.clamp(browsePage, 0, pages - 1);
            ScenarioEditorPanels.renderBrowse(guiGraphics, bottomY, localMouseX, localMouseY, names, browsePage, pages, sidingPicker);
            guiGraphics.pose().popPose();
            return;
        }

        List<PlatformOption> selected = ScenarioEditorPanels.filteredSelected(editingPlatformIds);
        List<PlatformOption> picker = stationNumberMode ? List.of() : ScenarioEditorPanels.filteredPicker(activeSection, editingPlatformIds, pickerSearch);
        int selectedRows = ScenarioEditorPanels.currentSelectedRows(activeSection);
        int pickerRows = ScenarioEditorPanels.currentPickerRows(activeSection);
        int selectedPages = ScenarioEditorPanels.pages(selected.size(), selectedRows);
        int pickerPages = ScenarioEditorPanels.pages(stationNumberMode ? filteredStationCount : picker.size(), pickerRows);
        selectedPage = Math.clamp(selectedPage, 0, selectedPages - 1);
        pickerPage = Math.clamp(pickerPage, 0, pickerPages - 1);
        ScenarioEditorPanels.renderEditor(
                guiGraphics,
                bottomY,
                localMouseX,
                localMouseY,
                activeSection,
                editMajor,
                stationNumberMode,
                editingId == null,
                ScenarioEditorPanels.page(selected, selectedPage, selectedRows).stream().map(ScenarioPlatformMarkerClient::platformLabel).toList(),
                selectedPage,
                selectedPages,
                stationNumberMode ? visibleStations.stream().map(StationDefinition::displayName).toList() : ScenarioEditorPanels.page(picker, pickerPage, pickerRows).stream().map(ScenarioPlatformMarkerClient::platformLabel).toList(),
                pickerPage,
                pickerPages
        );
        guiGraphics.pose().popPose();
    }

    public static boolean mouseClicked(int mouseX, int mouseY, int button) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = ScenarioEditorPanels.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        int left = ScenarioEditorPanels.layoutLeft(client.getWindow().getGuiScaledWidth(), scale);
        int top = ScenarioEditorPanels.layoutTop(client.getWindow().getGuiScaledHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        int bottomY = ScenarioEditorPanels.topHeight + ScenarioEditorPanels.contentGapY;

        if (clickTabs(localMouseX, localMouseY, 0, 0)) {
            return true;
        }

        if (activeTab == Tab.MARKERS) {
            if (clickMarkers(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }

            return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanels.mapHeight);
        }

        if (activeSection == Section.HOME) {
            if (clickHome(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }

            return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanels.mapHeight);
        }

        if (activeSection == Section.TRAINS) {
            if (ScenarioEditorClient.selectedTrainConsistId() == null) {
                if (clickTrains(localMouseX, localMouseY, 0, bottomY)) {
                    return true;
                }

                return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanels.mapHeight);
            }

            if (clickTrainEditor(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }

            return false;
        }

        if (activeMode == Mode.BROWSE) {
            if (clickBrowse(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }
        } else if (clickEditor(localMouseX, localMouseY, 0, bottomY)) {
            return true;
        }

        return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanels.mapHeight);
    }

    public static boolean mouseDragged(int mouseX, int mouseY, int button, double dragX, double dragY) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = ScenarioEditorPanels.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        return ScenarioEditorMapRenderer.mouseDragged(button, dragX / scale, dragY / scale);
    }

    public static boolean mouseReleased(int button) {
        return ScenarioEditorMapRenderer.mouseReleased(button);
    }

    public static boolean mouseScrolled(int mouseX, int mouseY, double scrollY) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = ScenarioEditorPanels.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        int left = ScenarioEditorPanels.layoutLeft(client.getWindow().getGuiScaledWidth(), scale);
        int top = ScenarioEditorPanels.layoutTop(client.getWindow().getGuiScaledHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        int bottomY = ScenarioEditorPanels.topHeight + ScenarioEditorPanels.contentGapY;
        return ScenarioEditorMapRenderer.mouseScrolled(localMouseX, localMouseY, scrollY, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanels.mapHeight);
    }

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeTab == Tab.NETWORK && activeSection == Section.SIDINGS) {
            activeSection = Section.TRAINS;
            focus(null);
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeMode == Mode.EDIT) {
            exitEditor();
            return true;
        }

        return false;
    }

    private static boolean clickTabs(int mouseX, int mouseY, int left, int top) {
        int width = (ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.tabInsetX * 2 - ScenarioEditorPanels.tabGap) / 2;
        int x = left + ScenarioEditorPanels.tabInsetX;
        int y = top + ScenarioEditorPanels.tabInsetY;
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, width, ScenarioEditorPanels.tabHeight)) {
            activeTab = Tab.NETWORK;
            focus(activeSection == Section.HOME || activeMode != Mode.EDIT ? browseSearchBox : nameBox);
            return true;
        }

        x += width + ScenarioEditorPanels.tabGap;
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, width, ScenarioEditorPanels.tabHeight)) {
            activeTab = Tab.MARKERS;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickHome(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanels.padding;
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonOneY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            activeSection = Section.STATIONS;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonTwoY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            activeSection = Section.LINES;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonThreeY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            activeSection = Section.ROUTES;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonFourY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            activeSection = Section.TRAINS;
            activeMode = Mode.BROWSE;
            trainTaskPage = 0;
            trainAvailablePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickTrains(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanels.padding;
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.browseAddY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            activeSection = Section.SIDINGS;
            browseSearchBox.setValue("");
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.browseBackY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            activeSection = Section.HOME;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickTrainEditor(int mouseX, int mouseY, int left, int top) {
        int panelX = left + ScenarioEditorPanels.padding;
        int panelY = top + ScenarioEditorPanels.padding;
        int panelWidth = ScenarioEditorPanels.screenWidth - ScenarioEditorPanels.padding * 2;
        int columnsWidth = ScenarioEditorPanels.sidebarWidth * 3 + 20;
        int columnsX = panelX + (panelWidth - columnsWidth) / 2;
        int leftX = columnsX;
        int rightX = leftX + ScenarioEditorPanels.sidebarWidth + 10;
        int controlsY = panelY + 18;
        int listStartY = panelY + 66;
        int pagerY = panelY + 153;
        int buttonY = panelY + ScenarioEditorPanels.mapHeight - ScenarioEditorPanels.actionButtonHeight - 12;
        int buttonGap = 10;
        int buttonsWidth = ScenarioEditorPanels.sidebarWidth * 3 + buttonGap * 2;
        int startButtonX = panelX + (panelWidth - buttonsWidth) / 2;
        int saveButtonX = startButtonX + ScenarioEditorPanels.sidebarWidth + buttonGap;
        int backButtonX = saveButtonX + ScenarioEditorPanels.sidebarWidth + buttonGap;

        if (ScenarioEditorPanels.hover(mouseX, mouseY, leftX, controlsY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            ScenarioEditorClient.toggleSelectedTrainDriver();
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, rightX, controlsY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            ScenarioEditorClient.toggleSelectedTrainLoopRoute();
            return true;
        }

        List<ScenarioEditorPanels.TrainTask> tasks = ScenarioEditorPanels.page(ScenarioEditorPanels.trainTasks(), trainTaskPage, ScenarioEditorPanels.trainTaskRows);
        int taskStart = Math.clamp(trainTaskPage, 0, ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows) - 1) * ScenarioEditorPanels.trainTaskRows;
        for (int i = 0; i < tasks.size(); i++) {
            int y = listStartY + i * ScenarioEditorPanels.trainTaskRowHeight;
            if (!ScenarioEditorPanels.hover(mouseX, mouseY, leftX, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.trainTaskRowHeight)) {
                continue;
            }

            int actualIndex = taskStart + i;
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = tasks.get(i).taskEntry();
            ScenarioEditorClient.setSelectedTrainTaskIndex(actualIndex);

            if (!taskEntry.isFixedTerminal() && mouseX >= leftX + ScenarioEditorPanels.sidebarWidth - 36 && mouseX < leftX + ScenarioEditorPanels.sidebarWidth - 26) {
                ScenarioEditorClient.moveSelectedTrainTaskUp();
            } else if (!taskEntry.isFixedTerminal() && mouseX >= leftX + ScenarioEditorPanels.sidebarWidth - 26 && mouseX < leftX + ScenarioEditorPanels.sidebarWidth - 16) {
                ScenarioEditorClient.moveSelectedTrainTaskDown();
            } else if (!taskEntry.isFixedTerminal() && mouseX >= leftX + ScenarioEditorPanels.sidebarWidth - 14) {
                ScenarioEditorClient.removeSelectedTrainTask();
            } else if (taskEntry.usesDepotAssignment()) {
                trainDepotPickerTaskIndex = actualIndex;
                trainAvailablePage = 0;
            }

            trainTaskPage = Math.clamp(ScenarioEditorClient.selectedTrainTaskIndex() / ScenarioEditorPanels.trainTaskRows, 0, ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows) - 1);
            return true;
        }

        if (clickTrainPager(mouseX, mouseY, leftX, pagerY, TrainPagerTarget.TASK)) {
            return true;
        }

        if (trainDepotPickerTaskIndex >= 0) {
            List<SidingMarker> depots = ScenarioEditorPanels.page(ScenarioEditorPanels.filteredSidings(""), trainAvailablePage, ScenarioEditorPanels.trainAvailableRows);
            for (int i = 0; i < depots.size(); i++) {
                int y = listStartY + i * ScenarioEditorPanels.rowHeight;
                if (ScenarioEditorPanels.hover(mouseX, mouseY, rightX, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                    ScenarioEditorClient.setSelectedTrainTaskDepot(trainDepotPickerTaskIndex, depots.get(i).markerId());
                    ScenarioEditorClient.setSelectedTrainTaskIndex(trainDepotPickerTaskIndex);
                    trainDepotPickerTaskIndex = -1;
                    return true;
                }
            }
        } else {
            List<ScenarioEditorPanels.AvailableTrainTask> availableTasks = ScenarioEditorPanels.page(ScenarioEditorPanels.availableTrainTasks(), trainAvailablePage, ScenarioEditorPanels.trainAvailableRows);
            for (int i = 0; i < availableTasks.size(); i++) {
                int y = listStartY + i * ScenarioEditorPanels.rowHeight;
                if (ScenarioEditorPanels.hover(mouseX, mouseY, rightX, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                    ScenarioEditorClient.addSelectedTrainTask(availableTasks.get(i).taskEntry());
                    trainTaskPage = Math.clamp(ScenarioEditorClient.selectedTrainTaskIndex() / ScenarioEditorPanels.trainTaskRows, 0, ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows) - 1);
                    return true;
                }
            }
        }

        if (clickTrainPager(mouseX, mouseY, rightX, pagerY, TrainPagerTarget.AVAILABLE)) {
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, startButtonX, buttonY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            ScenarioEditorClient.startSelectedTrainDriver();
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, saveButtonX, buttonY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            ScenarioEditorClient.saveSelectedTrain();
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, backButtonX, buttonY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            trainDepotPickerTaskIndex = -1;
            ScenarioEditorClient.clearSelectedTrain();
            trainTaskPage = 0;
            trainAvailablePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickMarkers(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanels.padding;
        Minecraft client = Minecraft.getInstance();
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonOneY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.PLATFORM);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonTwoY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.SIDING);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonThreeY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.PLATFORM_DOOR);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonFourY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.LINK);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonFiveY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.SOUND);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonSixY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            client.setScreen(new ModelPickerScreen(OpenModelPickerScreenPayload.forGantry()));
            focus(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.homeButtonSevenY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerManageMode(client);
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickBrowse(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanels.padding;
        if (clickPager(mouseX, mouseY, x, top + (activeSection == Section.SIDINGS ? ScenarioEditorPanels.sidingPagerY : ScenarioEditorPanels.browsePagerY), PagerTarget.BROWSE)) {
            return true;
        }

        if (activeSection == Section.SIDINGS) {
            List<SidingMarker> sidings = ScenarioEditorPanels.page(ScenarioEditorPanels.filteredSidings(browseSearch), browsePage, ScenarioEditorPanels.sidingRows);
            for (int i = 0; i < sidings.size(); i++) {
                int y = top + ScenarioEditorPanels.browseListY + i * ScenarioEditorPanels.rowHeight;
                if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                    ScenarioEditorMapRenderer.onScreenClosed();
                    Minecraft.getInstance().setScreen(new ScenarioTrainConsistScreen(sidings.get(i)));
                    return true;
                }
            }

            if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.browseBackY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
                activeSection = Section.TRAINS;
                focus(null);
                return true;
            }

            return false;
        }

        List<ScenarioEditorPanels.BrowseEntry> entries = ScenarioEditorPanels.page(ScenarioEditorPanels.browseEntries(activeSection, browseSearch), browsePage, ScenarioEditorPanels.browseRows);
        for (int i = 0; i < entries.size(); i++) {
            int y = top + ScenarioEditorPanels.browseListY + i * ScenarioEditorPanels.rowHeight;
            if (!ScenarioEditorPanels.hover(mouseX, mouseY, x, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                continue;
            }

            if (mouseX >= x + ScenarioEditorPanels.sidebarWidth - 14) {
                ScenarioEditorPanels.sendDelete(activeSection, entries.get(i).id());
            } else {
                edit(entries.get(i).id());
            }

            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.browseAddY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            edit(null);
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, top + ScenarioEditorPanels.browseBackY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            activeSection = Section.HOME;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickEditor(int mouseX, int mouseY, int left, int top) {
        int primaryX = left + ScenarioEditorPanels.padding;
        int secondaryX = primaryX + ScenarioEditorPanels.sidebarWidth + ScenarioEditorPanels.columnGap;

        boolean line = activeSection == Section.LINES;
        int listStartY = top + (line ? ScenarioEditorPanels.editorLineSelectedListY : ScenarioEditorPanels.editorSelectedListY);
        List<PlatformOption> selected = ScenarioEditorPanels.page(ScenarioEditorPanels.filteredSelected(editingPlatformIds), selectedPage, ScenarioEditorPanels.currentSelectedRows(activeSection));
        for (int i = 0; i < selected.size(); i++) {
            int y = listStartY + i * ScenarioEditorPanels.rowHeight;
            if (!ScenarioEditorPanels.hover(mouseX, mouseY, primaryX, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                continue;
            }

            if (activeSection == Section.ROUTES && mouseX >= primaryX + ScenarioEditorPanels.sidebarWidth - 36 && mouseX < primaryX + ScenarioEditorPanels.sidebarWidth - 26) {
                ScenarioEditorPanels.moveMarker(editingPlatformIds, selected.get(i).markerId(), -1);
            } else if (activeSection == Section.ROUTES && mouseX >= primaryX + ScenarioEditorPanels.sidebarWidth - 26 && mouseX < primaryX + ScenarioEditorPanels.sidebarWidth - 16) {
                ScenarioEditorPanels.moveMarker(editingPlatformIds, selected.get(i).markerId(), 1);
            } else {
                editingPlatformIds.remove(Integer.valueOf(selected.get(i).markerId()));
            }

            return true;
        }

        if (clickPager(mouseX, mouseY, primaryX, top + ScenarioEditorPanels.editorSelectedPagerY, PagerTarget.SELECTED)) {
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, primaryX, top + ScenarioEditorPanels.editorSaveY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            ScenarioEditorPanels.sendSave(activeSection, editingId, editName, editingPlatformIds, editLineCode, editLineColor, editMajor, editStationNumbers);
            exitEditor();
            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, primaryX, top + ScenarioEditorPanels.editorBackY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            exitEditor();
            return true;
        }

        if (activeSection == Section.STATIONS && ScenarioEditorPanels.hover(mouseX, mouseY, secondaryX, top + ScenarioEditorPanels.pickerActionY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            editMajor = !editMajor;
            return true;
        }

        if (line && ScenarioEditorPanels.hover(mouseX, mouseY, secondaryX, top + ScenarioEditorPanels.pickerActionY, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.actionButtonHeight)) {
            stationNumberMode = !stationNumberMode;
            pickerSearchBox.setValue("");
            focus(null);
            return true;
        }

        List<PlatformOption> picker = stationNumberMode ? List.of() : ScenarioEditorPanels.page(ScenarioEditorPanels.filteredPicker(activeSection, editingPlatformIds, pickerSearch), pickerPage, ScenarioEditorPanels.currentPickerRows(activeSection));
        for (int i = 0; i < picker.size(); i++) {
            int y = top + ScenarioEditorPanels.pickerListY + i * ScenarioEditorPanels.rowHeight;
            if (ScenarioEditorPanels.hover(mouseX, mouseY, secondaryX, y, ScenarioEditorPanels.sidebarWidth, ScenarioEditorPanels.rowHeight)) {
                editingPlatformIds.add(picker.get(i).markerId());
                return true;
            }
        }

        return clickPager(mouseX, mouseY, secondaryX, top + (activeSection == Section.ROUTES ? ScenarioEditorPanels.routePickerPagerY : ScenarioEditorPanels.pickerPagerY), PagerTarget.PICKER);
    }

    private static boolean clickPager(int mouseX, int mouseY, int x, int y, PagerTarget pagerTarget) {
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            switch (pagerTarget) {
                case BROWSE -> browsePage = Math.max(0, browsePage - 1);
                case SELECTED -> selectedPage = Math.max(0, selectedPage - 1);
                case PICKER -> pickerPage = Math.max(0, pickerPage - 1);
            }

            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x + ScenarioEditorPanels.sidebarWidth - ScenarioEditorPanels.pagerButtonWidth, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            int count = switch (pagerTarget) {
                case BROWSE -> ScenarioEditorPanels.pages(
                        activeSection == Section.SIDINGS ? ScenarioEditorPanels.filteredSidings(browseSearch).size() : ScenarioEditorPanels.browseEntries(activeSection, browseSearch).size(),
                        activeSection == Section.SIDINGS ? ScenarioEditorPanels.sidingRows : ScenarioEditorPanels.browseRows
                );
                case SELECTED -> ScenarioEditorPanels.pages(ScenarioEditorPanels.filteredSelected(editingPlatformIds).size(), ScenarioEditorPanels.currentSelectedRows(activeSection));
                case PICKER -> ScenarioEditorPanels.pages(
                        stationNumberMode ? filteredStationCount : ScenarioEditorPanels.filteredPicker(activeSection, editingPlatformIds, pickerSearch).size(),
                        ScenarioEditorPanels.currentPickerRows(activeSection)
                );
            };
            switch (pagerTarget) {
                case BROWSE -> browsePage = Math.min(count - 1, browsePage + 1);
                case SELECTED -> selectedPage = Math.min(count - 1, selectedPage + 1);
                case PICKER -> pickerPage = Math.min(count - 1, pickerPage + 1);
            }

            return true;
        }

        return false;
    }

    private static boolean clickTrainPager(int mouseX, int mouseY, int x, int y, TrainPagerTarget pagerTarget) {
        int count = switch (pagerTarget) {
            case TASK -> ScenarioEditorPanels.pages(ScenarioEditorPanels.trainTasks().size(), ScenarioEditorPanels.trainTaskRows);
            case AVAILABLE -> ScenarioEditorPanels.pages(
                    trainDepotPickerTaskIndex >= 0 ? ScenarioEditorPanels.filteredSidings("").size() : ScenarioEditorPanels.availableTrainTasks().size(),
                    ScenarioEditorPanels.trainAvailableRows
            );
        };
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            switch (pagerTarget) {
                case TASK -> trainTaskPage = Math.max(0, trainTaskPage - 1);
                case AVAILABLE -> trainAvailablePage = Math.max(0, trainAvailablePage - 1);
            }

            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x + ScenarioEditorPanels.sidebarWidth - ScenarioEditorPanels.pagerButtonWidth, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            switch (pagerTarget) {
                case TASK -> trainTaskPage = Math.min(count - 1, trainTaskPage + 1);
                case AVAILABLE -> trainAvailablePage = Math.min(count - 1, trainAvailablePage + 1);
            }

            return true;
        }

        return false;
    }
}
