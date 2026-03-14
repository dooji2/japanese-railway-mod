package com.dooji.jrm;

import com.dooji.jrm.network.JRMNetworking;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(Constants.MOD_ID)
public class JRMMod {
    public JRMMod(IEventBus eventBus) {
        CommonClass.init();
        JRMNeoForgeRegistries.init(eventBus);
        eventBus.addListener(JRMNetworking::register);
    }
}
