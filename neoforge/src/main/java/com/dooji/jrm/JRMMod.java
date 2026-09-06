package com.dooji.jrm;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
import com.dooji.jrm.command.JRMCommands;
import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.JRMNetworking;
import com.dooji.jrm.network.RailSegmentsPushManager;
import com.dooji.jrm.network.TrainSnapshotSync;
import com.dooji.jrm.rail.RailLinkManager;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.scenario.ScenarioTrainAiController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioWorldController;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(Constants.MOD_ID)
public class JRMMod {
    public JRMMod(IEventBus eventBus) {
        JRMCommon.init();
        JRMNeoForgeRegistries.init(eventBus);
        eventBus.addListener(JRMNetworking::register);
        eventBus.addListener(JRMMod::registerEntityAttributes);
        NeoForge.EVENT_BUS.addListener(JRMMod::registerReloadListeners);
        NeoForge.EVENT_BUS.addListener(JRMMod::registerCommands);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> RailSegmentsPushManager.flush(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ScenarioMapPushManager.flush(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> TrainSnapshotSync.flush(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> RailLinkManager.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> ScenarioTrainDriverRegistry.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> ScenarioWorldController.syncTime(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ScenarioWorldController.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                Services.PLATFORM.sendToPlayer(player, CompatibleModulesSyncPayload.buildServer());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> ScenarioTrainDriverRegistry.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            ScenarioTrainAiController.clearAllState();
            ScenarioWorldController.clear();
            TrainConsistManager.clear();
            TrainSnapshotRegistry.clear();
            ServerTrainScriptRegistry.clear();
        });
    }

    private static void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(JRMEntities.trainDriver, TrainDriverEntity.createAttributes().build());
    }

    private static void registerReloadListeners(AddReloadListenerEvent event) {
        event.addListener(ServerTrainScriptRegistry.instance);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        JRMCommands.register(event.getDispatcher(), event.getCommandSelection() == Commands.CommandSelection.INTEGRATED);
    }
}
