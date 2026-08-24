package com.dooji.jrm.client.hud;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.SelectionHintPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class SelectionHintHud {
    private static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/hint.png");
    private static final ResourceLocation flashRedTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/hint_flash_red.png");
    private static final ResourceLocation flashYellowTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/hint_flash_yellow.png");
    private static final int textureWidth = 64;
    private static final int textureHeight = 32;
    private static final int corner = 2;
    private static final int margin = 8;
    private static final int scenarioEditorHudGap = 6;
    private static final int horizontalPadding = 6;
    private static final int verticalPadding = 5;
    private static final int lineGap = 2;
    private static final int titleGap = 5;
    private static final int maxTextWidth = 180;
    private static final Map<SelectionHintPayload.Source, String> serverHintMessageKeys = new EnumMap<>(SelectionHintPayload.Source.class);
    private static SelectionHintPayload.Source activeServerHint;
    private static long flashStartTime;

    private SelectionHintHud() {
    }

    public static void apply(SelectionHintPayload payload) {
        String messageKey = payload.messageKey();
        if (messageKey.isBlank()) {
            serverHintMessageKeys.remove(payload.source());
            if (activeServerHint == payload.source()) {
                activeServerHint = serverHintMessageKeys.keySet().stream().findFirst().orElse(null);
            }
            return;
        }

        serverHintMessageKeys.put(payload.source(), messageKey);
        activeServerHint = payload.source();
    }

    public static void flash() {
        flashStartTime = Util.getMillis();
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || client.level == null) {
            serverHintMessageKeys.clear();
            activeServerHint = null;
            flashStartTime = 0L;
        }
    }

    public static void render(GuiGraphics guiGraphics) {
        Minecraft client = Minecraft.getInstance();
        if (!JRMClientConfig.persistentHints() || client.player == null || client.options.hideGui || client.screen != null || client.player.getVehicle() instanceof TrainSeatEntity seat && seat.getSeatType().isDriver()) {
            return;
        }

        Component hint = currentHint();
        if (hint == null) {
            return;
        }

        int y = Math.max(margin, ScenarioEditorHud.bottom() + scenarioEditorHudGap);
        renderHint(guiGraphics, hint, y, flashStartTime > 0L && Util.getMillis() - flashStartTime < 2000L);
    }

    static void renderHint(GuiGraphics guiGraphics, Component hint, int y, boolean flash) {
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        String[] parts = hint.getString().split("\n", 2);
        Component title = Component.literal(parts[0]).withStyle(ChatFormatting.BOLD);
        Component description = Component.literal(parts[1]);
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int textWrapWidth = Math.min(maxTextWidth, screenWidth - margin * 2 - horizontalPadding * 2);
        List<FormattedCharSequence> titleLines = font.split(title, textWrapWidth);
        List<FormattedCharSequence> descriptionLines = font.split(description, textWrapWidth);
        int textWidth = Math.max(maxLineWidth(font, titleLines), maxLineWidth(font, descriptionLines));
        int titleHeight = textHeight(font, titleLines);
        int descriptionHeight = textHeight(font, descriptionLines);
        int boxWidth = textWidth + horizontalPadding * 2;
        int boxHeight = verticalPadding * 2 + titleHeight + titleGap + descriptionHeight;
        int x = screenWidth - margin - boxWidth;
        y = Math.min(y, Math.max(margin, screenHeight - margin - boxHeight));

        ResourceLocation backgroundTexture = texture;
        if (flash && !JRMClientConfig.reduceVisualEffects()) {
            backgroundTexture = (Util.getMillis() - flashStartTime) / 200L % 2L == 0L ? flashRedTexture : flashYellowTexture;
        }

        drawNine(guiGraphics, backgroundTexture, x, y, boxWidth, boxHeight);
        int textY = y + verticalPadding;
        for (FormattedCharSequence line : titleLines) {
            guiGraphics.drawString(font, line, x + horizontalPadding, textY, 0xFFFFFFFF, true);
            textY += font.lineHeight + lineGap;
        }

        textY += titleGap - lineGap;
        for (FormattedCharSequence line : descriptionLines) {
            guiGraphics.drawString(font, line, x + horizontalPadding, textY, 0xFFFFFFFF, true);
            textY += font.lineHeight + lineGap;
        }
    }

    static int hintHeight(Component hint) {
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        String[] parts = hint.getString().split("\n", 2);
        int textWrapWidth = Math.min(maxTextWidth, client.getWindow().getGuiScaledWidth() - margin * 2 - horizontalPadding * 2);
        return verticalPadding * 2 + textHeight(font, font.split(Component.literal(parts[0]).withStyle(ChatFormatting.BOLD), textWrapWidth)) + titleGap + textHeight(font, font.split(Component.literal(parts[1]), textWrapWidth));
    }

    private static Component currentHint() {
        Component hint = ScenarioMarkerClient.selectionHint();
        if (hint == null) {
            hint = serverHint();
        }
        if (hint == null) {
            hint = ScenarioEditorClient.openHint();
        }

        return hint;
    }

    private static Component serverHint() {
        if (activeServerHint == null) {
            return null;
        }

        return Component.translatable(serverHintMessageKeys.get(activeServerHint));
    }

    private static int maxLineWidth(Font font, List<FormattedCharSequence> lines) {
        int width = 0;
        for (FormattedCharSequence line : lines) {
            width = Math.max(width, font.width(line));
        }
        return width;
    }

    private static int textHeight(Font font, List<FormattedCharSequence> lines) {
        return lines.size() * font.lineHeight + (lines.size() - 1) * lineGap;
    }

    private static void drawNine(GuiGraphics guiGraphics, ResourceLocation texture, int x, int y, int width, int height) {
        int edgeWidth = width - corner * 2;
        int edgeHeight = height - corner * 2;
        int centerU = corner;
        int centerV = corner;

        guiGraphics.blit(texture, x, y, 0, 0, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y, textureWidth - corner, 0, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x, y + height - corner, 0, textureHeight - corner, corner, corner, textureWidth, textureHeight);
        guiGraphics.blit(texture, x + width - corner, y + height - corner, textureWidth - corner, textureHeight - corner, corner, corner, textureWidth, textureHeight);

        if (edgeWidth > 0) {
            guiGraphics.blit(texture, x + corner, y, edgeWidth, corner, centerU, 0, 1, corner, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + corner, y + height - corner, edgeWidth, corner, centerU, textureHeight - corner, 1, corner, textureWidth, textureHeight);
        }

        if (edgeHeight > 0) {
            guiGraphics.blit(texture, x, y + corner, corner, edgeHeight, 0, centerV, corner, 1, textureWidth, textureHeight);
            guiGraphics.blit(texture, x + width - corner, y + corner, corner, edgeHeight, textureWidth - corner, centerV, corner, 1, textureWidth, textureHeight);
        }

        if (edgeWidth > 0 && edgeHeight > 0) {
            guiGraphics.blit(texture, x + corner, y + corner, edgeWidth, edgeHeight, centerU, centerV, 1, 1, textureWidth, textureHeight);
        }
    }
}
