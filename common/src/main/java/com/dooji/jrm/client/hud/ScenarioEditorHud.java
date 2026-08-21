package com.dooji.jrm.client.hud;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.network.ScenarioEditorHudPayload;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.dooji.jrm.entity.TrainSeatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class ScenarioEditorHud {
    private static final int margin = 8;

    private static boolean visible;
    private static boolean routeMode;
    private static boolean playerTrain;
    private static int startSeconds;

    private ScenarioEditorHud() {
    }

    public static void apply(ScenarioEditorHudPayload payload) {
        visible = payload.visible();
        routeMode = payload.routeMode();
        playerTrain = payload.playerTrain();
        startSeconds = payload.startSeconds();
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            visible = false;
        }
    }

    public static void render(GuiGraphics guiGraphics) {
        Minecraft client = Minecraft.getInstance();
        if (!JRMClientConfig.persistentHints() || !visible || client.player == null || client.options.hideGui || client.screen != null || client.player.getVehicle() instanceof TrainSeatEntity seat && seat.getSeatType().isDriver()) {
            return;
        }

        SelectionHintHud.renderHint(guiGraphics, hint(), margin, false);
    }

    public static int bottom() {
        Minecraft client = Minecraft.getInstance();
        if (!JRMClientConfig.persistentHints() || !visible || client.player == null || client.options.hideGui || client.screen != null || client.player.getVehicle() instanceof TrainSeatEntity seat && seat.getSeatType().isDriver()) {
            return 0;
        }

        return margin + SelectionHintHud.hintHeight(hint());
    }

    private static Component hint() {
        if (routeMode) {
            return Component.translatable("hud.jrm.route_editor.hint");
        }

        return Component.translatable(playerTrain ? "hud.jrm.scenario_editor.player_train.assigned_hint" : "hud.jrm.scenario_editor.player_train.missing_hint", ScenarioWorldMetadata.clockText(startSeconds));
    }
}
