package com.dooji.jrm.client.gui;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class JRMLearnScreen extends Screen {
    private final Screen parent;

    public JRMLearnScreen(Screen parent) {
        super(Component.empty());
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(width / 2 - 75, height - 28, 150, 20)
                .build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
