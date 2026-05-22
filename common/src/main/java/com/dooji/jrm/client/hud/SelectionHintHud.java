package com.dooji.jrm.client.hud;

import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.network.SelectionHintPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class SelectionHintHud {
    private static String serverHintMessageKey = "";

    private SelectionHintHud() {
    }

    public static void apply(SelectionHintPayload payload) {
        String messageKey = payload.messageKey();
        if (messageKey.isBlank()) {
            serverHintMessageKey = "";
            return;
        }

        serverHintMessageKey = messageKey;
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            serverHintMessageKey = "";
        }
    }

    public static void render(GuiGraphics guiGraphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui) {
            return;
        }

        Component hint = ScenarioMarkerClient.selectionHint();
        if (hint == null) {
            hint = serverHint();
        }
        if (hint == null) {
            hint = ScenarioEditorClient.openHint();
        }

        if (hint == null) {
            return;
        }

        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int textWidth = client.font.width(hint);
        int textX = (screenWidth - textWidth) / 2;
        int textY = screenHeight - 68;
        guiGraphics.fill(textX - 6, textY - 4, textX + textWidth + 6, textY + client.font.lineHeight + 4, 0x70000000);
        guiGraphics.drawString(client.font, hint, textX, textY, 0xFFFFFF, true);
    }

    private static Component serverHint() {
        if (serverHintMessageKey.isBlank()) {
            return null;
        }

        return Component.translatable(serverHintMessageKey);
    }
}
