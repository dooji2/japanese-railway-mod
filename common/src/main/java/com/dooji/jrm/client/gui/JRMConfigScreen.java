package com.dooji.jrm.client.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class JRMConfigScreen extends Screen {
    private final Screen parent;

    public JRMConfigScreen(Screen parent) {
        super(Component.empty());
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
