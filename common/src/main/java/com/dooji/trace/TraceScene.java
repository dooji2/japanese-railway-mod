package com.dooji.trace;

import com.dooji.jrm.Constants;
import com.dooji.jrm.mixin.StructureTemplateAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Supplier;

public class TraceScene {
    private static final Step emptyStep = new Step(0, Component.empty(), Vec3.ZERO);
    private final Map<BlockPos, SceneBlock> blocks = new LinkedHashMap<>();
    private final TraceLevel level = new TraceLevel(this, Minecraft.getInstance().level);
    private final Queue<Action> actions = new ArrayDeque<>();
    private final List<Step> steps = new ArrayList<>();
    private Screen screen;
    private Supplier<Screen> pendingScreen;
    private int duration;
    private int time;
    private BlockLightEngine blockLight;

    public TraceScene pointAt(Vec3 target, Component message) {
        steps.add(new Step(duration, message, target));
        return this;
    }

    public TraceScene placeBlock(BlockPos blockPos, BlockState state, Component message) {
        placeBlock(blockPos, state);
        pointAt(blockPos.getCenter(), message);
        return this;
    }

    public void placeBlock(BlockPos blockPos, BlockState state) {
        BlockPos position = blockPos.immutable();
        addAction(() -> setBlock(position, state, null));
    }

    public void removeBlock(BlockPos blockPos) {
        placeBlock(blockPos, Blocks.AIR.defaultBlockState());
    }

    public void placeStructure(ResourceLocation id, BlockPos origin) {
        ResourceLocation path = id.withPath(name -> "structure/" + name + ".nbt");
        BlockPos position = origin.immutable();
        addAction(() -> {
            StructureTemplate template = new StructureTemplate();
            try (InputStream input = Minecraft.getInstance().getResourceManager().open(path)) {
                CompoundTag tag = NbtIo.readCompressed(input, NbtAccounter.unlimitedHeap());
                template.load(BuiltInRegistries.BLOCK.asLookup(), DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), tag, NbtUtils.getDataVersion(tag, 500)));
            } catch (Exception exception) {
                Constants.LOGGER.warn("Failed to load structure {}", path, exception);
                return;
            }

            List<StructureTemplate.Palette> palettes = ((StructureTemplateAccessor) template).getPalettes();
            if (palettes.isEmpty()) {
                return;
            }

            for (StructureTemplate.StructureBlockInfo block : palettes.getFirst().blocks()) {
                if (!block.state().is(Blocks.STRUCTURE_VOID)) {
                    setBlock(position.offset(block.pos()), block.state(), block.nbt());
                }
            }
        });
    }

    protected void setBlock(BlockPos blockPos, BlockState state, CompoundTag tag) {
        blockUpdated();
        BlockEntity previous = getBlockEntity(blockPos);
        if (previous != null) {
            previous.setRemoved();
        }

        if (state.isAir()) {
            blocks.remove(blockPos);
            return;
        }

        blockPos = blockPos.immutable();
        BlockEntity blockEntity = createBlockEntity(blockPos, state);
        if (blockEntity != null) {
            if (tag != null) {
                blockEntity.loadWithComponents(tag, level.registryAccess());
            }

            blockEntity.setLevel(level);
        }

        blocks.put(blockPos, new SceneBlock(blockPos, state, blockEntity));
    }

    public void addAction(Runnable action) {
        actions.add(new Action(duration, action));
    }

    public BlockState getBlockState(BlockPos blockPos) {
        SceneBlock block = blocks.get(blockPos);
        return block != null ? block.state() : Blocks.AIR.defaultBlockState();
    }

    public BlockEntity getBlockEntity(BlockPos blockPos) {
        SceneBlock block = blocks.get(blockPos);
        return block != null ? block.blockEntity() : null;
    }

    public void showScreen(Supplier<Screen> screen) {
        addAction(() -> pendingScreen = screen);
    }

    public void setDayTime(long dayTime) {
        addAction(() -> level.setDayTime(dayTime));
    }

    public int packedLight(BlockPos blockPos) {
        BlockState state = getBlockState(blockPos);
        int packedLight = LevelRenderer.getLightColor(level, state, blockPos);
        int light = LightTexture.block(packedLight);
        if (blockLight != null && light < 15 && state.isSolidRender(level, blockPos)) {
            for (Direction direction : Direction.values()) {
                light = Math.max(light, blockLight.getLightValue(blockPos.relative(direction)));
            }

            return LightTexture.pack(light, LightTexture.sky(packedLight));
        }

        return packedLight;
    }

    int blockLight(BlockPos blockPos) {
        return blockLight != null ? blockLight.getLightValue(blockPos) : 0;
    }

    public TraceScene idle(int ticks) {
        duration += ticks;
        return this;
    }

    public void tick() {
        if (time < duration) {
            time++;
            runActions();
        }
    }

    void runActions() {
        boolean changed = false;
        while (!actions.isEmpty() && actions.peek().time() <= time) {
            actions.remove().action().run();
            changed = true;
        }

        if (changed) {
            updateBlockLight();
            if (pendingScreen != null) {
                screen = pendingScreen.get();
                pendingScreen = null;
            }
        }
    }

    protected void blockUpdated() {}

    private void updateBlockLight() {
        blockLight = null;
        level.findBlockLightSources((blockPos, state) -> {
            if (blockLight == null) {
                blockLight = new BlockLightEngine(level);
            }

            blockLight.updateSectionStatus(SectionPos.of(blockPos), false);
            blockLight.setLightEnabled(new ChunkPos(blockPos), true);
            blockLight.checkBlock(blockPos);
        });

        if (blockLight != null) {
            blockLight.runLightUpdates();
        }
    }

    public boolean isFinished() {
        return time >= duration;
    }

    public int time() {
        return time;
    }

    Screen screen() {
        return screen;
    }

    public Level level() {
        return level;
    }

    protected Collection<SceneBlock> blocks() {
        return blocks.values();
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

    protected int duration() {
        return duration;
    }

    protected void render(GuiGraphics guiGraphics) {
    }

    protected Vec2 renderGui(GuiGraphics guiGraphics, int x, int y, int width, int height, float partialTick, Vec2 target) {
        return target;
    }

    protected BlockEntity createBlockEntity(BlockPos blockPos, BlockState state) {
        return state.getBlock() instanceof EntityBlock block ? block.newBlockEntity(blockPos, state) : null;
    }

    private Step currentStep() {
        Step currentStep = emptyStep;
        for (Step step : steps) {
            if (step.time() > time) {
                break;
            }

            currentStep = step;
        }

        return currentStep;
    }

    private record Step(int time, Component message, Vec3 target) {}
    private record Action(int time, Runnable action) {}
    protected record SceneBlock(BlockPos blockPos, BlockState placedState, BlockEntity blockEntity) {
        BlockState state() {
            return blockEntity != null ? blockEntity.getBlockState() : placedState;
        }
    }
}
