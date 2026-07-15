package com.dooji.trace;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class TraceScene {
    private final List<SceneBlock> blocks = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private int duration;
    private int time;

    public TraceScene pointAt(Vec3 target, Component message) {
        steps.add(new Step(duration, message, target));
        return this;
    }

    public TraceScene placeBlock(BlockPos blockPos, BlockState state, Component message) {
        blocks.add(new SceneBlock(duration, blockPos, state));
        pointAt(blockPos.getCenter(), message);
        return this;
    }

    public TraceScene idle(int ticks) {
        duration += ticks;
        return this;
    }

    public void tick() {
        if (time < duration) {
            time++;
        }
    }

    public void replay() {
        time = 0;
    }

    public boolean isFinished() {
        return time >= duration;
    }

    public int time() {
        return time;
    }

    public List<SceneBlock> blocks() {
        return blocks;
    }

    public Component currentMessage() {
        return currentStep().message();
    }

    public Vec3 currentTarget() {
        return currentStep().target();
    }

    public float currentStepRemaining() {
        Step currentStep = currentStep();
        int nextStepTime = duration;
        for (Step step : steps) {
            if (step.time() > currentStep.time()) {
                nextStepTime = step.time();
                break;
            }
        }

        return nextStepTime == currentStep.time() ? 0 : (float) (nextStepTime - time) / (nextStepTime - currentStep.time());
    }

    public Vec3 cameraFocus() {
        return Vec3.ZERO;
    }

    public float cameraZoom() {
        return 1.0f;
    }

    public float sceneScale(int width, int height) {
        return Math.min(width / 7.0f, height / 5.0f);
    }

    public Vec2 instructionTarget(int x, int y, int width, int height, Vec2 sceneTarget) {
        return sceneTarget;
    }

    protected int duration() {
        return duration;
    }

    protected void render(GuiGraphics guiGraphics) {
    }

    protected void renderGui(GuiGraphics guiGraphics, int x, int y, int width, int height, float partialTick) {
    }

    protected void renderEntityBlock(GuiGraphics guiGraphics, SceneBlock block) {
    }

    private Step currentStep() {
        if (steps.isEmpty()) {
            return new Step(0, Component.empty(), Vec3.ZERO);
        }

        Step currentStep = steps.getFirst();
        for (Step step : steps) {
            if (step.time() > time) {
                break;
            }

            currentStep = step;
        }

        return currentStep;
    }

    private record Step(int time, Component message, Vec3 target) {}
    public record SceneBlock(int time, BlockPos blockPos, BlockState state) {}
}
