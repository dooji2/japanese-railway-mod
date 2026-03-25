package com.dooji.jrm;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.JRMNetworking;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(Constants.MOD_ID)
public class JRMMod {
    public JRMMod(IEventBus eventBus) {
        CommonClass.init();
        JRMNeoForgeRegistries.init(eventBus);
        eventBus.addListener(JRMNetworking::register);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> ScenarioMapPushManager.flush(event.getServer()));
    }
}
