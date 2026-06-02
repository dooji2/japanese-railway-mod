package com.dooji.jrm.client.scenario;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

public class ScenarioCreateScreen extends Screen {
    private final Screen parent;
    private final String levelId;
    private final Path routeRoot;
    private ScenarioWorldCreationTab form;

    public ScenarioCreateScreen(Screen parent, String levelId, Path routeRoot) {
        super(Component.translatable("screen.jrm.create_scenario.title"));
        this.parent = parent;
        this.levelId = levelId;
        this.routeRoot = routeRoot.toAbsolutePath().normalize();
    }

    @Override
    protected void init() {
        form = new ScenarioWorldCreationTab(font, false);
        form.doLayout(new ScreenRectangle(0, 52, width, height - 104));
        form.visitChildren(this::addRenderableWidget);

        addRenderableWidget(Button.builder(Component.translatable("screen.jrm.create_scenario.create"), button -> createScenario())
                .bounds(width / 2 - 154, height - 28, 150, 20)
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(width / 2 + 4, height - 28, 150, 20)
                .build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 20, 0xFFFFFF);
    }

    private void createScenario() {
        String title = form.title();
        if (title.isBlank()) {
            title = Component.translatable("screen.jrm.create_scenario.default_title").getString();
        }

        ScenarioWorldMetadata.createScenario(routeRoot, new ScenarioWorldMetadata.Metadata(
                true,
                false,
                false,
                form.startSeconds(),
                title,
                form.description()
        ), form.iconPath());

        minecraft.forceSetScreen(new GenericMessageScreen(Component.translatable("selectWorld.data_read")));
        minecraft.createWorldOpenFlows().openWorld(levelId, () -> minecraft.setScreen(parent));
    }
}
