package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.network.SaveScenarioTrainRoutePayload;
import com.dooji.jrm.network.ScenarioTrainDriverLoopPayload;
import com.dooji.jrm.network.ScenarioTrainDriverStartPayload;
import com.dooji.jrm.network.ScenarioTrainDriverTogglePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ScenarioEditorClient {
    private static KeyMapping toggleKey;
    private static MarkerType activeMarkerType = MarkerType.PLATFORM;
    private static ResourceLocation activeGantryModelId;
    private static boolean markerMode;
    private static boolean markerManageMode;
    private static UUID selectedTrainConsistId;
    private static boolean selectedTrainDriverEnabled;
    private static boolean selectedTrainLoopRoute;
    private static final List<ScenarioTrainRouteRegistry.TaskEntry> selectedTrainTasks = new ArrayList<>();
    private static int selectedTrainTaskIndex = -1;
    private static String selectedTrainServiceType = ScenarioTrainDriverRegistry.defaultServiceType();
    private static String selectedTrainServiceName = ScenarioTrainDriverRegistry.defaultServiceName();
    private static int selectedTrainServiceBackgroundColor = ScenarioTrainDriverRegistry.defaultServiceBackgroundColor();
    private static int selectedTrainServiceTextColor = ScenarioTrainDriverRegistry.defaultServiceTextColor();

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

        if (markerMode || markerManageMode) {
            markerMode = false;
            markerManageMode = false;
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
        client.setScreen(null);
    }

    public static void startMarkerManageMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        markerMode = false;
        markerManageMode = true;
        client.setScreen(null);
    }

    public static void startGantryMarkerMode(Minecraft client, ResourceLocation modelId) {
        if (modelId == null) {
            return;
        }

        activeGantryModelId = modelId;
        startMarkerMode(client, MarkerType.GANTRY);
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

    public static ResourceLocation activeGantryModelId() {
        return activeGantryModelId;
    }

    public static Component openHint() {
        Minecraft client = Minecraft.getInstance();
        if (toggleKey == null || client.screen != null || client.player == null || !isHoldingScenarioEditor(client.player) || markerMode || markerManageMode) {
            return null;
        }

        return Component.translatable("message.jrm.scenario_editor.open_hint", toggleKey.getTranslatedKeyMessage());
    }

    public static UUID selectedTrainConsistId() {
        return selectedTrainConsistId;
    }

    public static void clearSelectedTrain() {
        selectedTrainConsistId = null;
        selectedTrainDriverEnabled = false;
        selectedTrainLoopRoute = false;
        selectedTrainTasks.clear();
        selectedTrainTaskIndex = -1;
        selectedTrainServiceType = ScenarioTrainDriverRegistry.defaultServiceType();
        selectedTrainServiceName = ScenarioTrainDriverRegistry.defaultServiceName();
        selectedTrainServiceBackgroundColor = ScenarioTrainDriverRegistry.defaultServiceBackgroundColor();
        selectedTrainServiceTextColor = ScenarioTrainDriverRegistry.defaultServiceTextColor();
    }

    public static boolean selectedTrainDriverEnabled() {
        return selectedTrainDriverEnabled;
    }

    public static boolean selectedTrainLoopRoute() {
        return selectedTrainLoopRoute;
    }

    public static List<ScenarioTrainRouteRegistry.TaskEntry> selectedTrainTaskEntries() {
        return List.copyOf(selectedTrainTasks);
    }

    public static int selectedTrainTaskIndex() {
        return selectedTrainTaskIndex;
    }

    public static String selectedTrainServiceType() {
        return selectedTrainServiceType;
    }

    public static void setSelectedTrainServiceType(String serviceType) {
        selectedTrainServiceType = normalizeServiceText(serviceType, ScenarioTrainDriverRegistry.defaultServiceType());
    }

    public static String selectedTrainServiceName() {
        return selectedTrainServiceName;
    }

    public static void setSelectedTrainServiceName(String serviceName) {
        selectedTrainServiceName = normalizeServiceText(serviceName, ScenarioTrainDriverRegistry.defaultServiceName());
    }

    public static int selectedTrainServiceBackgroundColor() {
        return selectedTrainServiceBackgroundColor;
    }

    public static void setSelectedTrainServiceBackgroundColor(int serviceBackgroundColor) {
        selectedTrainServiceBackgroundColor = serviceBackgroundColor & 0xFFFFFF;
    }

    public static int selectedTrainServiceTextColor() {
        return selectedTrainServiceTextColor;
    }

    public static void setSelectedTrainServiceTextColor(int serviceTextColor) {
        selectedTrainServiceTextColor = serviceTextColor & 0xFFFFFF;
    }

    public static void setSelectedTrainTaskIndex(int selectedIndex) {
        selectedTrainTaskIndex = Math.clamp(selectedIndex, -1, selectedTrainTasks.size() - 1);
    }

    public static void addSelectedTrainTask(ScenarioTrainRouteRegistry.TaskEntry taskEntry) {
        if (taskEntry == null) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry normalizedTaskEntry = taskEntry.normalized();
        if (normalizedTaskEntry.isFixedTerminal()) {
            return;
        }

        ensureTerminalReturnTask();
        int insertIndex = Math.max(0, selectedTrainTasks.size() - 1);
        selectedTrainTasks.add(insertIndex, normalizedTaskEntry);
        selectedTrainTaskIndex = insertIndex;
    }

    public static void setSelectedTrainTaskTimeText(int taskIndex, String timeText) {
        if (taskIndex < 0 || taskIndex >= selectedTrainTasks.size()) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = selectedTrainTasks.get(taskIndex);
        if (!taskEntry.usesTimeField()) {
            return;
        }

        selectedTrainTasks.set(taskIndex, taskEntry.withTimeText(timeText));
    }

    public static void setSelectedTrainTaskDepot(int taskIndex, Integer sidingMarkerId) {
        if (taskIndex < 0 || taskIndex >= selectedTrainTasks.size()) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = selectedTrainTasks.get(taskIndex);
        if (!taskEntry.usesDepotAssignment()) {
            return;
        }

        selectedTrainTasks.set(taskIndex, taskEntry.withSidingMarkerId(sidingMarkerId));
    }

    public static void removeSelectedTrainTask() {
        if (selectedTrainTaskIndex < 0 || selectedTrainTaskIndex >= selectedTrainTasks.size()) {
            return;
        }

        if (selectedTrainTasks.get(selectedTrainTaskIndex).isFixedTerminal()) {
            return;
        }

        selectedTrainTasks.remove(selectedTrainTaskIndex);
        ensureTerminalReturnTask();
        selectedTrainTaskIndex = Math.clamp(selectedTrainTaskIndex, -1, selectedTrainTasks.size() - 1);
    }

    public static void moveSelectedTrainTaskUp() {
        if (selectedTrainTaskIndex <= 0 || selectedTrainTaskIndex >= selectedTrainTasks.size()) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = selectedTrainTasks.get(selectedTrainTaskIndex);
        if (taskEntry.isFixedTerminal()) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry movedTaskEntry = selectedTrainTasks.remove(selectedTrainTaskIndex);
        selectedTrainTaskIndex--;
        selectedTrainTasks.add(selectedTrainTaskIndex, movedTaskEntry);
    }

    public static void moveSelectedTrainTaskDown() {
        if (selectedTrainTaskIndex < 0 || selectedTrainTaskIndex >= selectedTrainTasks.size() - 1) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry taskEntry = selectedTrainTasks.get(selectedTrainTaskIndex);
        if (taskEntry.isFixedTerminal() || selectedTrainTaskIndex >= selectedTrainTasks.size() - 2) {
            return;
        }

        ScenarioTrainRouteRegistry.TaskEntry movedTaskEntry = selectedTrainTasks.remove(selectedTrainTaskIndex);
        selectedTrainTaskIndex++;
        selectedTrainTasks.add(selectedTrainTaskIndex, movedTaskEntry);
    }

    public static void saveSelectedTrain() {
        if (selectedTrainConsistId == null) {
            return;
        }

        Services.PLATFORM.sendToServer(new SaveScenarioTrainRoutePayload(
                selectedTrainConsistId,
                ScenarioTrainRouteRegistry.normalizeTaskEntries(selectedTrainTasks),
                selectedTrainServiceType,
                selectedTrainServiceName,
                selectedTrainServiceBackgroundColor,
                selectedTrainServiceTextColor
        ));
    }

    public static void toggleSelectedTrainDriver() {
        if (selectedTrainConsistId == null) {
            return;
        }

        boolean nextEnabled = !selectedTrainDriverEnabled;
        if (!nextEnabled) {
            selectedTrainDriverEnabled = false;
            Services.PLATFORM.sendToServer(new ScenarioTrainDriverTogglePayload(selectedTrainConsistId, false));
            saveSelectedTrain();
            return;
        }

        saveSelectedTrain();
        selectedTrainDriverEnabled = true;
        Services.PLATFORM.sendToServer(new ScenarioTrainDriverTogglePayload(selectedTrainConsistId, true));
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
        if (selectedTrainConsistId == null) {
            return;
        }

        saveSelectedTrain();
        Services.PLATFORM.sendToServer(new ScenarioTrainDriverStartPayload(selectedTrainConsistId));
    }

    public static void applySelectedTrain(UUID consistId, List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries, boolean driverEnabled, boolean loopRoute, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
        Minecraft client = Minecraft.getInstance();
        selectedTrainConsistId = consistId;
        selectedTrainDriverEnabled = driverEnabled;
        selectedTrainLoopRoute = loopRoute;
        selectedTrainTasks.clear();
        selectedTrainTasks.addAll(ScenarioTrainRouteRegistry.normalizeTaskEntries(taskEntries));
        selectedTrainTaskIndex = selectedTrainTasks.isEmpty() ? -1 : 0;
        selectedTrainServiceType = normalizeServiceText(serviceType, ScenarioTrainDriverRegistry.defaultServiceType());
        selectedTrainServiceName = normalizeServiceText(serviceName, ScenarioTrainDriverRegistry.defaultServiceName());
        selectedTrainServiceBackgroundColor = serviceBackgroundColor & 0xFFFFFF;
        selectedTrainServiceTextColor = serviceTextColor & 0xFFFFFF;
        if (client.player != null && isHoldingScenarioEditor(client.player) && !(client.screen instanceof ScenarioEditorScreen)) {
            client.setScreen(new ScenarioEditorScreen());
        }
    }

    private static void ensureTerminalReturnTask() {
        List<ScenarioTrainRouteRegistry.TaskEntry> normalizedTaskEntries = ScenarioTrainRouteRegistry.normalizeTaskEntries(selectedTrainTasks);
        selectedTrainTasks.clear();
        selectedTrainTasks.addAll(normalizedTaskEntries);
    }

    private static String normalizeServiceText(String value, String fallback) {
        String trimmedValue = value == null ? "" : value.trim();
        return trimmedValue.isEmpty() ? fallback : trimmedValue;
    }

    public static void onClientTick(Minecraft client) {
        if (client == null) {
            return;
        }

        if (client.player == null || !isHoldingScenarioEditor(client.player)) {
            markerMode = false;
            markerManageMode = false;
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
