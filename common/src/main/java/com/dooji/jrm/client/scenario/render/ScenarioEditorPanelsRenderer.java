package com.dooji.jrm.client.scenario.render;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry.RouteStop;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class ScenarioEditorPanelsRenderer {
    private static final ResourceLocation panelTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/panel_test.png");
    private static final List<Panel> panels = new ArrayList<>();
    private static boolean initializedPanels = false;
    
    private static void initializePanels() {
        if (initializedPanels) {
            return;
        }

        Panel main = new Panel(Side.LEFT, 24, 126, 49);
        PanelTab mainTab = new PanelTab("screen.jrm.scenario_editor.tab.trains", () -> {});
        mainTab.buttons().add(new PanelButton(0, 65, () -> ScenarioEditorClient.startTrainSelectionMode(Minecraft.getInstance())));
        mainTab.buttons().add(new PanelButton(0, 94, () -> ScenarioEditorClient.openTrainRoutePanel(Minecraft.getInstance())));
        main.tabs().add(mainTab);

        PanelTab routeTab = new PanelTab("screen.jrm.scenario_editor.tab.tracks", () -> {});
        routeTab.buttons().add(new PanelButton(0, 123, () -> ScenarioEditorClient.startPlatformMarkerMode(Minecraft.getInstance())));
        routeTab.buttons().add(new PanelButton(29, 123, () -> ScenarioEditorClient.startPlatformMarkerManageMode(Minecraft.getInstance())));
        main.tabs().add(routeTab);

        panels.add(main);
        initializedPanels = true;
    }

    public static void renderHud(GuiGraphics guiGraphics, DeltaTracker tickCounter) {
        initializePanels();
        if (!isScenarioEditorHeld()) {
            return;
        }

        if (Minecraft.getInstance().screen instanceof ScenarioEditorScreen) {
            return;
        }

        render(guiGraphics, -1, -1, false);
    }

    public static void renderInteraction(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        initializePanels();
        if (!isScenarioEditorHeld()) {
            return;
        }

        render(guiGraphics, mouseX, mouseY, true);
    }

    public static boolean mouseClicked(int mouseX, int mouseY, int button) {
        initializePanels();
        if (!isScenarioEditorHeld()) {
            return false;
        }

        if (mouseClickedPlatformDropdown(mouseX, mouseY)) {
            return true;
        }

        if (mouseClickedTrainRoutePanel(mouseX, mouseY)) {
            return true;
        }

        Minecraft client = Minecraft.getInstance();
        int guiWidth = client.getWindow().getGuiScaledWidth();
        for (Panel panel : panels) {
            int expandedX = panel.side() == Side.LEFT ? 0 : guiWidth - panel.width();
            int collapsedX = panel.side() == Side.LEFT ? -(panel.width() - 14) : guiWidth - 14;
            int panelX = panel.expanded() ? expandedX : collapsedX;
            int panelY = panel.y();
            int panelWidth = panel.width();
            int panelHeight = panel.renderHeight();
            int tabCount = panel.tabs().size();
            int tabWidth = tabCount > 0 ? (panel.width() - 4 - (tabCount - 1) * 2) / tabCount : 0;

            for (int tabIndex = 0; tabIndex < panel.tabs().size(); tabIndex++) {
                int tabX = panelX + 2 + tabIndex * (tabWidth + 2);
                int tabY = panelY + 2;
                if (isHovering(mouseX, mouseY, tabX, tabY, tabWidth, 14)) {
                    panel.setActiveTab(tabIndex);
                    PanelTab tab = panel.tabs().get(tabIndex);
                    tab.onClick().run();
                    
                    return true;
                }
            }

            if (!isHovering(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)) {
                continue;
            }

            PanelTab activeTab = panel.activeTabObject();
            if (activeTab == null) {
                continue;
            }

            int buttonIndex = 0;
            int buttonRows = Math.max(1, (activeTab.buttons().size() + 3) / 4);
            for (int row = 0; row < buttonRows; row++) {
                for (int column = 0; column < 4; column++) {
                    if (buttonIndex >= activeTab.buttons().size()) {
                        break;
                    }

                    int buttonX = panelX + 2 + column * 31;
                    int buttonY = panelY + 18 + row * 31;
                    if (isHovering(mouseX, mouseY, buttonX, buttonY, 29, 29)) {
                        PanelButton panelButton = activeTab.buttons().get(buttonIndex);
                        panelButton.onClick().run();

                        return true;
                    }

                    buttonIndex++;
                }
            }
        }

        return false;
    }

    private static void render(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean interactive) {
        if (ScenarioEditorClient.isTrainRoutePanelOpen()) {
            ScenarioEditorMapRenderer.render(guiGraphics, mouseX, mouseY, interactive);
        }

        Minecraft client = Minecraft.getInstance();
        long currentTick = client.player.tickCount;
        for (Panel panel : panels) {
            int panelHeight = panel.renderHeight();
            int expandedX = panel.side() == Side.LEFT ? 0 : guiGraphics.guiWidth() - panel.width();
            int collapsedX = panel.side() == Side.LEFT ? -(panel.width() - 14) : guiGraphics.guiWidth() - 14;
            int currentX = panel.expanded() ? expandedX : collapsedX;
            int hoverX = panel.side() == Side.LEFT ? 0 : currentX;
            int hoverWidth = panel.side() == Side.LEFT ? currentX + panel.width() : guiGraphics.guiWidth() - currentX;
            boolean isHoveringPanel = interactive && isHovering(mouseX, mouseY, hoverX, panel.y(), hoverWidth, panelHeight);

            if (isHoveringPanel) {
                panel.setExpanded(true);
                panel.setLastHoverTick(currentTick);
            } else if (panel.expanded() && currentTick - panel.lastHoverTick() >= 6L) {
                panel.setExpanded(false);
            }

            int x = panel.expanded() ? expandedX : collapsedX;
            drawNineSlice(guiGraphics, x, panel.y(), panel.width(), panelHeight, 0, 0, 127, 49);
            int tabCount = panel.tabs().size();
            int tabWidth = tabCount > 0 ? (panel.width() - 4 - (tabCount - 1) * 2) / tabCount : 0;

            for (int tabIndex = 0; tabIndex < panel.tabs().size(); tabIndex++) {
                PanelTab tab = panel.tabs().get(tabIndex);
                int tabX = x + 2 + tabIndex * (tabWidth + 2);
                int tabY = panel.y() + 2;

                drawNineSlice(guiGraphics, tabX, tabY, tabWidth, 14, 0, 50, 88, 14);
                int textColor = tabIndex == panel.activeTab() ? 0xFFFFFFFF : 0xFFAAAAAA;
                guiGraphics.drawCenteredString(client.font, Component.translatable(tab.text()), tabX + tabWidth / 2, tabY + 3, textColor);
            }

            PanelTab activeTab = panel.activeTabObject();
            if (activeTab == null) {
                continue;
            }

            int buttonIndex = 0;
            int buttonRows = Math.max(1, (activeTab.buttons().size() + 3) / 4);
            for (int row = 0; row < buttonRows; row++) {
                for (int column = 0; column < 4; column++) {
                    if (buttonIndex >= activeTab.buttons().size()) {
                        break;
                    }

                    PanelButton panelButton = activeTab.buttons().get(buttonIndex);
                    int buttonX = x + 2 + column * 31;
                    int buttonY = panel.y() + 18 + row * 31;

                    guiGraphics.blit(panelTexture, buttonX, buttonY, panelButton.u(), panelButton.v(), 29, 29, 320, 320);
                    buttonIndex++;
                }
            }
        }

        if (ScenarioEditorClient.isTrainRoutePanelOpen()) {
            renderTrainRoutePanel(guiGraphics);
        }

        if (ScenarioEditorClient.isTrainSelectionMode()) {
            renderWindow(guiGraphics, Component.translatable("screen.jrm.scenario_editor.train_select"), Component.translatable("screen.jrm.scenario_editor.train_select_hint"));
        }

        if (ScenarioEditorClient.isRoutePlatformDropdownOpen()) {
            renderPlatformDropdown(guiGraphics);
        }
    }

    private static void renderTrainRoutePanel(GuiGraphics guiGraphics) {
        Minecraft client = Minecraft.getInstance();
        int panelWidth = 126;
        int panelHeight = 210;
        int panelX = guiGraphics.guiWidth() - panelWidth;
        int panelY = guiGraphics.guiHeight() / 2 - panelHeight / 2;
        drawNineSlice(guiGraphics, panelX, panelY, panelWidth, panelHeight, 0, 0, 127, 49);

        int headerX = panelX + 2;
        int headerY = panelY + 2;
        int headerWidth = panelWidth - 4;
        drawNineSlice(guiGraphics, headerX, headerY, headerWidth, 14, 0, 50, 88, 14);

        UUID consistId = ScenarioEditorClient.selectedTrainConsistId();
        Component headerText = consistId == null ? Component.translatable("screen.jrm.scenario_editor.no_train_selected") : Component.literal(shortConsistId(consistId));
        guiGraphics.drawCenteredString(client.font, headerText, headerX + headerWidth / 2, headerY + 3, 0xFFFFFFFF);

        List<RouteStop> routeStops = ScenarioEditorClient.selectedTrainRoute();
        int listY = panelY + 22;
        for (int routeStopIndex = 0; routeStopIndex < routeStops.size(); routeStopIndex++) {
            int rowY = listY + routeStopIndex * 14;
            if (rowY > panelY + 132) {
                break;
            }

            RouteStop routeStop = routeStops.get(routeStopIndex);
            if (routeStopIndex == ScenarioEditorClient.selectedTrainRouteIndex()) {
                drawNineSlice(guiGraphics, panelX + 2, rowY - 1, panelWidth - 4, 14, 0, 50, 88, 14);
            }

            String checkbox = routeStop.enabled() ? "[x]" : "[ ]";
            guiGraphics.drawString(client.font, checkbox, panelX + 6, rowY + 2, 0xFFFFFFFF, false);
            String markerName = ScenarioPlatformMarkerClient.markerName(routeStop.platformMarkerId());
            Component markerText = markerName.isEmpty() ? Component.translatable("screen.jrm.scenario_editor.platform_unknown") : Component.literal(markerName);
            guiGraphics.drawString(client.font, markerText, panelX + 28, rowY + 2, 0xFFFFFFFF, false);
        }

        renderTrainRouteButton(guiGraphics, panelX + 4, panelY + 170, 36, 16, Component.translatable("screen.jrm.scenario_editor.add"));
        renderTrainRouteButton(guiGraphics, panelX + 45, panelY + 170, 36, 16, Component.translatable("screen.jrm.scenario_editor.delete"));
        renderTrainRouteButton(guiGraphics, panelX + 86, panelY + 170, 36, 16, Component.translatable("screen.jrm.scenario_editor.edit"));
        renderTrainRouteButton(guiGraphics, panelX + 4, panelY + 190, 36, 16, Component.literal("\u2191"));
        renderTrainRouteButton(guiGraphics, panelX + 45, panelY + 190, 36, 16, Component.literal("\u2193"));
        renderTrainRouteButton(guiGraphics, panelX + 86, panelY + 190, 36, 16, Component.translatable("screen.jrm.scenario_editor.save"));
    }

    private static void renderTrainRouteButton(GuiGraphics guiGraphics, int x, int y, int width, int height, Component text) {
        drawNineSlice(guiGraphics, x, y, width, height, 0, 50, 88, 14);
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, text, x + width / 2, y + 4, 0xFFFFFFFF);
    }

    private static boolean mouseClickedTrainRoutePanel(int mouseX, int mouseY) {
        if (!ScenarioEditorClient.isTrainRoutePanelOpen()) {
            return false;
        }

        int panelWidth = 126;
        int panelHeight = 210;
        int panelX = Minecraft.getInstance().getWindow().getGuiScaledWidth() - panelWidth;
        int panelY = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2 - panelHeight / 2;
        if (!isHovering(mouseX, mouseY, panelX, panelY, panelWidth, panelHeight)) {
            return false;
        }

        List<RouteStop> routeStops = ScenarioEditorClient.selectedTrainRoute();
        int listY = panelY + 22;
        for (int routeStopIndex = 0; routeStopIndex < routeStops.size(); routeStopIndex++) {
            int rowY = listY + routeStopIndex * 14;
            if (rowY > panelY + 132) {
                break;
            }

            if (!isHovering(mouseX, mouseY, panelX + 2, rowY - 1, panelWidth - 4, 14)) {
                continue;
            }

            ScenarioEditorClient.setSelectedTrainRouteIndex(routeStopIndex);
            if (isHovering(mouseX, mouseY, panelX + 6, rowY + 1, 18, 12)) {
                ScenarioEditorClient.toggleSelectedTrainRouteStop();
            }

            return true;
        }

        Minecraft client = Minecraft.getInstance();
        if (isHovering(mouseX, mouseY, panelX + 4, panelY + 170, 36, 16)) {
            ScenarioEditorClient.openRoutePlatformDropdown(client, -1);
            return true;
        }

        if (isHovering(mouseX, mouseY, panelX + 45, panelY + 170, 36, 16)) {
            ScenarioEditorClient.removeSelectedTrainRouteStop();
            return true;
        }

        if (isHovering(mouseX, mouseY, panelX + 86, panelY + 170, 36, 16)) {
            ScenarioEditorClient.openRoutePlatformDropdown(client, ScenarioEditorClient.selectedTrainRouteIndex());
            return true;
        }

        if (isHovering(mouseX, mouseY, panelX + 4, panelY + 190, 36, 16)) {
            ScenarioEditorClient.moveSelectedTrainRouteStopUp();
            return true;
        }

        if (isHovering(mouseX, mouseY, panelX + 45, panelY + 190, 36, 16)) {
            ScenarioEditorClient.moveSelectedTrainRouteStopDown();
            return true;
        }

        if (isHovering(mouseX, mouseY, panelX + 86, panelY + 190, 36, 16)) {
            ScenarioEditorClient.saveSelectedTrainRoute();
            return true;
        }

        return true;
    }

    private static void renderPlatformDropdown(GuiGraphics guiGraphics) {
        List<PlatformOption> platformOptions = ScenarioPlatformMarkerClient.platformOptions();
        int windowWidth = 170;
        int rowHeight = 14;
        int windowHeight = 20 + Math.max(1, platformOptions.size()) * rowHeight + 2;
        int windowX = guiGraphics.guiWidth() / 2 - windowWidth / 2;
        int windowY = guiGraphics.guiHeight() / 2 - windowHeight / 2;
        drawNineSlice(guiGraphics, windowX, windowY, windowWidth, windowHeight, 0, 0, 127, 49);
        drawNineSlice(guiGraphics, windowX + 2, windowY + 2, windowWidth - 4, 14, 0, 50, 88, 14);
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, Component.translatable("screen.jrm.scenario_editor.platform_pick"), windowX + windowWidth / 2, windowY + 5, 0xFFFFFFFF);

        if (platformOptions.isEmpty()) {
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, Component.translatable("screen.jrm.scenario_editor.platform_pick_none"), windowX + windowWidth / 2, windowY + 25, 0xFFFFFFFF);
            return;
        }

        for (int optionIndex = 0; optionIndex < platformOptions.size(); optionIndex++) {
            PlatformOption platformOption = platformOptions.get(optionIndex);
            int rowY = windowY + 20 + optionIndex * rowHeight;
            drawNineSlice(guiGraphics, windowX + 2, rowY, windowWidth - 4, 14, 0, 50, 88, 14);
            guiGraphics.drawCenteredString(Minecraft.getInstance().font, Component.literal(platformOption.displayName()), windowX + windowWidth / 2, rowY + 3, 0xFFFFFFFF);
        }
    }

    private static boolean mouseClickedPlatformDropdown(int mouseX, int mouseY) {
        if (!ScenarioEditorClient.isRoutePlatformDropdownOpen()) {
            return false;
        }

        List<PlatformOption> platformOptions = ScenarioPlatformMarkerClient.platformOptions();
        int windowWidth = 170;
        int rowHeight = 14;
        int windowHeight = 20 + Math.max(1, platformOptions.size()) * rowHeight + 2;
        int windowX = Minecraft.getInstance().getWindow().getGuiScaledWidth() / 2 - windowWidth / 2;
        int windowY = Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2 - windowHeight / 2;
        if (!isHovering(mouseX, mouseY, windowX, windowY, windowWidth, windowHeight)) {
            return false;
        }

        for (int optionIndex = 0; optionIndex < platformOptions.size(); optionIndex++) {
            int rowY = windowY + 20 + optionIndex * rowHeight;
            if (!isHovering(mouseX, mouseY, windowX + 2, rowY, windowWidth - 4, 14)) {
                continue;
            }

            ScenarioEditorClient.selectRoutePlatform(Minecraft.getInstance(), platformOptions.get(optionIndex).markerId());
            return true;
        }

        return true;
    }

    private static void renderWindow(GuiGraphics guiGraphics, Component title, Component value) {
        int windowWidth = 170;
        int windowHeight = 56;
        int windowX = guiGraphics.guiWidth() - windowWidth - 6;
        int windowY = 6;
        drawNineSlice(guiGraphics, windowX, windowY, windowWidth, windowHeight, 0, 0, 127, 49);
        drawNineSlice(guiGraphics, windowX + 2, windowY + 2, windowWidth - 4, 14, 0, 50, 88, 14);
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, title, windowX + windowWidth / 2, windowY + 5, 0xFFFFFFFF);
        guiGraphics.drawCenteredString(Minecraft.getInstance().font, value, windowX + windowWidth / 2, windowY + 29, 0xFFFFFFFF);
    }

    private static String shortConsistId(UUID consistId) {
        String text = consistId.toString();
        String shortened = Minecraft.getInstance().font.plainSubstrByWidth(text, 110 - Minecraft.getInstance().font.width("..."));
        if (shortened.length() >= text.length()) {
            return text;
        }

        return shortened + "...";
    }

    private static boolean isHovering(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void drawNineSlice(GuiGraphics guiGraphics, int x, int y, int width, int height, int sourceX, int sourceY, int sourceWidth, int sourceHeight) {
        int corner = 2;
        int innerWidth = Math.max(0, width - corner * 2);
        int innerHeight = Math.max(0, height - corner * 2);
        int sourceInnerWidth = Math.max(0, sourceWidth - corner * 2);
        int sourceInnerHeight = Math.max(0, sourceHeight - corner * 2);

        guiGraphics.blit(panelTexture, x, y, sourceX, sourceY, corner, corner, 320, 320);
        guiGraphics.blit(panelTexture, x + width - corner, y, sourceX + sourceWidth - corner, sourceY, corner, corner, 320, 320);
        guiGraphics.blit(panelTexture, x, y + height - corner, sourceX, sourceY + sourceHeight - corner, corner, corner, 320, 320);
        guiGraphics.blit(panelTexture, x + width - corner, y + height - corner, sourceX + sourceWidth - corner, sourceY + sourceHeight - corner, corner, corner, 320, 320);

        if (innerWidth > 0) {
            guiGraphics.blit(panelTexture, x + corner, y, innerWidth, corner, sourceX + corner, sourceY, sourceInnerWidth, corner, 320, 320);
            guiGraphics.blit(panelTexture, x + corner, y + height - corner, innerWidth, corner, sourceX + corner, sourceY + sourceHeight - corner, sourceInnerWidth, corner, 320, 320);
        }

        if (innerHeight > 0) {
            guiGraphics.blit(panelTexture, x, y + corner, corner, innerHeight, sourceX, sourceY + corner, corner, sourceInnerHeight, 320, 320);
            guiGraphics.blit(panelTexture, x + width - corner, y + corner, corner, innerHeight, sourceX + sourceWidth - corner, sourceY + corner, corner, sourceInnerHeight, 320, 320);
        }

        if (innerWidth > 0 && innerHeight > 0) {
            guiGraphics.blit(panelTexture, x + corner, y + corner, innerWidth, innerHeight, sourceX + corner, sourceY + corner, sourceInnerWidth, sourceInnerHeight, 320, 320);
        }
    }

    private static boolean isScenarioEditorHeld() {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null) {
            return false;
        }

        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(JRMItems.scenarioEditor)) {
            return true;
        }

        ItemStack offHand = player.getOffhandItem();
        return offHand.is(JRMItems.scenarioEditor);
    }

    public enum Side {
        LEFT,
        RIGHT
    }

    public static final class Panel {
        private final Side side;
        private final int y;
        private final int width;
        private final int height;
        private final List<PanelTab> tabs = new ArrayList<>();
        private int activeTab;
        private boolean expanded;
        private long lastHoverTick;

        public Panel(Side side, int y, int width, int height) {
            this.side = side;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public Side side() {
            return side;
        }

        public int y() {
            return y;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public List<PanelTab> tabs() {
            return tabs;
        }

        public int activeTab() {
            return activeTab;
        }

        public void setActiveTab(int activeTab) {
            if (tabs.isEmpty()) {
                this.activeTab = 0;
                return;
            }

            this.activeTab = Math.clamp(activeTab, 0, tabs.size() - 1);
        }

        public PanelTab activeTabObject() {
            if (tabs.isEmpty()) {
                return null;
            }

            int index = Math.clamp(activeTab, 0, tabs.size() - 1);
            return tabs.get(index);
        }

        public int renderHeight() {
            PanelTab active = activeTabObject();
            if (active == null) {
                return height;
            }

            int rows = Math.max(1, (active.buttons().size() + 3) / 4);
            return height + Math.max(0, rows - 1) * 30;
        }

        public boolean expanded() {
            return expanded;
        }

        public void setExpanded(boolean expanded) {
            this.expanded = expanded;
        }

        public long lastHoverTick() {
            return lastHoverTick;
        }

        public void setLastHoverTick(long lastHoverTick) {
            this.lastHoverTick = lastHoverTick;
        }
    }

    public static final class PanelTab {
        private final String text;
        private final Runnable onClick;
        private final List<PanelButton> buttons = new ArrayList<>();

        public PanelTab(String text, Runnable onClick) {
            this.text = text;
            this.onClick = onClick;
        }

        public String text() {
            return text;
        }

        public Runnable onClick() {
            return onClick;
        }

        public List<PanelButton> buttons() {
            return buttons;
        }
    }

    public static final class PanelButton {
        private final int u;
        private final int v;
        private final Runnable onClick;

        public PanelButton(int u, int v, Runnable onClick) {
            this.u = u;
            this.v = v;
            this.onClick = onClick;
        }

        public int u() {
            return u;
        }

        public int v() {
            return v;
        }

        public Runnable onClick() {
            return onClick;
        }
    }
}
