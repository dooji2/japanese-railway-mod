package com.dooji.jrm;

import com.dooji.jrm.network.JRMNetworking;
import com.dooji.jrm.network.RailSegmentsPushManager;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.train.TrainConsistManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public class JRMMod implements ModInitializer {
    @Override
    public void onInitialize() {
        JRMCommon.init();
        JRMFabricRegistries.init();
        JRMNetworking.registerPayloadTypes();
        ServerTickEvents.END_SERVER_TICK.register(RailSegmentsPushManager::flush);
        ServerTickEvents.END_SERVER_TICK.register(ScenarioMapPushManager::flush);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ScenarioTrainAiController.clearAllState();
            TrainConsistManager.clear();
        });
        JRMNetworking.register();
    }
}
