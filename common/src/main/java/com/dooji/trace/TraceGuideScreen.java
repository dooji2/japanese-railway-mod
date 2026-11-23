package com.dooji.trace;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class TraceGuideScreen extends Screen {
    private final Screen parent;
    private final TraceGuide guide;
    private final Component replay;
    private TraceScene scene;
    private Button replayButton;
    private Button backButton;
    private Vec3 cameraFocus;
    private float cameraZoom;

    public TraceGuideScreen(Screen parent, TraceGuide guide, Component replay) {
        super(guide.title());
        this.parent = parent;
        this.guide = guide;
        this.replay = replay;
    }

    @Override
    protected void init() {
        if (scene == null) {
            startScene();
        }

        replayButton = addRenderableWidget(Button.builder(replay, button -> {
            startScene();
            updateButtons();
        })
                .bounds(width / 2 - 154, height - 28, 150, 20)
                .build());
        backButton = addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(width / 2 - 75, height - 28, 150, 20)
                .build());
        updateButtons();
    }

    private void startScene() {
        scene = guide.sceneFactory().get();
        scene.runActions();
        cameraFocus = scene.cameraFocus();
        cameraZoom = scene.cameraZoom();
    }

    @Override
    public void tick() {
        super.tick();
        scene.tick();
        cameraFocus = cameraFocus.lerp(scene.cameraFocus(), 0.05);
        cameraZoom = Mth.lerp(0.05f, cameraZoom, scene.cameraZoom());
        updateButtons();
    }

    private void updateButtons() {
        replayButton.visible = scene.isFinished();
        backButton.setX(scene.isFinished() ? width / 2 + 4 : width / 2 - 75);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int sceneAreaTop = 24;
        int sceneAreaHeight = Math.max(1, height - 60);
        Screen screen = scene.screen();
        Vec2 target;
        if (screen == null) {
            int sceneWidth = Math.max(1, Math.min(240, width - 32));
            int sceneX = width / 2 - sceneWidth / 2;
            int sceneHeight = Math.min(150, sceneAreaHeight);
            int sceneY = sceneAreaTop + (sceneAreaHeight - sceneHeight) / 2;

            renderBackground(guiGraphics, mouseX, mouseY, partialTick);
            target = TraceRenderer.render(guiGraphics, scene, sceneX, sceneY, sceneWidth, sceneHeight, cameraFocus, cameraZoom);
        } else {
            if (screen.width != width || screen.height != height) {
                screen.init(minecraft, width, height);
            }

            screen.render(guiGraphics, -1, -1, partialTick);
            target = new Vec2(width / 2.0F, height / 2.0F);
        }

        RenderSystem.disableDepthTest();
        target = scene.renderGui(guiGraphics, 8, sceneAreaTop, Math.max(1, width - 16), sceneAreaHeight, partialTick, target);
        guiGraphics.flush();
        replayButton.render(guiGraphics, mouseX, mouseY, partialTick);
        backButton.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        if (!scene.currentMessage().getString().isEmpty()) {
            renderInstruction(guiGraphics, target, scene.currentMessage(), scene.currentStepRemaining());
        }

        guiGraphics.flush();
        RenderSystem.enableDepthTest();
    }

    private void renderInstruction(GuiGraphics guiGraphics, Vec2 target, Component text, float remaining) {
        int maxTextWidth = Math.max(1, Math.min(150, width / 2 - 24));
        List<FormattedCharSequence> lines = font.split(text, maxTextWidth);
        int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
        int tooltipWidth = textWidth + 12;
        int tooltipHeight = lines.size() * font.lineHeight + 10;
        boolean right = target.x < width / 2.0f;
        int tooltipX = right ? (int) target.x + 28 : (int) target.x - tooltipWidth - 28;
        int targetY = (int) target.y;
        int tooltipY = Mth.clamp(targetY < 48 ? targetY + 16 : targetY - tooltipHeight / 2, 28, Math.max(28, height - tooltipHeight - 40));
        tooltipX = Mth.clamp(tooltipX, 8, Math.max(8, width - tooltipWidth - 8));
        int lineEndX = right ? tooltipX : tooltipX + tooltipWidth;
        int lineY = tooltipY + tooltipHeight / 2;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, 400.0F);
        guiGraphics.fill(tooltipX - 1, tooltipY - 1, tooltipX + tooltipWidth + 1, tooltipY + tooltipHeight + 1, 0xFF374451);
        guiGraphics.fill(tooltipX, tooltipY, tooltipX + tooltipWidth, tooltipY + tooltipHeight, 0xE61B2229);
        drawInstructionLine(guiGraphics, target, lineEndX, lineY);
        for (int line = 0; line < lines.size(); line++) {
            guiGraphics.drawString(font, lines.get(line), tooltipX + 6, tooltipY + 5 + line * font.lineHeight, 0xFFFFFF, false);
        }

        guiGraphics.fill(tooltipX + 1, tooltipY + tooltipHeight - 2, tooltipX + tooltipWidth - 1, tooltipY + tooltipHeight - 1, 0xFF20272E);
        guiGraphics.fill(tooltipX + 1, tooltipY + tooltipHeight - 2, tooltipX + 1 + (int) ((tooltipWidth - 2) * remaining), tooltipY + tooltipHeight - 1, 0xFF374451);
        guiGraphics.pose().popPose();
    }

    private void drawInstructionLine(GuiGraphics guiGraphics, Vec2 target, int lineEndX, int lineEndY) {
        int targetX = (int) target.x;
        int targetY = (int) target.y;
        int elbowX = targetX < lineEndX ? lineEndX - 8 : lineEndX + 8;

        guiGraphics.fill(targetX - 2, targetY - 2, targetX + 3, targetY + 3, 0xFF5C7185);
        guiGraphics.fill(Math.min(targetX, elbowX), targetY, Math.max(targetX, elbowX), targetY + 2, 0xFF5C7185);
        guiGraphics.fill(elbowX, Math.min(targetY, lineEndY), elbowX + 2, Math.max(targetY, lineEndY), 0xFF5C7185);
        guiGraphics.fill(Math.min(elbowX, lineEndX), lineEndY, Math.max(elbowX, lineEndX), lineEndY + 2, 0xFF5C7185);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
