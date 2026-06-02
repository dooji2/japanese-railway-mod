package com.dooji.jrm.client.scenario;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class ScenarioRouteScreen extends Screen {
    private final Screen parent;
    private final String levelId;
    private final Path routeRoot;
    private EditBox searchBox;
    private ScenarioList list;
    private Button playButton;
    private Button deleteButton;

    public ScenarioRouteScreen(Screen parent, String levelId, String routeTitle, Path routeRoot) {
        super(Component.literal(routeTitle));
        this.parent = parent;
        this.levelId = levelId;
        this.routeRoot = routeRoot.toAbsolutePath().normalize();
    }

    @Override
    protected void init() {
        searchBox = new EditBox(font, width / 2 - 100, 22, 200, 20, searchBox, Component.translatable("selectWorld.search"));
        searchBox.setResponder(value -> list.updateFilter(value));
        addWidget(searchBox);

        list = addRenderableWidget(new ScenarioList(this, minecraft, width, height - 136, 48, searchBox.getValue()));
        playButton = addRenderableWidget(Button.builder(Component.translatable("selectWorld.select"), button -> {
                    ScenarioEntry entry = list.getSelected();
                    if (entry != null) {
                        play(entry);
                    }
                })
                .bounds(width / 2 - 154, height - 76, 150, 20)
                .build());
        addRenderableWidget(Button.builder(
                        Component.translatable("screen.jrm.create_scenario.title"),
                        button -> minecraft.setScreen(new ScenarioCreateScreen(this, levelId, routeRoot))
                )
                .bounds(width / 2 + 4, height - 76, 150, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.route_scenarios.edit_route"), button -> {
                    ScenarioWorldMetadata.selectScenario(routeRoot, "");
                    ScenarioWorldMetadata.writeRoute(routeRoot, ScenarioWorldMetadata.read(routeRoot).withPlayEnabled(false).withResetPending(true));
                    minecraft.forceSetScreen(new GenericMessageScreen(Component.translatable("selectWorld.data_read")));
                    minecraft.createWorldOpenFlows().openWorld(levelId, () -> minecraft.setScreen(this));
                })
                .bounds(width / 2 - 154, height - 52, 150, 20)
                .build());
        deleteButton = addRenderableWidget(Button.builder(
                        Component.translatable("selectWorld.delete"),
                        button -> deleteSelected()
                )
                .bounds(width / 2 + 4, height - 52, 150, 20)
                .build());
        addRenderableWidget(Button.builder(
                        CommonComponents.GUI_BACK,
                        button -> onClose()
                )
                .bounds(width / 2 - 75, height - 28, 150, 20)
                .build());
        updateButtonStatus();
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(searchBox);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        if (list != null) {
            list.children().forEach(ScenarioEntry::close);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        searchBox.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
    }

    private void play(ScenarioEntry entry) {
        ScenarioWorldMetadata.selectScenario(routeRoot, entry.scenario.id());
        minecraft.forceSetScreen(new GenericMessageScreen(Component.translatable("selectWorld.data_read")));
        minecraft.createWorldOpenFlows().openWorld(levelId, () -> minecraft.setScreen(this));
    }

    private void deleteSelected() {
        ScenarioEntry entry = list.getSelected();
        if (entry == null) {
            return;
        }

        minecraft.setScreen(new ConfirmScreen(
                value -> {
                    if (value) {
                        ScenarioWorldMetadata.deleteScenario(routeRoot, entry.scenario.id());
                        minecraft.setScreen(this);
                        list.updateFilter(searchBox.getValue());
                    } else {
                        minecraft.setScreen(this);
                    }
                },
                Component.translatable("screen.jrm.route_scenarios.delete.title"),
                Component.translatable("screen.jrm.route_scenarios.delete.message", scenarioTitle(entry.scenario)),
                Component.translatable("selectWorld.delete"),
                CommonComponents.GUI_CANCEL
        ));
    }

    private void updateButtonStatus() {
        if (playButton != null) {
            playButton.active = list.getSelected() != null;
        }
        if (deleteButton != null) {
            deleteButton.active = list.getSelected() != null;
        }
    }

    private static String scenarioTitle(ScenarioWorldMetadata.ScenarioEntry scenario) {
        return scenario.metadata().titleOr(Component.translatable("screen.jrm.route_scenarios.scenario", scenario.id()).getString());
    }

    private static String scenarioDescription(ScenarioWorldMetadata.ScenarioEntry scenario) {
        String description = scenario.metadata().description();
        return description.isBlank()
                ? Component.translatable("screen.jrm.world_list.scenario_no_description").getString()
                : description;
    }

    private static String fitScenarioRowText(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
    }

    private static final class ScenarioList extends ObjectSelectionList<ScenarioEntry> {
        private final ScenarioRouteScreen screen;

        private ScenarioList(ScenarioRouteScreen screen, Minecraft minecraft, int width, int height, int top, String filter) {
            super(minecraft, width, height, top, 36);
            this.screen = screen;
            updateFilter(filter);
        }

        private void updateFilter(String filter) {
            children().forEach(ScenarioEntry::close);
            clearEntries();
            filter = filter.toLowerCase(Locale.ROOT);
            setSelected(null);
            for (ScenarioWorldMetadata.ScenarioEntry scenario : ScenarioWorldMetadata.scenarios(screen.routeRoot)) {
                if (filter.isBlank()
                        || scenarioTitle(scenario).toLowerCase(Locale.ROOT).contains(filter)
                        || scenarioDescription(scenario).toLowerCase(Locale.ROOT).contains(filter)) {
                    addEntry(new ScenarioEntry(screen, scenario));
                }
            }
            screen.updateButtonStatus();
        }

        @Override
        public void setSelected(ScenarioEntry entry) {
            super.setSelected(entry);
            screen.updateButtonStatus();
        }

        @Override
        public int getRowWidth() {
            return Math.min(308, width - 40);
        }
    }

    private static final class ScenarioEntry extends ObjectSelectionList.Entry<ScenarioEntry> implements AutoCloseable {
        private final ScenarioRouteScreen screen;
        private final ScenarioWorldMetadata.ScenarioEntry scenario;
        private final FaviconTexture icon;
        private long lastClickTime;

        private ScenarioEntry(ScenarioRouteScreen screen, ScenarioWorldMetadata.ScenarioEntry scenario) {
            this.screen = screen;
            this.scenario = scenario;
            icon = FaviconTexture.forWorld(screen.minecraft.getTextureManager(), screen.levelId + "/" + scenario.id());
            loadIcon();
        }

        @Override
        public Component getNarration() {
            Component narration = CommonComponents.joinForNarration(
                    Component.literal(scenarioTitle(scenario)),
                    Component.literal(scenarioDescription(scenario)),
                    Component.translatable("screen.jrm.world_list.scenario_start_time", ScenarioWorldMetadata.clockText(scenario.metadata().startSeconds()))
            );

            return Component.translatable("narrator.select", narration);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int index, int y, int x, int rowWidth, int rowHeight, int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = screen.minecraft.font;
            int textX = x + 35;
            int textWidth = rowWidth - 35;
            guiGraphics.drawString(font, fitScenarioRowText(font, scenarioTitle(scenario), textWidth), textX, y + 1, 0xFFFFFF, false);
            guiGraphics.drawString(font, fitScenarioRowText(font, scenarioDescription(scenario), textWidth), textX, y + 12, 0x808080, false);
            guiGraphics.drawString(font, Component.translatable("screen.jrm.world_list.scenario_start_time", ScenarioWorldMetadata.clockText(scenario.metadata().startSeconds())), textX, y + 23, 0x808080, false);

            RenderSystem.enableBlend();
            guiGraphics.blit(icon.textureLocation(), x, y, 0.0F, 0.0F, 32, 32, 32, 32);
            RenderSystem.disableBlend();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            screen.list.setSelected(this);
            if (Util.getMillis() - lastClickTime < 250L || mouseX - screen.list.getRowLeft() <= 32.0D) {
                screen.play(this);
                return true;
            }

            lastClickTime = Util.getMillis();
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void close() {
            icon.close();
        }

        private void loadIcon() {
            if (!Files.isRegularFile(scenario.icon())) {
                icon.clear();
                return;
            }

            try (InputStream stream = Files.newInputStream(scenario.icon())) {
                icon.upload(NativeImage.read(stream));
            } catch (IOException | IllegalArgumentException exception) {
                icon.clear();
            }
        }
    }
}
