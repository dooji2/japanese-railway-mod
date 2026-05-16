package com.dooji.jrm.client.input;

import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public class ScenarioEditorInput {
    private static final String category = "key.categories.jrm";
    private static KeyMapping toggle;

    public static void register(RegisterKeyMappingsEvent event) {
        toggle = new KeyMapping("key.jrm.scenario_editor_toggle", GLFW.GLFW_KEY_P, category);
        event.register(toggle);
        ScenarioEditorClient.setToggleKey(toggle);
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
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
