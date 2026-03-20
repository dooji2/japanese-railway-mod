package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.network.ScenarioTrainRouteSavePayload;
import com.dooji.jrm.network.ScenarioTrainSelectionModePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry.RouteStop;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ScenarioEditorClient {
    private static KeyMapping toggleKey;
    private static boolean platformMarkerMode;
    private static boolean platformMarkerManageMode;
    private static boolean trainSelectionMode;
    private static boolean routePlatformDropdownOpen;
    private static boolean trainRoutePanelOpen;
    private static UUID selectedTrainConsistId;
    private static final List<RouteStop> selectedTrainRoute = new ArrayList<>();
    private static int selectedTrainRouteIndex = -1;
    private static int routePlatformEditIndex = -1;

    public static void setToggleKey(KeyMapping keyMapping) {
        toggleKey = keyMapping;
    }

    public static boolean isToggleKey(int keyCode, int scanCode) {
        return toggleKey != null && toggleKey.matches(keyCode, scanCode);
    }

    public static void toggle(Minecraft client) {
        if (client == null || client.player == null) {
            return;
        }

        if (platformMarkerMode || platformMarkerManageMode || trainSelectionMode || routePlatformDropdownOpen) {
            if (trainSelectionMode) {
                Services.PLATFORM.sendToServer(new ScenarioTrainSelectionModePayload(false));
            }

            platformMarkerMode = false;
            platformMarkerManageMode = false;
            trainSelectionMode = false;
            routePlatformDropdownOpen = false;
            routePlatformEditIndex = -1;
            if (isHoldingScenarioEditor(client.player)) {
                client.setScreen(new ScenarioEditorScreen());
            } else {
                client.setScreen(null);
            }

            return;
        }

        if (client.screen instanceof ScenarioEditorScreen) {
            client.setScreen(null);
            return;
        }

        if (!isHoldingScenarioEditor(client.player)) {
            return;
        }

        client.setScreen(new ScenarioEditorScreen());
    }

    public static void startPlatformMarkerMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        platformMarkerMode = true;
        platformMarkerManageMode = false;
        trainSelectionMode = false;
        routePlatformDropdownOpen = false;
        routePlatformEditIndex = -1;
        client.setScreen(null);
    }

    public static void startPlatformMarkerManageMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        platformMarkerMode = false;
        platformMarkerManageMode = true;
        trainSelectionMode = false;
        routePlatformDropdownOpen = false;
        routePlatformEditIndex = -1;
        client.setScreen(null);
    }

    public static void startTrainSelectionMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        platformMarkerMode = false;
        platformMarkerManageMode = false;
        trainSelectionMode = true;
        routePlatformDropdownOpen = false;
        routePlatformEditIndex = -1;
        Services.PLATFORM.sendToServer(new ScenarioTrainSelectionModePayload(true));
        client.setScreen(null);
    }

    public static void openTrainRoutePanel(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        trainRoutePanelOpen = true;
        if (client.screen == null && !trainSelectionMode && !routePlatformDropdownOpen && !platformMarkerMode && !platformMarkerManageMode) {
            client.setScreen(new ScenarioEditorScreen());
        }
    }

    public static boolean isTrainSelectionMode() {
        return trainSelectionMode;
    }

    public static boolean isRoutePlatformDropdownOpen() {
        return routePlatformDropdownOpen;
    }

    public static boolean isTrainRoutePanelOpen() {
        return trainRoutePanelOpen;
    }

    public static boolean isPlatformMarkerMode() {
        return platformMarkerMode;
    }

    public static boolean isPlatformMarkerManageMode() {
        return platformMarkerManageMode;
    }

    public static UUID selectedTrainConsistId() {
        return selectedTrainConsistId;
    }

    public static List<RouteStop> selectedTrainRoute() {
        return List.copyOf(selectedTrainRoute);
    }

    public static int selectedTrainRouteIndex() {
        return selectedTrainRouteIndex;
    }

    public static void setSelectedTrainRouteIndex(int selectedIndex) {
        selectedTrainRouteIndex = Math.clamp(selectedIndex, -1, selectedTrainRoute.size() - 1);
    }

    public static void toggleSelectedTrainRouteStop() {
        if (selectedTrainRouteIndex < 0 || selectedTrainRouteIndex >= selectedTrainRoute.size()) {
            return;
        }

        RouteStop routeStop = selectedTrainRoute.get(selectedTrainRouteIndex);
        selectedTrainRoute.set(selectedTrainRouteIndex, new RouteStop(routeStop.platformMarkerId(), !routeStop.enabled()));
    }

    public static void removeSelectedTrainRouteStop() {
        if (selectedTrainRouteIndex < 0 || selectedTrainRouteIndex >= selectedTrainRoute.size()) {
            return;
        }

        selectedTrainRoute.remove(selectedTrainRouteIndex);
        selectedTrainRouteIndex = Math.clamp(selectedTrainRouteIndex, -1, selectedTrainRoute.size() - 1);
    }

    public static void moveSelectedTrainRouteStopUp() {
        if (selectedTrainRouteIndex <= 0 || selectedTrainRouteIndex >= selectedTrainRoute.size()) {
            return;
        }

        RouteStop routeStop = selectedTrainRoute.remove(selectedTrainRouteIndex);
        selectedTrainRouteIndex--;
        selectedTrainRoute.add(selectedTrainRouteIndex, routeStop);
    }

    public static void moveSelectedTrainRouteStopDown() {
        if (selectedTrainRouteIndex < 0 || selectedTrainRouteIndex >= selectedTrainRoute.size() - 1) {
            return;
        }

        RouteStop routeStop = selectedTrainRoute.remove(selectedTrainRouteIndex);
        selectedTrainRouteIndex++;
        selectedTrainRoute.add(selectedTrainRouteIndex, routeStop);
    }

    public static void openRoutePlatformDropdown(Minecraft client, int editIndex) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player) || selectedTrainConsistId == null) {
            return;
        }

        routePlatformDropdownOpen = true;
        routePlatformEditIndex = editIndex;
        if (!(client.screen instanceof ScenarioEditorScreen)) {
            client.setScreen(new ScenarioEditorScreen());
        }
    }

    public static void selectRoutePlatform(Minecraft client, int platformMarkerId) {
        if (routePlatformEditIndex >= 0 && routePlatformEditIndex < selectedTrainRoute.size()) {
            RouteStop routeStop = selectedTrainRoute.get(routePlatformEditIndex);
            selectedTrainRoute.set(routePlatformEditIndex, new RouteStop(platformMarkerId, routeStop.enabled()));
            selectedTrainRouteIndex = routePlatformEditIndex;
        } else {
            selectedTrainRoute.add(new RouteStop(platformMarkerId, true));
            selectedTrainRouteIndex = selectedTrainRoute.size() - 1;
        }

        routePlatformDropdownOpen = false;
        routePlatformEditIndex = -1;
        if (client != null && client.player != null && isHoldingScenarioEditor(client.player)) {
            client.setScreen(new ScenarioEditorScreen());
        }
    }

    public static void saveSelectedTrainRoute() {
        if (selectedTrainConsistId == null) {
            return;
        }

        Services.PLATFORM.sendToServer(new ScenarioTrainRouteSavePayload(selectedTrainConsistId, List.copyOf(selectedTrainRoute)));
    }

    public static void applySelectedTrain(UUID consistId, List<RouteStop> routeStops) {
        Minecraft client = Minecraft.getInstance();
        selectedTrainConsistId = consistId;
        selectedTrainRoute.clear();
        selectedTrainRoute.addAll(routeStops);
        selectedTrainRouteIndex = routeStops.isEmpty() ? -1 : 0;
        trainSelectionMode = false;
        routePlatformDropdownOpen = false;
        routePlatformEditIndex = -1;
        trainRoutePanelOpen = true;
        if (client.player != null && isHoldingScenarioEditor(client.player)) {
            client.setScreen(new ScenarioEditorScreen());
        }
    }

    public static void onClientTick(Minecraft client) {
        if (client == null) {
            return;
        }

        if (client.player == null || !isHoldingScenarioEditor(client.player)) {
            if (trainSelectionMode) {
                Services.PLATFORM.sendToServer(new ScenarioTrainSelectionModePayload(false));
            }

            platformMarkerMode = false;
            platformMarkerManageMode = false;
            trainSelectionMode = false;
            routePlatformDropdownOpen = false;
            trainRoutePanelOpen = false;
            routePlatformEditIndex = -1;
            if (client.screen instanceof ScenarioEditorScreen) {
                client.setScreen(null);
            }
            
            ScenarioPlatformMarkerClient.onClientTick(client);
            return;
        }

        ScenarioPlatformMarkerClient.onClientTick(client);

        if (!(client.screen instanceof ScenarioEditorScreen)) {
            return;
        }
    }

    public static boolean isHoldingScenarioEditor(Player player) {
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.is(JRMItems.scenarioEditor)) {
            return true;
        }

        ItemStack offHand = player.getOffhandItem();
        return offHand.is(JRMItems.scenarioEditor);
    }
}
