package com.dooji.jrm.client.input;

import com.dooji.jrm.client.render.TrainCollisionBoxViewerRenderer;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class TrainCollisionBoxViewerInput {
    private static final String category = "key.categories.jrm";
    private static KeyMapping toggle;

    private TrainCollisionBoxViewerInput() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        toggle = new KeyMapping("key.jrm.train_collision_box_viewer_toggle", GLFW.GLFW_KEY_B, category);
        event.register(toggle);
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        while (toggle.consumeClick()) {
            TrainCollisionBoxViewerRenderer.setEnabled(!TrainCollisionBoxViewerRenderer.isEnabled());
        }
    }
}
