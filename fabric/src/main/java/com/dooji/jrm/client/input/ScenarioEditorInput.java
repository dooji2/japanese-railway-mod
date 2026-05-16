package com.dooji.jrm.client.input;

import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class ScenarioEditorInput {
    private static final String category = "key.categories.jrm";
    private static KeyMapping toggle;

    public static void register() {
        toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.scenario_editor_toggle", GLFW.GLFW_KEY_P, category));
        ScenarioEditorClient.setToggleKey(toggle);
        ClientTickEvents.END_CLIENT_TICK.register(ScenarioEditorInput::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        processInput(client);
    }

    private static void processInput(Minecraft client) {
        if (client.screen != null) {
            while (toggle.consumeClick()) {
            }
        } else if (toggle.consumeClick()) {
            ScenarioEditorClient.toggle(client);
        }

        ScenarioEditorClient.onClientTick(client);
    }
}
