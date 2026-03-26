package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.network.SaveScenarioTrainRoutePayload;
import com.dooji.jrm.network.ScenarioTrainDriverLoopPayload;
import com.dooji.jrm.network.ScenarioTrainDriverStartPayload;
import com.dooji.jrm.network.ScenarioTrainDriverTogglePayload;
import com.dooji.jrm.network.ScenarioTrainSelectionModePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.MarkerType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ScenarioEditorClient {
    private static KeyMapping toggleKey;
    private static MarkerType activeMarkerType = MarkerType.PLATFORM;
    private static boolean markerMode;
    private static boolean markerManageMode;
    private static boolean trainSelectionMode;
    private static UUID selectedTrainConsistId;
    private static boolean selectedTrainDriverEnabled;
    private static boolean selectedTrainLoopRoute;
    private static final List<UUID> selectedTrainRoute = new ArrayList<>();
    private static int selectedTrainRouteIndex = -1;

    private ScenarioEditorClient() {
    }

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

        if (markerMode || markerManageMode || trainSelectionMode) {
            if (trainSelectionMode) {
                Services.PLATFORM.sendToServer(new ScenarioTrainSelectionModePayload(false));
            }

            markerMode = false;
            markerManageMode = false;
            trainSelectionMode = false;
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

    public static void startMarkerMode(Minecraft client, MarkerType markerType) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        activeMarkerType = markerType;
        markerMode = true;
        markerManageMode = false;
        trainSelectionMode = false;
        client.setScreen(null);
    }

    public static void startMarkerManageMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        markerMode = false;
        markerManageMode = true;
        trainSelectionMode = false;
        client.setScreen(null);
    }

    public static void startTrainSelectionMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        markerMode = false;
        markerManageMode = false;
        trainSelectionMode = true;
        Services.PLATFORM.sendToServer(new ScenarioTrainSelectionModePayload(true));
        client.setScreen(null);
    }

    public static boolean isTrainSelectionMode() {
        return trainSelectionMode;
    }

    public static boolean isMarkerMode() {
        return markerMode;
    }

    public static boolean isMarkerManageMode() {
        return markerManageMode;
    }

    public static MarkerType activeMarkerType() {
        return activeMarkerType;
    }

    public static UUID selectedTrainConsistId() {
        return selectedTrainConsistId;
    }

    public static void clearSelectedTrain() {
        selectedTrainConsistId = null;
        selectedTrainDriverEnabled = false;
        selectedTrainLoopRoute = false;
        selectedTrainRoute.clear();
        selectedTrainRouteIndex = -1;
    }

    public static boolean selectedTrainDriverEnabled() {
        return selectedTrainDriverEnabled;
    }

    public static boolean selectedTrainLoopRoute() {
        return selectedTrainLoopRoute;
    }

    public static List<UUID> selectedTrainRoute() {
        return List.copyOf(selectedTrainRoute);
    }

    public static int selectedTrainRouteIndex() {
        return selectedTrainRouteIndex;
    }

    public static void setSelectedTrainRouteIndex(int selectedIndex) {
        selectedTrainRouteIndex = Math.clamp(selectedIndex, -1, selectedTrainRoute.size() - 1);
    }

    public static void addSelectedTrainRoute(UUID routeId) {
        if (routeId == null) {
            return;
        }

        selectedTrainRoute.add(routeId);
        selectedTrainRouteIndex = selectedTrainRoute.size() - 1;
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

        UUID routeId = selectedTrainRoute.remove(selectedTrainRouteIndex);
        selectedTrainRouteIndex--;
        selectedTrainRoute.add(selectedTrainRouteIndex, routeId);
    }

    public static void moveSelectedTrainRouteStopDown() {
        if (selectedTrainRouteIndex < 0 || selectedTrainRouteIndex >= selectedTrainRoute.size() - 1) {
            return;
        }

        UUID routeId = selectedTrainRoute.remove(selectedTrainRouteIndex);
        selectedTrainRouteIndex++;
        selectedTrainRoute.add(selectedTrainRouteIndex, routeId);
    }

    public static void saveSelectedTrain() {
        if (selectedTrainConsistId == null) {
            return;
        }

        Services.PLATFORM.sendToServer(new SaveScenarioTrainRoutePayload(selectedTrainConsistId, List.copyOf(selectedTrainRoute)));
    }

    public static void toggleSelectedTrainDriver() {
        if (selectedTrainConsistId == null) {
            return;
        }

        saveSelectedTrain();
        selectedTrainDriverEnabled = !selectedTrainDriverEnabled;
        Services.PLATFORM.sendToServer(new ScenarioTrainDriverTogglePayload(selectedTrainConsistId, selectedTrainDriverEnabled));
    }

    public static void toggleSelectedTrainLoopRoute() {
        if (selectedTrainConsistId == null || !selectedTrainDriverEnabled) {
            return;
        }

        saveSelectedTrain();
        selectedTrainLoopRoute = !selectedTrainLoopRoute;
        Services.PLATFORM.sendToServer(new ScenarioTrainDriverLoopPayload(selectedTrainConsistId, selectedTrainLoopRoute));
    }

    public static void startSelectedTrainDriver() {
        if (selectedTrainConsistId == null || !selectedTrainDriverEnabled) {
            return;
        }

        saveSelectedTrain();
        Services.PLATFORM.sendToServer(new ScenarioTrainDriverStartPayload(selectedTrainConsistId));
    }

    public static void applySelectedTrain(UUID consistId, List<UUID> routeIds, boolean driverEnabled, boolean loopRoute) {
        Minecraft client = Minecraft.getInstance();
        selectedTrainConsistId = consistId;
        selectedTrainDriverEnabled = driverEnabled;
        selectedTrainLoopRoute = loopRoute;
        selectedTrainRoute.clear();
        selectedTrainRoute.addAll(routeIds);
        selectedTrainRouteIndex = routeIds.isEmpty() ? -1 : 0;
        trainSelectionMode = false;
        if (client.player != null && isHoldingScenarioEditor(client.player) && !(client.screen instanceof ScenarioEditorScreen)) {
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

            markerMode = false;
            markerManageMode = false;
            trainSelectionMode = false;
            if (client.screen instanceof ScenarioEditorScreen) {
                client.setScreen(null);
            }

            ScenarioNetworkClient.onClientTick(client);
            ScenarioMarkerClient.onClientTick(client);
            return;
        }

        ScenarioNetworkClient.onClientTick(client);
        ScenarioMarkerClient.onClientTick(client);

        if (!(client.screen instanceof ScenarioEditorScreen)) {
            return;
        }
    }

    public static boolean isHoldingScenarioEditor(Player player) {
        if (player == null) {
            return false;
        }

        ItemStack mainHandItem = player.getMainHandItem();
        ItemStack offhandItem = player.getOffhandItem();
        return mainHandItem.is(JRMItems.scenarioEditor) || offhandItem.is(JRMItems.scenarioEditor);
    }
}
