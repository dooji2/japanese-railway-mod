package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioEditorScreen;
import com.dooji.jrm.registry.JRMItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class ScenarioEditorClient {
    private static KeyMapping toggleKey;
    private static boolean platformMarkerMode;
    private static boolean platformMarkerManageMode;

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

        if (platformMarkerMode || platformMarkerManageMode) {
            platformMarkerMode = false;
            platformMarkerManageMode = false;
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
        client.setScreen(null);
    }

    public static void startPlatformMarkerManageMode(Minecraft client) {
        if (client == null || client.player == null || !isHoldingScenarioEditor(client.player)) {
            return;
        }

        platformMarkerMode = false;
        platformMarkerManageMode = true;
        client.setScreen(null);
    }

    public static boolean isPlatformMarkerMode() {
        return platformMarkerMode;
    }

    public static boolean isPlatformMarkerManageMode() {
        return platformMarkerManageMode;
    }

    public static void onClientTick(Minecraft client) {
        if (client == null) {
            return;
        }

        if (client.player == null || !isHoldingScenarioEditor(client.player)) {
            platformMarkerMode = false;
            platformMarkerManageMode = false;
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
