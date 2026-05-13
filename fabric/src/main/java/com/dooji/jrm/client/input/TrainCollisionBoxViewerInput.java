package com.dooji.jrm.client.input;

import com.dooji.jrm.client.render.TrainCollisionBoxViewerRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class TrainCollisionBoxViewerInput {
    private static final String category = "key.categories.jrm";
    private static KeyMapping toggle;

    private TrainCollisionBoxViewerInput() {
    }

    public static void register() {
        toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_collision_box_viewer_toggle", GLFW.GLFW_KEY_B, category));
        ClientTickEvents.END_CLIENT_TICK.register(TrainCollisionBoxViewerInput::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        if (client == null || toggle == null) {
            return;
        }

        while (toggle.consumeClick()) {
            TrainCollisionBoxViewerRenderer.setEnabled(!TrainCollisionBoxViewerRenderer.isEnabled());
        }
    }
}
