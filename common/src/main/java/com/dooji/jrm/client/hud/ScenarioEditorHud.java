package com.dooji.jrm.client.hud;

import com.dooji.jrm.network.ScenarioEditorHudPayload;
import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class ScenarioEditorHud {
    private static final int margin = 8;
    private static final int lineGap = 3;
    private static final int descriptionWidth = 180;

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
        if (!visible || client.player == null || client.options.hideGui) {
            return;
        }

        Font font = client.font;
        int y = margin;
        int line = font.lineHeight + lineGap;

        int right = client.getWindow().getGuiScaledWidth() - margin;
        if (routeMode) {
            Component routeTitle = Component.translatable("hud.jrm.route_editor.title");
            guiGraphics.drawString(font, routeTitle, right - font.width(routeTitle), y, 0xFFFFFF, true);

            int textY = y + line;
            for (FormattedCharSequence descriptionLine : font.split(Component.translatable("hud.jrm.route_editor.description"), descriptionWidth)) {
                guiGraphics.drawString(font, descriptionLine, right - font.width(descriptionLine), textY, 0xFFFFFF, true);
                textY += line;
            }
            return;
        }

        Component title = Component.translatable("hud.jrm.scenario_editor.title");
        Component trainText = Component.translatable(playerTrain ? "hud.jrm.scenario_editor.player_train.set" : "hud.jrm.scenario_editor.player_train.missing");
        Component timeText = Component.translatable("hud.jrm.scenario_editor.start_time", ScenarioWorldMetadata.clockText(startSeconds));
        Component helpText = Component.translatable("hud.jrm.scenario_editor.player_train.help");
        Component startText = Component.translatable("hud.jrm.scenario_editor.start");
        guiGraphics.drawString(font, title, right - font.width(title), y, 0xFFFFFF, true);

        int textY = y + line;
        guiGraphics.drawString(font, trainText, right - font.width(trainText), textY, 0xFFFFFF, true);
        textY += line;
        guiGraphics.drawString(font, timeText, right - font.width(timeText), textY, 0xFFFFFF, true);
        textY += line;

        if (!playerTrain) {
            guiGraphics.drawString(font, helpText, right - font.width(helpText), textY, 0xFFFFFF, true);
            textY += line;
        }

        guiGraphics.drawString(font, startText, right - font.width(startText), textY, 0xFFFFFF, true);
    }

    public static int bottom() {
        Minecraft client = Minecraft.getInstance();
        if (!visible || client.player == null || client.options.hideGui) {
            return 0;
        }

        Font font = client.font;
        int lines = routeMode ? 1 + font.split(Component.translatable("hud.jrm.route_editor.description"), descriptionWidth).size() : playerTrain ? 4 : 5;
        return margin + (lines - 1) * (font.lineHeight + lineGap) + font.lineHeight;
    }
}
