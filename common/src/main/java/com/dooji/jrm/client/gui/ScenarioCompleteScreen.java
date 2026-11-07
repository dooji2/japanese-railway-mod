package com.dooji.jrm.client.gui;

import com.dooji.jrm.network.ScenarioCompletePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ScenarioCompleteScreen extends Screen {
    private final ScenarioCompletePayload payload;

    public ScenarioCompleteScreen(ScenarioCompletePayload payload) {
        super(Component.translatable("screen.jrm.scenario_complete.title"));
        this.payload = payload;
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 69, HeaderAndFooterLayout.DEFAULT_HEADER_AND_FOOTER_HEIGHT);
        StopList list = addRenderableWidget(new StopList(minecraft, width, layout.getContentHeight(), layout.getHeaderHeight()));
        LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(4));
        header.defaultCellSetting().alignHorizontallyCenter();
        header.addChild(new StringWidget(title, font), settings -> settings.paddingBottom(2));

        Component points = Component.empty()
                .append(grade(payload.score()))
                .append("  ")
                .append(Component.translatable("screen.jrm.scenario_complete.points", payload.score()));
        header.addChild(new StringWidget(points, font));
        header.addChild(new StringWidget(Component.translatable("screen.jrm.scenario_complete.score_detail", payload.bonus(), payload.penalty()).withStyle(ChatFormatting.GRAY), font));

        FrameLayout listHeader = header.addChild(new FrameLayout(list.getRowWidth(), font.lineHeight), settings -> settings.paddingTop(3));
        listHeader.addChild(new StringWidget(Component.translatable("screen.jrm.scenario_complete.stops"), font), settings -> settings.alignHorizontallyLeft());
        Component distance = Component.translatable("screen.jrm.scenario_complete.distance_km", String.format("%.1f", payload.distance() / 1000.0)).withStyle(ChatFormatting.GRAY);
        listHeader.addChild(new StringWidget(distance, font), settings -> settings.alignHorizontallyRight());
        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(200).build());

        if (payload.stops().isEmpty()) {
            layout.addToContents(new StringWidget(Component.translatable("screen.jrm.scenario_complete.no_stops").withStyle(ChatFormatting.GRAY), font));
        }

        layout.arrangeElements();
        listHeader.setX(list.getRowLeft());
        layout.visitWidgets(this::addRenderableWidget);
    }

    private static String duration(long millis) {
        long seconds = Math.round(millis / 1000.0);
        return seconds < 60L
                ? I18n.get("screen.jrm.scenario_complete.duration.seconds", seconds)
                : I18n.get("screen.jrm.scenario_complete.duration.minutes", seconds / 60L, String.format("%02d", seconds % 60L));
    }

    private static String time(long millis) {
        if (millis <= 0L) {
            return I18n.get("screen.jrm.scenario_complete.none");
        }

        ZonedDateTime time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        return String.format("%02d:%02d:%02d", time.getHour(), time.getMinute(), time.getSecond());
    }

    private static Component timing(ScenarioCompletePayload.StopResult stop) {
        if (stop.earlyMillis() > 0L) {
            return Component.translatable("screen.jrm.scenario_complete.delta.early", duration(stop.earlyMillis())).withStyle(ChatFormatting.GREEN);
        }

        if (stop.delayMillis() > 0L) {
            long seconds = Math.round(stop.delayMillis() / 1000.0);
            ChatFormatting color = seconds <= 60L ? ChatFormatting.GREEN : seconds <= 180L ? ChatFormatting.YELLOW : ChatFormatting.RED;
            return Component.translatable("screen.jrm.scenario_complete.delta.late", duration(stop.delayMillis())).withStyle(color);
        }

        return Component.translatable("screen.jrm.scenario_complete.delta.none").withStyle(ChatFormatting.GREEN);
    }

    private static Component grade(int score) {
        if (score >= 950) {
            return Component.literal("S").withStyle(ChatFormatting.GOLD);
        }

        if (score >= 900) {
            return Component.literal("A").withStyle(ChatFormatting.GREEN);
        }

        if (score >= 800) {
            return Component.literal("B").withStyle(ChatFormatting.AQUA);
        }

        if (score >= 700) {
            return Component.literal("C").withStyle(ChatFormatting.YELLOW);
        }

        if (score >= 600) {
            return Component.literal("D").withStyle(ChatFormatting.GRAY);
        }

        return Component.literal("F").withStyle(ChatFormatting.RED);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(new TitleScreen());
    }

    private final class StopList extends ObjectSelectionList<StopEntry> {
        private StopList(Minecraft minecraft, int width, int height, int top) {
            super(minecraft, width, height, top, 36);
            payload.stops().forEach(stop -> addEntry(new StopEntry(stop)));
        }

        @Override
        public int getRowWidth() {
            return Math.min(308, width - 40);
        }
    }

    private final class StopEntry extends ObjectSelectionList.Entry<StopEntry> {
        private final String station;
        private final Component times;
        private final Component stopDetails;

        private StopEntry(ScenarioCompletePayload.StopResult stop) {
            station = stop.station();
            times = Component.translatable("screen.jrm.scenario_complete.stop_times", time(stop.scheduledMillis()), time(stop.actualMillis()));
            Component stopError = Component.translatable("screen.jrm.scenario_complete.meters", String.format("%.1f", stop.stopError()));
            stopDetails = stop.scheduledMillis() > 0L && stop.actualMillis() > 0L
                    ? Component.translatable("screen.jrm.scenario_complete.stop_detail", stopError, timing(stop))
                    : Component.translatable("screen.jrm.scenario_complete.stop_error", stopError);
        }

        @Override
        public Component getNarration() {
            return CommonComponents.joinForNarration(Component.literal(station), times, stopDetails);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            String stationName = font.width(station) <= rowWidth ? station : font.plainSubstrByWidth(station, rowWidth - font.width("...")) + "...";
            guiGraphics.drawString(font, stationName, x, y + 1, 0xFFFFFF, false);
            guiGraphics.drawString(font, times, x, y + 12, 0xAAAAAA, false);
            guiGraphics.drawString(font, stopDetails, x, y + 23, 0xAAAAAA, false);
        }
    }
}
