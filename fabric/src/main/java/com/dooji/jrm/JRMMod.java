package com.dooji.jrm;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
import com.dooji.jrm.command.JRMCommands;
import com.dooji.jrm.network.JRMNetworking;
import com.dooji.jrm.network.RailSegmentsPushManager;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.TrainSnapshotSync;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailLinkManager;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioWorldController;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import com.dooji.jrm.train.script.FabricServerTrainScriptReloadListener;
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.commands.Commands;
import net.minecraft.server.packs.PackType;

public class JRMMod implements ModInitializer {
    @Override
    public void onInitialize() {
        JRMCommon.init();
        JRMFabricRegistries.init();
        JRMNetworking.registerPayloadTypes();
        ServerTickEvents.END_SERVER_TICK.register(RailSegmentsPushManager::flush);
        ServerTickEvents.END_SERVER_TICK.register(ScenarioMapPushManager::flush);
        ServerTickEvents.END_SERVER_TICK.register(TrainSnapshotSync::flush);
        ServerTickEvents.END_SERVER_TICK.register(RailLinkManager::tick);
        ServerTickEvents.START_SERVER_TICK.register(ScenarioTrainDriverRegistry::tick);
        ServerTickEvents.START_SERVER_TICK.register(ScenarioWorldController::syncTime);
        ServerTickEvents.END_SERVER_TICK.register(ScenarioWorldController::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Services.PLATFORM.sendToPlayer(handler.player, CompatibleModulesSyncPayload.buildServer()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> JRMCommands.register(dispatcher, environment == Commands.CommandSelection.INTEGRATED));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new FabricServerTrainScriptReloadListener());
        ServerLifecycleEvents.SERVER_STOPPING.register(ScenarioTrainDriverRegistry::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ScenarioTrainAiController.clearAllState();
            ScenarioWorldController.clear();
            TrainConsistManager.clear();
            TrainSnapshotRegistry.clear();
            ServerTrainScriptRegistry.clear();
        });
        JRMNetworking.register();
    }
}
