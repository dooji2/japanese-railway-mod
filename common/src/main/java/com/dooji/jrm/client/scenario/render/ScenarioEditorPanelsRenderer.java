package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dooji.jrm.client.scenario.render.ScenarioEditorPanelsUtil.*;

public final class ScenarioEditorPanelsRenderer {
    private static Tab activeTab = Tab.NETWORK;
    private static Section activeSection = Section.HOME;
    private static Mode activeMode = Mode.BROWSE;

    private static String browseSearch = "";
    private static String editName = "";
    private static String pickerSearch = "";

    private static UUID editingId;
    private static final List<Integer> editingPlatformIds = new ArrayList<>();
    private static int browsePage;
    private static int selectedPage;
    private static int pickerPage;

    private static ScenarioEditorScreen currentScreen;
    private static EditBox browseSearchBox;
    private static EditBox nameBox;
    private static EditBox pickerSearchBox;

    private ScenarioEditorPanelsRenderer() {
    }

    public static void initScreen(ScenarioEditorScreen screen) {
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

        browseSearchBox.setValue(browseSearch);
        nameBox.setValue(editName);
        pickerSearchBox.setValue(pickerSearch);
        applyWidgetLayout();
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return;
        }

        applyWidgetLayout();

        float scale = layoutScale(guiGraphics.guiWidth(), guiGraphics.guiHeight());
        int left = layoutLeft(guiGraphics.guiWidth(), scale);
        int top = layoutTop(guiGraphics.guiHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(left, top, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);

        int bottomY = topHeight + contentGapY;

        renderBase(guiGraphics);
        renderTabs(guiGraphics, activeTab == Tab.NETWORK, localMouseX, localMouseY);

        if (activeTab == Tab.MARKERS) {
            renderMarkers(guiGraphics, bottomY, localMouseX, localMouseY);
            guiGraphics.pose().popPose();
            return;
        }

        if (activeSection == Section.HOME) {
            renderHome(guiGraphics, bottomY, localMouseX, localMouseY);
            guiGraphics.pose().popPose();
            return;
        }

        if (activeMode == Mode.BROWSE) {
            List<ScenarioEditorPanelsUtil.BrowseEntry> entries = browseEntries(activeSection == Section.STATIONS, browseSearch);
            browsePage = Math.clamp(browsePage, 0, pages(entries.size(), browseRows) - 1);
            renderBrowse(guiGraphics, bottomY, localMouseX, localMouseY, page(entries, browsePage, browseRows).stream().map(ScenarioEditorPanelsUtil.BrowseEntry::name).toList(), browsePage, pages(entries.size(), browseRows));
            guiGraphics.pose().popPose();
            return;
        }

        List<PlatformOption> selected = filteredSelected(editingPlatformIds);
        List<PlatformOption> picker = filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch);
        selectedPage = Math.clamp(selectedPage, 0, pages(selected.size(), currentSelectedRows(activeSection == Section.STATIONS)) - 1);
        pickerPage = Math.clamp(pickerPage, 0, pages(picker.size(), pickerRows) - 1);
        renderEditor(
                guiGraphics,
                bottomY,
                localMouseX,
                localMouseY,
                activeSection == Section.STATIONS,
                editingId == null,
                page(selected, selectedPage, currentSelectedRows(activeSection == Section.STATIONS)).stream().map(PlatformOption::displayName).toList(),
                selectedPage,
                pages(selected.size(), currentSelectedRows(activeSection == Section.STATIONS)),
                page(picker, pickerPage, pickerRows).stream().map(PlatformOption::displayName).toList(),
                pickerPage,
                pages(picker.size(), pickerRows)
        );
        guiGraphics.pose().popPose();
    }

    public static void renderWidgets(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (browseSearchBox != null && browseSearchBox.visible) {
            browseSearchBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (nameBox != null && nameBox.visible) {
            nameBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        if (pickerSearchBox != null && pickerSearchBox.visible) {
            pickerSearchBox.render(guiGraphics, mouseX, mouseY, partialTick);
        }
    }

    public static boolean mouseClicked(int mouseX, int mouseY, int button) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        int left = layoutLeft(client.getWindow().getGuiScaledWidth(), scale);
        int top = layoutTop(client.getWindow().getGuiScaledHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        int bottomY = topHeight + contentGapY;

        if (hitVisibleBox(mouseX, mouseY, browseSearchBox) || hitVisibleBox(mouseX, mouseY, nameBox) || hitVisibleBox(mouseX, mouseY, pickerSearchBox)) {
            return false;
        }

        if (clickTabs(localMouseX, localMouseY, 0, 0)) {
            return true;
        }

        if (activeTab == Tab.MARKERS) {
            return clickMarkers(localMouseX, localMouseY, 0, bottomY);
        }

        if (activeSection == Section.HOME) {
            return clickHome(localMouseX, localMouseY, 0, bottomY);
        }

        return activeMode == Mode.BROWSE ? clickBrowse(localMouseX, localMouseY, 0, bottomY) : clickEditor(localMouseX, localMouseY, 0, bottomY);
    }

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeMode == Mode.EDIT) {
            exitEditor();
            return true;
        }

        return false;
    }

    private static EditBox createBox(ScenarioEditorScreen screen, Font font, int maxLength, Consumer<String> responder) {
        EditBox box = new EditBox(font, 0, 0, sidebarWidth, searchHeight, Component.empty());
        box.setBordered(true);
        box.setCanLoseFocus(true);
        box.setTextColor(0xFFFFFFFF);
        box.setTextColorUneditable(0xFFFFFFFF);
        box.setMaxLength(maxLength);
        box.setResponder(responder);
        return screen.addScenarioWidget(box);
    }

    private static void applyWidgetLayout() {
        if (currentScreen == null) {
            return;
        }

        float scale = layoutScale(currentScreen.width, currentScreen.height);
        int left = layoutLeft(currentScreen.width, scale);
        int top = layoutTop(currentScreen.height, scale);
        int bottomY = top + scaled(topHeight + contentGapY, scale);

        boolean showBrowse = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeMode == Mode.BROWSE;
        boolean showName = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeMode == Mode.EDIT;
        boolean showPicker = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeMode == Mode.EDIT;

        if (showBrowse) {
            show(browseSearchBox, left + scaled(padding, scale), bottomY + scaled(browseSearchY, scale), scaled(sidebarWidth, scale), scaled(searchHeight, scale), null);
        } else {
            hide(browseSearchBox);
        }

        if (showName) {
            show(nameBox, left + scaled(padding, scale), bottomY + scaled(editorNameFieldY, scale), scaled(sidebarWidth, scale), scaled(searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.station_name" : "screen.jrm.scenario_editor.route_name").withStyle(ChatFormatting.GRAY));
        } else {
            hide(nameBox);
        }

        if (showPicker) {
            show(pickerSearchBox, left + scaled(padding + sidebarWidth + columnGap, scale), bottomY + scaled(pickerSearchY, scale), scaled(sidebarWidth, scale), scaled(searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.find_platforms" : "screen.jrm.scenario_editor.find_all").withStyle(ChatFormatting.GRAY));
        } else {
            hide(pickerSearchBox);
        }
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

    private static void focus(EditBox box) {
        if (browseSearchBox != null) {
            browseSearchBox.setFocused(false);
        }

        if (nameBox != null) {
            nameBox.setFocused(false);
        }

        if (pickerSearchBox != null) {
            pickerSearchBox.setFocused(false);
        }

        if (box != null) {
            box.setFocused(true);
            if (currentScreen != null) {
                currentScreen.setFocused(box);
            }
        }
    }

    private static boolean hitVisibleBox(int mouseX, int mouseY, EditBox box) {
        return box != null && box.visible && box.isMouseOver(mouseX, mouseY);
    }

    private static boolean clickTabs(int mouseX, int mouseY, int left, int top) {
        int width = (screenWidth - tabInsetX * 2 - tabGap) / 2;
        int x = left + tabInsetX;
        int y = top + tabInsetY;
        if (hover(mouseX, mouseY, x, y, width, tabHeight)) {
            activeTab = Tab.NETWORK;
            focus(activeSection == Section.HOME || activeMode != Mode.EDIT ? browseSearchBox : nameBox);
            return true;
        }

        x += width + tabGap;
        if (hover(mouseX, mouseY, x, y, width, tabHeight)) {
            activeTab = Tab.MARKERS;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickHome(int mouseX, int mouseY, int left, int top) {
        int x = left + padding;
        if (hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight)) {
            activeSection = Section.STATIONS;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight)) {
            activeSection = Section.ROUTES;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        return false;
    }

    private static boolean clickMarkers(int mouseX, int mouseY, int left, int top) {
        int x = left + padding;
        Minecraft client = Minecraft.getInstance();
        if (hover(mouseX, mouseY, x, top + homeButtonOneY, sidebarWidth, iconButtonHeight)) {
            ScenarioEditorClient.startPlatformMarkerMode(client);
            focus(null);
            return true;
        }

        if (hover(mouseX, mouseY, x, top + homeButtonTwoY, sidebarWidth, iconButtonHeight)) {
            ScenarioEditorClient.startPlatformMarkerManageMode(client);
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickBrowse(int mouseX, int mouseY, int left, int top) {
        int x = left + padding;
        List<ScenarioEditorPanelsUtil.BrowseEntry> entries = page(browseEntries(activeSection == Section.STATIONS, browseSearch), browsePage, browseRows);
        for (int i = 0; i < entries.size(); i++) {
            int y = top + browseListY + i * rowHeight;
            if (!hover(mouseX, mouseY, x, y, sidebarWidth, rowHeight)) {
                continue;
            }

            if (mouseX >= x + sidebarWidth - 14) {
                sendDelete(activeSection == Section.STATIONS, entries.get(i).id());
            } else {
                edit(entries.get(i).id());
            }

            return true;
        }

        if (clickPager(mouseX, mouseY, x, top + browsePagerY, PagerTarget.BROWSE)) {
            return true;
        }

        if (hover(mouseX, mouseY, x, top + browseAddY, sidebarWidth, actionButtonHeight)) {
            activeMode = Mode.EDIT;
            editingId = null;
            editingPlatformIds.clear();
            editName = "";
            pickerSearch = "";
            selectedPage = 0;
            pickerPage = 0;
            syncEditBoxes();
            focus(nameBox);
            return true;
        }

        if (hover(mouseX, mouseY, x, top + browseBackY, sidebarWidth, actionButtonHeight)) {
            activeSection = Section.HOME;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickEditor(int mouseX, int mouseY, int left, int top) {
        int primaryX = left + padding;
        int secondaryX = primaryX + sidebarWidth + columnGap;

        List<PlatformOption> selected = page(filteredSelected(editingPlatformIds), selectedPage, currentSelectedRows(activeSection == Section.STATIONS));
        for (int i = 0; i < selected.size(); i++) {
            int y = top + editorSelectedListY + i * rowHeight;
            if (!hover(mouseX, mouseY, primaryX, y, sidebarWidth, rowHeight)) {
                continue;
            }

            if (activeSection == Section.ROUTES && mouseX >= primaryX + sidebarWidth - 36 && mouseX < primaryX + sidebarWidth - 26) {
                moveMarker(editingPlatformIds, selected.get(i).markerId(), -1);
            } else if (activeSection == Section.ROUTES && mouseX >= primaryX + sidebarWidth - 26 && mouseX < primaryX + sidebarWidth - 16) {
                moveMarker(editingPlatformIds, selected.get(i).markerId(), 1);
            } else {
                removeMarker(activeSection == Section.STATIONS, editingPlatformIds, selected.get(i).markerId());
            }

            return true;
        }

        if (clickPager(mouseX, mouseY, primaryX, top + editorSelectedPagerY, PagerTarget.SELECTED)) {
            return true;
        }

        if (hover(mouseX, mouseY, primaryX, top + editorSaveY, sidebarWidth, actionButtonHeight)) {
            sendSave(activeSection == Section.STATIONS, editingId, editName, editingPlatformIds);
            exitEditor();
            return true;
        }

        if (hover(mouseX, mouseY, primaryX, top + editorBackY, sidebarWidth, actionButtonHeight)) {
            exitEditor();
            return true;
        }

        List<PlatformOption> picker = page(filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch), pickerPage, pickerRows);
        for (int i = 0; i < picker.size(); i++) {
            int y = top + pickerListY + i * rowHeight;
            if (hover(mouseX, mouseY, secondaryX, y, sidebarWidth, rowHeight)) {
                addMarker(activeSection == Section.STATIONS, editingPlatformIds, picker.get(i).markerId());
                return true;
            }
        }

        return clickPager(mouseX, mouseY, secondaryX, top + pickerPagerY, PagerTarget.PICKER);
    }

    private static boolean clickPager(int mouseX, int mouseY, int x, int y, PagerTarget pagerTarget) {
        int count = switch (pagerTarget) {
            case BROWSE -> pages(browseEntries(activeSection == Section.STATIONS, browseSearch).size(), browseRows);
            case SELECTED -> pages(filteredSelected(editingPlatformIds).size(), currentSelectedRows(activeSection == Section.STATIONS));
            case PICKER -> pages(filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch).size(), pickerRows);
        };
        if (hover(mouseX, mouseY, x, y, pagerButtonWidth, pagerButtonHeight)) {
            switch (pagerTarget) {
                case BROWSE -> browsePage = Math.max(0, browsePage - 1);
                case SELECTED -> selectedPage = Math.max(0, selectedPage - 1);
                case PICKER -> pickerPage = Math.max(0, pickerPage - 1);
            }

            return true;
        }

        if (hover(mouseX, mouseY, x + sidebarWidth - pagerButtonWidth, y, pagerButtonWidth, pagerButtonHeight)) {
            switch (pagerTarget) {
                case BROWSE -> browsePage = Math.min(count - 1, browsePage + 1);
                case SELECTED -> selectedPage = Math.min(count - 1, selectedPage + 1);
                case PICKER -> pickerPage = Math.min(count - 1, pickerPage + 1);
            }

            return true;
        }

        return false;
    }

    private static void edit(UUID id) {
        editingId = id;
        editingPlatformIds.clear();
        ScenarioEditorPanelsUtil.Draft draft = loadDraft(activeSection == Section.STATIONS, id);
        editName = draft.name();
        editingPlatformIds.addAll(draft.markerIds());
        pickerSearch = "";
        selectedPage = 0;
        pickerPage = 0;
        activeMode = Mode.EDIT;
        syncEditBoxes();
        focus(nameBox);
    }

    private static void exitEditor() {
        activeMode = Mode.BROWSE;
        editingId = null;
        editName = "";
        pickerSearch = "";
        editingPlatformIds.clear();
        syncEditBoxes();
        focus(browseSearchBox);
    }

    private static void syncEditBoxes() {
        if (nameBox != null) {
            nameBox.setValue(editName);
        }

        if (pickerSearchBox != null) {
            pickerSearchBox.setValue(pickerSearch);
        }
    }

    private enum Tab {
        NETWORK,
        MARKERS
    }

    private enum Section {
        HOME,
        STATIONS,
        ROUTES
    }

    private enum Mode {
        BROWSE,
        EDIT
    }

    private enum PagerTarget {
        BROWSE,
        SELECTED,
        PICKER
    }
}
