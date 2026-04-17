package com.dooji.jrm;

import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.JRMNetworking;
import com.dooji.jrm.network.RailSegmentsPushManager;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.scenario.ScenarioTrainSelectionManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(Constants.MOD_ID)
public class JRMMod {
    public JRMMod(IEventBus eventBus) {
        CommonClass.init();
        JRMNeoForgeRegistries.init(eventBus);
        eventBus.addListener(JRMNetworking::register);
        eventBus.addListener(JRMMod::registerEntityAttributes);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> RailSegmentsPushManager.flush(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ScenarioMapPushManager.flush(event.getServer()));
        NeoForge.EVENT_BUS.addListener(JRMMod::onPlayerLoggedOut);
    }

    private static void registerEntityAttributes(EntityAttributeCreationEvent event) {
        if (JRMEntities.trainDriver != null) {
            event.put(JRMEntities.trainDriver, TrainDriverEntity.createAttributes().build());
        }
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ScenarioTrainSelectionManager.clearSelecting(player);
        }
    }
}
