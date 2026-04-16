package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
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
    private static int trainRoutePage;
    private static int trainAvailableRoutePage;

    private static ScenarioEditorScreen currentScreen;
    private static EditBox browseSearchBox;
    private static EditBox nameBox;
    private static EditBox pickerSearchBox;
    private static EditBox trainServiceTypeBox;
    private static EditBox trainServiceNameBox;
    private static EditBox trainServiceBackgroundColorBox;
    private static EditBox trainServiceTextColorBox;
    private static UUID trainEditorConsistId;
    private static String trainServiceType = ScenarioTrainDriverRegistry.defaultServiceType();
    private static String trainServiceName = ScenarioTrainDriverRegistry.defaultServiceName();
    private static String trainServiceBackgroundColor = formatHexColor(ScenarioTrainDriverRegistry.defaultServiceBackgroundColor());
    private static String trainServiceTextColor = formatHexColor(ScenarioTrainDriverRegistry.defaultServiceTextColor());

    private ScenarioEditorPanelsRenderer() {
    }

    static boolean isTrainSection() {
        return activeTab == Tab.NETWORK && activeSection == Section.TRAINS;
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
        trainServiceTypeBox = createBox(screen, font, 32, value -> {
            trainServiceType = value;
            ScenarioEditorClient.setSelectedTrainServiceType(value);
        });
        trainServiceNameBox = createBox(screen, font, 64, value -> {
            trainServiceName = value;
            ScenarioEditorClient.setSelectedTrainServiceName(value);
        });
        trainServiceBackgroundColorBox = createBox(screen, font, 16, value -> {
            trainServiceBackgroundColor = value;
            applyTrainColor(value, true);
        });
        trainServiceTextColorBox = createBox(screen, font, 16, value -> {
            trainServiceTextColor = value;
            applyTrainColor(value, false);
        });

        browseSearchBox.setValue(browseSearch);
        nameBox.setValue(editName);
        pickerSearchBox.setValue(pickerSearch);
        trainServiceTypeBox.setValue(trainServiceType);
        trainServiceNameBox.setValue(trainServiceName);
        trainServiceBackgroundColorBox.setValue(trainServiceBackgroundColor);
        trainServiceTextColorBox.setValue(trainServiceTextColor);
        applyWidgetLayout();
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return;
        }

        applyWidgetLayout();
        syncTrainEditorState();

        float scale = ScenarioEditorPanelsUtil.layoutScale(guiGraphics.guiWidth(), guiGraphics.guiHeight());
        int left = ScenarioEditorPanelsUtil.layoutLeft(guiGraphics.guiWidth(), scale);
        int top = ScenarioEditorPanelsUtil.layoutTop(guiGraphics.guiHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        ScenarioEditorMapRenderer.setRenderTransform(left, top, scale);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(left, top, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);

        int bottomY = ScenarioEditorPanelsUtil.topHeight + ScenarioEditorPanelsUtil.contentGapY;

        ScenarioEditorPanelsUtil.renderBase(guiGraphics);
        ScenarioEditorPanelsUtil.renderTabs(guiGraphics, activeTab == Tab.NETWORK);

        if (activeTab == Tab.MARKERS) {
            ScenarioEditorPanelsUtil.renderMarkers(guiGraphics, bottomY, localMouseX, localMouseY);
            guiGraphics.pose().popPose();
            return;
        }

        if (activeSection == Section.HOME) {
            ScenarioEditorPanelsUtil.renderHome(guiGraphics, bottomY, localMouseX, localMouseY);
            guiGraphics.pose().popPose();
            return;
        }

        if (activeSection == Section.TRAINS) {
            if (ScenarioEditorClient.selectedTrainConsistId() == null) {
                ScenarioEditorPanelsUtil.renderTrains(guiGraphics, bottomY, localMouseX, localMouseY);
            } else {
                trainRoutePage = Math.clamp(trainRoutePage, 0, ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.selectedTrainRouteOptions().size(), 5) - 1);
                trainAvailableRoutePage = Math.clamp(trainAvailableRoutePage, 0, ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.trainRouteOptions().size(), 5) - 1);
                ScenarioEditorPanelsUtil.renderTrainEditor(guiGraphics, bottomY, localMouseX, localMouseY, trainRoutePage, trainAvailableRoutePage);
            }
            
            guiGraphics.pose().popPose();
            return;
        }

        if (activeMode == Mode.BROWSE) {
            List<ScenarioEditorPanelsUtil.BrowseEntry> entries = ScenarioEditorPanelsUtil.browseEntries(activeSection == Section.STATIONS, browseSearch);
            browsePage = Math.clamp(browsePage, 0, ScenarioEditorPanelsUtil.pages(entries.size(), ScenarioEditorPanelsUtil.browseRows) - 1);
            ScenarioEditorPanelsUtil.renderBrowse(guiGraphics, bottomY, localMouseX, localMouseY, ScenarioEditorPanelsUtil.page(entries, browsePage, ScenarioEditorPanelsUtil.browseRows).stream().map(ScenarioEditorPanelsUtil.BrowseEntry::name).toList(), browsePage, ScenarioEditorPanelsUtil.pages(entries.size(), ScenarioEditorPanelsUtil.browseRows));
            guiGraphics.pose().popPose();
            return;
        }

        List<PlatformOption> selected = ScenarioEditorPanelsUtil.filteredSelected(editingPlatformIds);
        List<PlatformOption> picker = ScenarioEditorPanelsUtil.filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch);
        selectedPage = Math.clamp(selectedPage, 0, ScenarioEditorPanelsUtil.pages(selected.size(), ScenarioEditorPanelsUtil.currentSelectedRows(activeSection == Section.STATIONS)) - 1);
        pickerPage = Math.clamp(pickerPage, 0, ScenarioEditorPanelsUtil.pages(picker.size(), ScenarioEditorPanelsUtil.pickerRows) - 1);
        ScenarioEditorPanelsUtil.renderEditor(
                guiGraphics,
                bottomY,
                localMouseX,
                localMouseY,
                activeSection == Section.STATIONS,
                editingId == null,
                ScenarioEditorPanelsUtil.page(selected, selectedPage, ScenarioEditorPanelsUtil.currentSelectedRows(activeSection == Section.STATIONS)).stream().map(ScenarioPlatformMarkerClient::platformLabel).toList(),
                selectedPage,
                ScenarioEditorPanelsUtil.pages(selected.size(), ScenarioEditorPanelsUtil.currentSelectedRows(activeSection == Section.STATIONS)),
                ScenarioEditorPanelsUtil.page(picker, pickerPage, ScenarioEditorPanelsUtil.pickerRows).stream().map(ScenarioPlatformMarkerClient::platformLabel).toList(),
                pickerPage,
                ScenarioEditorPanelsUtil.pages(picker.size(), ScenarioEditorPanelsUtil.pickerRows)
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
    }

    public static boolean mouseClicked(int mouseX, int mouseY, int button) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = ScenarioEditorPanelsUtil.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        int left = ScenarioEditorPanelsUtil.layoutLeft(client.getWindow().getGuiScaledWidth(), scale);
        int top = ScenarioEditorPanelsUtil.layoutTop(client.getWindow().getGuiScaledHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        int bottomY = ScenarioEditorPanelsUtil.topHeight + ScenarioEditorPanelsUtil.contentGapY;

        if (hitVisibleBox(mouseX, mouseY, browseSearchBox) || hitVisibleBox(mouseX, mouseY, nameBox) || hitVisibleBox(mouseX, mouseY, pickerSearchBox)
                || hitVisibleBox(mouseX, mouseY, trainServiceTypeBox) || hitVisibleBox(mouseX, mouseY, trainServiceNameBox)
                || hitVisibleBox(mouseX, mouseY, trainServiceBackgroundColorBox) || hitVisibleBox(mouseX, mouseY, trainServiceTextColorBox)) {
            return false;
        }

        if (clickTabs(localMouseX, localMouseY, 0, 0)) {
            return true;
        }

        if (activeTab == Tab.MARKERS) {
            if (clickMarkers(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }

            return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanelsUtil.mapHeight);
        }

        if (activeSection == Section.HOME) {
            if (clickHome(localMouseX, localMouseY, 0, bottomY)) {
                return true;
            }

            return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanelsUtil.mapHeight);
        }

        if (activeSection == Section.TRAINS) {
            if (ScenarioEditorClient.selectedTrainConsistId() == null) {
                if (clickTrains(localMouseX, localMouseY, 0, bottomY)) {
                    return true;
                }

                return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanelsUtil.mapHeight);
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

        return ScenarioEditorMapRenderer.mouseClicked(localMouseX, localMouseY, button, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanelsUtil.mapHeight);
    }

    public static boolean mouseDragged(int mouseX, int mouseY, int button, double dragX, double dragY) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        float scale = ScenarioEditorPanelsUtil.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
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

        float scale = ScenarioEditorPanelsUtil.layoutScale(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
        int left = ScenarioEditorPanelsUtil.layoutLeft(client.getWindow().getGuiScaledWidth(), scale);
        int top = ScenarioEditorPanelsUtil.layoutTop(client.getWindow().getGuiScaledHeight(), scale);
        int localMouseX = Math.round((mouseX - left) / scale);
        int localMouseY = Math.round((mouseY - top) / scale);
        int bottomY = ScenarioEditorPanelsUtil.topHeight + ScenarioEditorPanelsUtil.contentGapY;
        return ScenarioEditorMapRenderer.mouseScrolled(localMouseX, localMouseY, scrollY, currentMapX(), currentMapY(bottomY), currentMapWidth(), ScenarioEditorPanelsUtil.mapHeight);
    }

    public static boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && activeMode == Mode.EDIT) {
            exitEditor();
            return true;
        }

        return false;
    }

    private static EditBox createBox(ScenarioEditorScreen screen, Font font, int maxLength, Consumer<String> responder) {
        EditBox box = new EditBox(font, 0, 0, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.searchHeight, Component.empty());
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

        float scale = ScenarioEditorPanelsUtil.layoutScale(currentScreen.width, currentScreen.height);
        int left = ScenarioEditorPanelsUtil.layoutLeft(currentScreen.width, scale);
        int top = ScenarioEditorPanelsUtil.layoutTop(currentScreen.height, scale);
        int bottomY = top + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.topHeight + ScenarioEditorPanelsUtil.contentGapY, scale);

        boolean showBrowse = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeSection != Section.TRAINS && activeMode == Mode.BROWSE;
        boolean showName = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeSection != Section.TRAINS && activeMode == Mode.EDIT;
        boolean showPicker = activeTab == Tab.NETWORK && activeSection != Section.HOME && activeSection != Section.TRAINS && activeMode == Mode.EDIT;
        boolean showTrainFields = activeTab == Tab.NETWORK && activeSection == Section.TRAINS && ScenarioEditorClient.selectedTrainConsistId() != null;

        if (showBrowse) {
            show(browseSearchBox, left + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.padding, scale), bottomY + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.browseSearchY, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.sidebarWidth, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.searchHeight, scale), null);
        } else {
            hide(browseSearchBox);
        }

        if (showName) {
            show(nameBox, left + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.padding, scale), bottomY + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.editorNameFieldY, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.sidebarWidth, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.station_name" : "screen.jrm.scenario_editor.route_name").withStyle(ChatFormatting.GRAY));
        } else {
            hide(nameBox);
        }

        if (showPicker) {
            show(pickerSearchBox, left + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.padding + ScenarioEditorPanelsUtil.sidebarWidth + ScenarioEditorPanelsUtil.columnGap, scale), bottomY + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.pickerSearchY, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.sidebarWidth, scale), ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.searchHeight, scale), Component.translatable(activeSection == Section.STATIONS ? "screen.jrm.scenario_editor.find_platforms" : "screen.jrm.scenario_editor.find_all").withStyle(ChatFormatting.GRAY));
        } else {
            hide(pickerSearchBox);
        }

        if (showTrainFields) {
            int panelX = left + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.padding, scale);
            int panelY = bottomY + ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.padding, scale);
            int panelWidth = ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.screenWidth - ScenarioEditorPanelsUtil.padding * 2, scale);
            int columnsWidth = ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.sidebarWidth * 3 + 20, scale);
            int columnsX = panelX + (panelWidth - columnsWidth) / 2;
            int detailX = columnsX + ScenarioEditorPanelsUtil.scaled((ScenarioEditorPanelsUtil.sidebarWidth + 10) * 2, scale);
            int firstFieldY = panelY + ScenarioEditorPanelsUtil.scaled(48, scale);
            int secondFieldY = panelY + ScenarioEditorPanelsUtil.scaled(82, scale);
            int thirdFieldY = panelY + ScenarioEditorPanelsUtil.scaled(116, scale);
            int fourthFieldY = panelY + ScenarioEditorPanelsUtil.scaled(150, scale);
            int fieldWidth = ScenarioEditorPanelsUtil.scaled(ScenarioEditorPanelsUtil.sidebarWidth, scale);
            int fieldHeight = ScenarioEditorPanelsUtil.scaled(20, scale);
            show(trainServiceTypeBox, detailX, firstFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_type").withStyle(ChatFormatting.GRAY));
            show(trainServiceNameBox, detailX, secondFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_name").withStyle(ChatFormatting.GRAY));
            show(trainServiceBackgroundColorBox, detailX, thirdFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_background").withStyle(ChatFormatting.GRAY));
            show(trainServiceTextColorBox, detailX, fourthFieldY, fieldWidth, fieldHeight, Component.translatable("screen.jrm.scenario_editor.train_service_text_color").withStyle(ChatFormatting.GRAY));
        } else {
            hide(trainServiceTypeBox);
            hide(trainServiceNameBox);
            hide(trainServiceBackgroundColorBox);
            hide(trainServiceTextColorBox);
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
        int width = (ScenarioEditorPanelsUtil.screenWidth - ScenarioEditorPanelsUtil.tabInsetX * 2 - ScenarioEditorPanelsUtil.tabGap) / 2;
        int x = left + ScenarioEditorPanelsUtil.tabInsetX;
        int y = top + ScenarioEditorPanelsUtil.tabInsetY;
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, y, width, ScenarioEditorPanelsUtil.tabHeight)) {
            activeTab = Tab.NETWORK;
            focus(activeSection == Section.HOME || activeMode != Mode.EDIT ? browseSearchBox : nameBox);
            return true;
        }

        x += width + ScenarioEditorPanelsUtil.tabGap;
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, y, width, ScenarioEditorPanelsUtil.tabHeight)) {
            activeTab = Tab.MARKERS;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickHome(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanelsUtil.padding;
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonOneY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            activeSection = Section.STATIONS;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonTwoY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            activeSection = Section.ROUTES;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(browseSearchBox);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonThreeY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            activeSection = Section.TRAINS;
            activeMode = Mode.BROWSE;
            trainRoutePage = 0;
            trainAvailableRoutePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickTrains(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanelsUtil.padding;
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.browseBackY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            activeSection = Section.HOME;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickTrainEditor(int mouseX, int mouseY, int left, int top) {
        int panelX = left + ScenarioEditorPanelsUtil.padding;
        int panelY = top + ScenarioEditorPanelsUtil.padding;
        int panelWidth = ScenarioEditorPanelsUtil.screenWidth - ScenarioEditorPanelsUtil.padding * 2;
        int columnsWidth = ScenarioEditorPanelsUtil.sidebarWidth * 3 + 20;
        int columnsX = panelX + (panelWidth - columnsWidth) / 2;
        int leftX = columnsX;
        int rightX = leftX + ScenarioEditorPanelsUtil.sidebarWidth + 10;
        int controlsY = panelY + 18;
        int listStartY = panelY + 66;
        int pagerY = panelY + 153;
        int buttonY = panelY + ScenarioEditorPanelsUtil.mapHeight - ScenarioEditorPanelsUtil.actionButtonHeight - 12;
        int buttonGap = 10;
        int buttonsWidth = ScenarioEditorPanelsUtil.sidebarWidth * 3 + buttonGap * 2;
        int startButtonX = panelX + (panelWidth - buttonsWidth) / 2;
        int saveButtonX = startButtonX + ScenarioEditorPanelsUtil.sidebarWidth + buttonGap;
        int backButtonX = saveButtonX + ScenarioEditorPanelsUtil.sidebarWidth + buttonGap;

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, leftX, controlsY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorClient.toggleSelectedTrainDriver();
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, rightX, controlsY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorClient.toggleSelectedTrainLoopRoute();
            return true;
        }

        List<ScenarioEditorPanelsUtil.TrainRouteOption> selectedRoutes = ScenarioEditorPanelsUtil.page(ScenarioEditorPanelsUtil.selectedTrainRouteOptions(), trainRoutePage, 5);
        int routeStartIndex = Math.clamp(trainRoutePage, 0, ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.selectedTrainRouteOptions().size(), 5) - 1) * 5;
        for (int routeIndex = 0; routeIndex < selectedRoutes.size(); routeIndex++) {
            int y = listStartY + routeIndex * ScenarioEditorPanelsUtil.rowHeight;
            if (!ScenarioEditorPanelsUtil.hover(mouseX, mouseY, leftX, y, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.rowHeight)) {
                continue;
            }

            int actualIndex = routeStartIndex + routeIndex;
            ScenarioEditorClient.setSelectedTrainRouteIndex(actualIndex);
            if (mouseX >= leftX + ScenarioEditorPanelsUtil.sidebarWidth - 36 && mouseX < leftX + ScenarioEditorPanelsUtil.sidebarWidth - 26) {
                ScenarioEditorClient.moveSelectedTrainRouteStopUp();
            } else if (mouseX >= leftX + ScenarioEditorPanelsUtil.sidebarWidth - 26 && mouseX < leftX + ScenarioEditorPanelsUtil.sidebarWidth - 16) {
                ScenarioEditorClient.moveSelectedTrainRouteStopDown();
            } else if (mouseX >= leftX + ScenarioEditorPanelsUtil.sidebarWidth - 14) {
                ScenarioEditorClient.removeSelectedTrainRouteStop();
            }

            trainRoutePage = Math.clamp(ScenarioEditorClient.selectedTrainRouteIndex() / 5, 0, ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.selectedTrainRouteOptions().size(), 5) - 1);
            return true;
        }

        if (clickTrainPager(mouseX, mouseY, leftX, pagerY, TrainPagerTarget.ROUTE)) {
            return true;
        }

        List<ScenarioEditorPanelsUtil.TrainRouteOption> availableRoutes = ScenarioEditorPanelsUtil.page(ScenarioEditorPanelsUtil.trainRouteOptions(), trainAvailableRoutePage, 5);
        for (int routeIndex = 0; routeIndex < availableRoutes.size(); routeIndex++) {
            int y = listStartY + routeIndex * ScenarioEditorPanelsUtil.rowHeight;
            if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, rightX, y, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.rowHeight)) {
                ScenarioEditorClient.addSelectedTrainRoute(availableRoutes.get(routeIndex).routeId());
                trainRoutePage = Math.clamp(ScenarioEditorClient.selectedTrainRouteIndex() / 5, 0, ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.selectedTrainRouteOptions().size(), 5) - 1);
                return true;
            }
        }

        if (clickTrainPager(mouseX, mouseY, rightX, pagerY, TrainPagerTarget.AVAILABLE_ROUTE)) {
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, startButtonX, buttonY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorClient.startSelectedTrainDriver();
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, saveButtonX, buttonY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorClient.saveSelectedTrain();
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, backButtonX, buttonY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorClient.clearSelectedTrain();
            trainRoutePage = 0;
            trainAvailableRoutePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickMarkers(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanelsUtil.padding;
        Minecraft client = Minecraft.getInstance();
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonOneY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.PLATFORM);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonTwoY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.SIDING);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonThreeY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.PLATFORM_DOOR);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonFourY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerMode(client, MarkerType.LINK);
            focus(null);
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.homeButtonFiveY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.iconButtonHeight)) {
            ScenarioEditorClient.startMarkerManageMode(client);
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickBrowse(int mouseX, int mouseY, int left, int top) {
        int x = left + ScenarioEditorPanelsUtil.padding;
        List<ScenarioEditorPanelsUtil.BrowseEntry> entries = ScenarioEditorPanelsUtil.page(ScenarioEditorPanelsUtil.browseEntries(activeSection == Section.STATIONS, browseSearch), browsePage, ScenarioEditorPanelsUtil.browseRows);
        for (int i = 0; i < entries.size(); i++) {
            int y = top + ScenarioEditorPanelsUtil.browseListY + i * ScenarioEditorPanelsUtil.rowHeight;
            if (!ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, y, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.rowHeight)) {
                continue;
            }

            if (mouseX >= x + ScenarioEditorPanelsUtil.sidebarWidth - 14) {
                ScenarioEditorPanelsUtil.sendDelete(activeSection == Section.STATIONS, entries.get(i).id());
            } else {
                edit(entries.get(i).id());
            }

            return true;
        }

        if (clickPager(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.browsePagerY, PagerTarget.BROWSE)) {
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.browseAddY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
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

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, top + ScenarioEditorPanelsUtil.browseBackY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            activeSection = Section.HOME;
            activeMode = Mode.BROWSE;
            browsePage = 0;
            focus(null);
            return true;
        }

        return false;
    }

    private static boolean clickEditor(int mouseX, int mouseY, int left, int top) {
        int primaryX = left + ScenarioEditorPanelsUtil.padding;
        int secondaryX = primaryX + ScenarioEditorPanelsUtil.sidebarWidth + ScenarioEditorPanelsUtil.columnGap;

        List<PlatformOption> selected = ScenarioEditorPanelsUtil.page(ScenarioEditorPanelsUtil.filteredSelected(editingPlatformIds), selectedPage, ScenarioEditorPanelsUtil.currentSelectedRows(activeSection == Section.STATIONS));
        for (int i = 0; i < selected.size(); i++) {
            int y = top + ScenarioEditorPanelsUtil.editorSelectedListY + i * ScenarioEditorPanelsUtil.rowHeight;
            if (!ScenarioEditorPanelsUtil.hover(mouseX, mouseY, primaryX, y, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.rowHeight)) {
                continue;
            }

            if (activeSection == Section.ROUTES && mouseX >= primaryX + ScenarioEditorPanelsUtil.sidebarWidth - 36 && mouseX < primaryX + ScenarioEditorPanelsUtil.sidebarWidth - 26) {
                ScenarioEditorPanelsUtil.moveMarker(editingPlatformIds, selected.get(i).markerId(), -1);
            } else if (activeSection == Section.ROUTES && mouseX >= primaryX + ScenarioEditorPanelsUtil.sidebarWidth - 26 && mouseX < primaryX + ScenarioEditorPanelsUtil.sidebarWidth - 16) {
                ScenarioEditorPanelsUtil.moveMarker(editingPlatformIds, selected.get(i).markerId(), 1);
            } else {
                ScenarioEditorPanelsUtil.removeMarker(activeSection == Section.STATIONS, editingPlatformIds, selected.get(i).markerId());
            }

            return true;
        }

        if (clickPager(mouseX, mouseY, primaryX, top + ScenarioEditorPanelsUtil.editorSelectedPagerY, PagerTarget.SELECTED)) {
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, primaryX, top + ScenarioEditorPanelsUtil.editorSaveY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            ScenarioEditorPanelsUtil.sendSave(activeSection == Section.STATIONS, editingId, editName, editingPlatformIds);
            exitEditor();
            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, primaryX, top + ScenarioEditorPanelsUtil.editorBackY, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.actionButtonHeight)) {
            exitEditor();
            return true;
        }

        List<PlatformOption> picker = ScenarioEditorPanelsUtil.page(ScenarioEditorPanelsUtil.filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch), pickerPage, ScenarioEditorPanelsUtil.pickerRows);
        for (int i = 0; i < picker.size(); i++) {
            int y = top + ScenarioEditorPanelsUtil.pickerListY + i * ScenarioEditorPanelsUtil.rowHeight;
            if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, secondaryX, y, ScenarioEditorPanelsUtil.sidebarWidth, ScenarioEditorPanelsUtil.rowHeight)) {
                ScenarioEditorPanelsUtil.addMarker(activeSection == Section.STATIONS, editingPlatformIds, picker.get(i).markerId());
                return true;
            }
        }

        return clickPager(mouseX, mouseY, secondaryX, top + ScenarioEditorPanelsUtil.pickerPagerY, PagerTarget.PICKER);
    }

    private static boolean clickPager(int mouseX, int mouseY, int x, int y, PagerTarget pagerTarget) {
        int count = switch (pagerTarget) {
            case BROWSE -> ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.browseEntries(activeSection == Section.STATIONS, browseSearch).size(), ScenarioEditorPanelsUtil.browseRows);
            case SELECTED -> ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.filteredSelected(editingPlatformIds).size(), ScenarioEditorPanelsUtil.currentSelectedRows(activeSection == Section.STATIONS));
            case PICKER -> ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.filteredPicker(activeSection == Section.STATIONS, editingPlatformIds, pickerSearch).size(), ScenarioEditorPanelsUtil.pickerRows);
        };
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, y, ScenarioEditorPanelsUtil.pagerButtonWidth, ScenarioEditorPanelsUtil.pagerButtonHeight)) {
            switch (pagerTarget) {
                case BROWSE -> browsePage = Math.max(0, browsePage - 1);
                case SELECTED -> selectedPage = Math.max(0, selectedPage - 1);
                case PICKER -> pickerPage = Math.max(0, pickerPage - 1);
            }

            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x + ScenarioEditorPanelsUtil.sidebarWidth - ScenarioEditorPanelsUtil.pagerButtonWidth, y, ScenarioEditorPanelsUtil.pagerButtonWidth, ScenarioEditorPanelsUtil.pagerButtonHeight)) {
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
            case ROUTE -> ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.selectedTrainRouteOptions().size(), 5);
            case AVAILABLE_ROUTE -> ScenarioEditorPanelsUtil.pages(ScenarioEditorPanelsUtil.trainRouteOptions().size(), 5);
        };
        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x, y, ScenarioEditorPanelsUtil.pagerButtonWidth, ScenarioEditorPanelsUtil.pagerButtonHeight)) {
            switch (pagerTarget) {
                case ROUTE -> trainRoutePage = Math.max(0, trainRoutePage - 1);
                case AVAILABLE_ROUTE -> trainAvailableRoutePage = Math.max(0, trainAvailableRoutePage - 1);
            }

            return true;
        }

        if (ScenarioEditorPanelsUtil.hover(mouseX, mouseY, x + ScenarioEditorPanelsUtil.sidebarWidth - ScenarioEditorPanelsUtil.pagerButtonWidth, y, ScenarioEditorPanelsUtil.pagerButtonWidth, ScenarioEditorPanelsUtil.pagerButtonHeight)) {
            switch (pagerTarget) {
                case ROUTE -> trainRoutePage = Math.min(count - 1, trainRoutePage + 1);
                case AVAILABLE_ROUTE -> trainAvailableRoutePage = Math.min(count - 1, trainAvailableRoutePage + 1);
            }

            return true;
        }

        return false;
    }

    private static void edit(UUID id) {
        editingId = id;
        editingPlatformIds.clear();
        ScenarioEditorPanelsUtil.Draft draft = ScenarioEditorPanelsUtil.loadDraft(activeSection == Section.STATIONS, id);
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

    private static void syncTrainEditorState() {
        UUID selectedTrainConsistId = ScenarioEditorClient.selectedTrainConsistId();
        if (selectedTrainConsistId == null) {
            trainEditorConsistId = null;
            return;
        }

        if (selectedTrainConsistId.equals(trainEditorConsistId)) {
            return;
        }

        trainEditorConsistId = selectedTrainConsistId;
        trainServiceType = ScenarioEditorClient.selectedTrainServiceType();
        trainServiceName = ScenarioEditorClient.selectedTrainServiceName();
        trainServiceBackgroundColor = formatHexColor(ScenarioEditorClient.selectedTrainServiceBackgroundColor());
        trainServiceTextColor = formatHexColor(ScenarioEditorClient.selectedTrainServiceTextColor());
        if (trainServiceTypeBox != null) {
            trainServiceTypeBox.setValue(trainServiceType);
        }

        if (trainServiceNameBox != null) {
            trainServiceNameBox.setValue(trainServiceName);
        }

        if (trainServiceBackgroundColorBox != null) {
            trainServiceBackgroundColorBox.setValue(trainServiceBackgroundColor);
        }

        if (trainServiceTextColorBox != null) {
            trainServiceTextColorBox.setValue(trainServiceTextColor);
        }
    }

    private static void applyTrainColor(String value, boolean background) {
        Integer parsedColor = parseHexColor(value);
        if (parsedColor == null) {
            return;
        }

        if (background) {
            ScenarioEditorClient.setSelectedTrainServiceBackgroundColor(parsedColor);
            return;
        }

        ScenarioEditorClient.setSelectedTrainServiceTextColor(parsedColor);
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

    private static int currentMapX() {
        if (activeTab == Tab.NETWORK && activeSection != Section.HOME && activeMode == Mode.EDIT) {
            return ScenarioEditorPanelsUtil.padding + ScenarioEditorPanelsUtil.sidebarWidth + ScenarioEditorPanelsUtil.columnGap + ScenarioEditorPanelsUtil.sidebarWidth + ScenarioEditorPanelsUtil.columnGap;
        }

        return ScenarioEditorPanelsUtil.padding + ScenarioEditorPanelsUtil.sidebarWidth + ScenarioEditorPanelsUtil.columnGap;
    }

    private static int currentMapY(int top) {
        return top + ScenarioEditorPanelsUtil.padding;
    }

    private static int currentMapWidth() {
        return ScenarioEditorPanelsUtil.screenWidth - currentMapX() - ScenarioEditorPanelsUtil.padding;
    }

    private enum Tab {
        NETWORK,
        MARKERS
    }

    private enum Section {
        HOME,
        STATIONS,
        ROUTES,
        TRAINS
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

    private enum TrainPagerTarget {
        ROUTE,
        AVAILABLE_ROUTE
    }
}
