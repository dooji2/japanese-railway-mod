package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioCompleteScreen;
import com.dooji.jrm.network.ScenarioCompletePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.network.chat.Component;

public final class ScenarioCompleteClient {
    private ScenarioCompleteClient() {
    }

    public static void show(ScenarioCompletePayload payload) {
        Minecraft client = Minecraft.getInstance();
        ScenarioCompleteScreen screen = new ScenarioCompleteScreen(payload);
        client.level.disconnect();

        if (client.isLocalServer()) {
            client.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        } else {
            client.disconnect();
        }

        client.setScreen(screen);
    }
}
