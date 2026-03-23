package com.dooji.jrm.client.scenario;

import com.dooji.jrm.network.ScenarioNetworkRequestPayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class ScenarioNetworkClient {
    private static ResourceKey<Level> syncDimension;

    private ScenarioNetworkClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (client.level != null && client.player != null && ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            if (syncDimension == null || !syncDimension.equals(client.level.dimension())) {
                syncDimension = client.level.dimension();
                Services.PLATFORM.sendToServer(new ScenarioNetworkRequestPayload());
            }

            return;
        }

        syncDimension = null;
    }
}
