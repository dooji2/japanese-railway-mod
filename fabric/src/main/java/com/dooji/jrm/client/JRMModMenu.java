package com.dooji.jrm.client;

import com.dooji.jrm.client.gui.JRMConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

public class JRMModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return JRMConfigScreen::new;
    }
}
