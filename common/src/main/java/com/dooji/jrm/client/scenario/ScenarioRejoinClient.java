package com.dooji.jrm.client.scenario;

import com.dooji.jrm.network.ScenarioRejoinPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

public final class ScenarioRejoinClient {
    private ScenarioRejoinClient() {
    }

    public static void rejoin(ScenarioRejoinPayload payload) {
        Minecraft client = Minecraft.getInstance();
        client.level.disconnect();
        client.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        client.createWorldOpenFlows().openWorld(payload.levelId(), () -> client.setScreen(new TitleScreen()));
    }
}
