package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.ScenarioCompletePayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ScenarioCompleteScreen extends Screen {
    private static final ResourceLocation scrollerTexture = ResourceLocation.withDefaultNamespace("widget/scroller");
    private static final ResourceLocation scrollerBackgroundTexture = ResourceLocation.withDefaultNamespace("widget/scroller_background");

    private final ScenarioCompletePayload payload;
    private int scrollOffset;

    public ScenarioCompleteScreen(ScenarioCompletePayload payload) {
        super(Component.translatable("screen.jrm.scenario_complete.title"));
        this.payload = payload;
    }

    @Override
    protected void init() {
        int buttonWidth = 98;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds((width - buttonWidth) / 2, height - 28, buttonWidth, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        int contentWidth = 360;
        int contentLeft = centerX - contentWidth / 2;
        int contentRight = contentLeft + contentWidth;
        int rankColor = rankColor(payload.score());

        guiGraphics.drawCenteredString(font, title, centerX, 18, 0xFFFFFF);
        drawLargeCentered(guiGraphics, Component.literal(rank(payload.score())).withStyle(ChatFormatting.BOLD), centerX, 36, 2.7F, rankColor);
        drawCenteredShadow(guiGraphics, I18n.get("screen.jrm.scenario_complete.points", payload.score()), centerX, 70, 0xFFFFFF);

        int scoreBarWidth = 186;
        int scoreBarLeft = centerX - scoreBarWidth / 2;
        int scoreBarTop = 84;
        guiGraphics.fill(scoreBarLeft - 1, scoreBarTop - 1, scoreBarLeft + scoreBarWidth + 1, scoreBarTop + 5, 0xFF000000);
        guiGraphics.fill(scoreBarLeft, scoreBarTop, scoreBarLeft + scoreBarWidth, scoreBarTop + 4, 0xFF555555);
        guiGraphics.fill(scoreBarLeft, scoreBarTop, scoreBarLeft + scoreBarWidth * Math.clamp(payload.score(), 0, 1000) / 1000, scoreBarTop + 4, rankColor | 0xFF000000);
        guiGraphics.renderOutline(scoreBarLeft - 1, scoreBarTop - 1, scoreBarWidth + 2, 6, 0x404040);
        guiGraphics.drawCenteredString(font, I18n.get("screen.jrm.scenario_complete.score_detail", payload.bonus(), payload.penalty()), centerX, 94, 0xA0A0A0);

        int statY = 112;
        int statWidth = contentWidth / 4;
        String averageDelay = I18n.get("screen.jrm.scenario_complete.none");
        if (payload.averageDelayMillis() >= 0L) {
            long seconds = Math.max(0L, Math.round(payload.averageDelayMillis() / 1000.0));
            averageDelay = seconds < 60L
                    ? I18n.get("screen.jrm.scenario_complete.duration.seconds", seconds)
                    : I18n.get("screen.jrm.scenario_complete.duration.minutes", seconds / 60L, String.format("%02d", seconds % 60L));
        }

        String worstDelay = I18n.get("screen.jrm.scenario_complete.none");
        if (payload.worstDelayMillis() >= 0L) {
            long seconds = Math.max(0L, Math.round(payload.worstDelayMillis() / 1000.0));
            worstDelay = seconds < 60L
                    ? I18n.get("screen.jrm.scenario_complete.duration.seconds", seconds)
                    : I18n.get("screen.jrm.scenario_complete.duration.minutes", seconds / 60L, String.format("%02d", seconds % 60L));
        }

        renderStat(guiGraphics, contentLeft + statWidth / 2, statY, I18n.get("screen.jrm.scenario_complete.stat.stops"), Integer.toString(payload.stops().size()));
        renderStat(guiGraphics, contentLeft + statWidth + statWidth / 2, statY, I18n.get("screen.jrm.scenario_complete.stat.distance"), I18n.get("screen.jrm.scenario_complete.distance_km", String.format("%.1f", payload.distance() / 1000.0)));
        renderStat(guiGraphics, contentLeft + statWidth * 2 + statWidth / 2, statY, I18n.get("screen.jrm.scenario_complete.stat.average_delay"), averageDelay);
        renderStat(guiGraphics, contentLeft + statWidth * 3 + statWidth / 2, statY, I18n.get("screen.jrm.scenario_complete.stat.worst_delay"), worstDelay);

        int headingY = 146;
        guiGraphics.drawString(font, I18n.get("screen.jrm.scenario_complete.stops"), contentLeft, headingY, 0xFFFFFF, true);
        guiGraphics.fill(contentLeft, headingY + 12, contentRight, headingY + 13, 0x66FFFFFF);

        int listTop = headingY + 18;
        int listBottom = Math.max(listTop + 24, height - 42);
        int visibleRows = Math.max(1, (listBottom - listTop) / 24);
        int maxOffset = Math.max(0, payload.stops().size() - visibleRows);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);

        guiGraphics.enableScissor(contentLeft, listTop, contentRight, listBottom);
        for (int index = scrollOffset; index < payload.stops().size() && index < scrollOffset + visibleRows; index++) {
            int rowY = listTop + (index - scrollOffset) * 24;
            renderStop(guiGraphics, payload.stops().get(index), contentLeft, rowY, contentWidth, index < payload.stops().size() - 1);
        }

        guiGraphics.disableScissor();

        if (payload.stops().size() > visibleRows) {
            int scrollbarX = contentRight + 4;
            int scrollbarHeight = listBottom - listTop;
            int totalHeight = payload.stops().size() * 24;
            int handleHeight = Math.min(scrollbarHeight - 8, Math.max(32, scrollbarHeight * scrollbarHeight / totalHeight));
            int travel = scrollbarHeight - handleHeight;
            int handleY = listTop + (maxOffset == 0 ? 0 : (int) Math.round((scrollOffset / (double) maxOffset) * travel));

            RenderSystem.enableBlend();
            guiGraphics.blitSprite(scrollerBackgroundTexture, scrollbarX, listTop, 6, scrollbarHeight);
            guiGraphics.blitSprite(scrollerTexture, scrollbarX, handleY, 6, handleHeight);
            RenderSystem.disableBlend();
        }

        if (payload.stops().isEmpty()) {
            guiGraphics.drawCenteredString(font, I18n.get("screen.jrm.scenario_complete.no_stops"), centerX, listTop + 12, 0xA0A0A0);
        }
    }

    private void renderStat(GuiGraphics guiGraphics, int centerX, int y, String label, String value) {
        drawCenteredShadow(guiGraphics, value, centerX, y, 0xFFFFFF);
        guiGraphics.drawCenteredString(font, label, centerX, y + 12, 0xA0A0A0);
    }

    private void renderStop(GuiGraphics guiGraphics, ScenarioCompletePayload.StopResult stop, int x, int y, int width, boolean separator) {
        String scheduled = I18n.get("screen.jrm.scenario_complete.none");
        if (stop.scheduledMillis() > 0L) {
            ZonedDateTime time = Instant.ofEpochMilli(stop.scheduledMillis()).atZone(ZoneId.systemDefault());
            scheduled = String.format("%02d:%02d:%02d", time.getHour(), time.getMinute(), time.getSecond());
        }
        String actual = I18n.get("screen.jrm.scenario_complete.none");
        if (stop.actualMillis() > 0L) {
            ZonedDateTime time = Instant.ofEpochMilli(stop.actualMillis()).atZone(ZoneId.systemDefault());
            actual = String.format("%02d:%02d:%02d", time.getHour(), time.getMinute(), time.getSecond());
        }

        long deltaMillis = stop.delayMillis() > 0L ? stop.delayMillis() : stop.earlyMillis();
        long seconds = Math.max(0L, Math.round(deltaMillis / 1000.0));
        String deltaTime = seconds < 60L
                ? I18n.get("screen.jrm.scenario_complete.duration.seconds", seconds)
                : I18n.get("screen.jrm.scenario_complete.duration.minutes", seconds / 60L, String.format("%02d", seconds % 60L));
        String delay = stop.earlyMillis() > 0L
                ? I18n.get("screen.jrm.scenario_complete.delta.early", deltaTime)
                : stop.delayMillis() > 0L ? I18n.get("screen.jrm.scenario_complete.delta.late", deltaTime) : I18n.get("screen.jrm.scenario_complete.delta.none");
        int delaySeconds = (int) Math.round((stop.delayMillis() - stop.earlyMillis()) / 1000.0);
        int delayColor = delaySeconds <= 60 ? 0x55FF55 : delaySeconds <= 180 ? 0xFFFF55 : 0xFF5555;
        int delayWidth = font.width(delay);
        int textWidth = Math.max(40, width - delayWidth - 24);
        guiGraphics.drawString(font, fit(stop.station(), textWidth), x, y + 2, 0xFFFFFF, true);
        guiGraphics.drawString(font, fit(I18n.get("screen.jrm.scenario_complete.stop_times", scheduled, actual, I18n.get("screen.jrm.scenario_complete.meters", String.format("%.1f", stop.stopError()))), textWidth), x, y + 13, 0xA0A0A0);
        guiGraphics.drawString(font, delay, x + width - delayWidth, y + 7, delayColor, true);
        if (separator) {
            guiGraphics.fill(x, y + 23, x + width, y + 24, 0x33404040);
        }
    }

    private void drawLargeCentered(GuiGraphics guiGraphics, Component text, int centerX, int y, float scale, int color) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(scale, scale, 1.0F);
        int scaledX = Math.round(centerX / scale - font.width(text) / 2.0F);
        int scaledY = Math.round(y / scale);
        guiGraphics.drawString(font, text, scaledX, scaledY, color, true);
        guiGraphics.pose().popPose();
    }

    private void drawCenteredShadow(GuiGraphics guiGraphics, String text, int centerX, int y, int color) {
        guiGraphics.drawString(font, text, centerX - font.width(text) / 2, y, color, true);
    }

    private String fit(String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }

        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    private int rankColor(int score) {
        if (score >= 900) {
            return 0xFFFF55;
        }

        if (score >= 750) {
            return 0xFFFFFF;
        }

        if (score >= 600) {
            return 0xFFAA00;
        }

        return 0xAAAAAA;
    }

    private String rank(int score) {
        if (score >= 900) {
            return I18n.get("screen.jrm.scenario_complete.rating.gold");
        }

        if (score >= 750) {
            return I18n.get("screen.jrm.scenario_complete.rating.silver");
        }

        if (score >= 600) {
            return I18n.get("screen.jrm.scenario_complete.rating.bronze");
        }

        return I18n.get("screen.jrm.scenario_complete.rating.complete");
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scrollOffset -= 1;
            int visibleRows = Math.max(1, (height - 42 - 164) / 24);
            int maxOffset = Math.max(0, payload.stops().size() - visibleRows);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        if (scrollY < 0) {
            scrollOffset += 1;
            int visibleRows = Math.max(1, (height - 42 - 164) / 24);
            int maxOffset = Math.max(0, payload.stops().size() - visibleRows);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(new TitleScreen());
    }
}
