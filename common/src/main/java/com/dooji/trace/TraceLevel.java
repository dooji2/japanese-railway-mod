package com.dooji.trace;

import com.dooji.jrm.Constants;
import net.minecraft.client.multiplayer.ClientLevel.ClientLevelData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.Difficulty;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import java.util.List;
import java.util.function.BiConsumer;

final class TraceLevel extends Level implements LightChunk, LightChunkGetter {
    private static final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "trace"));
    private static final LevelEntityGetter<Entity> entities = new LevelEntityGetterAdapter<>(new EntityLookup<>(), new EntitySectionStorage<>(Entity.class, ignored -> Visibility.HIDDEN));
    private final TraceScene scene;
    private final FeatureFlagSet features;
    private final Holder<Biome> biome;
    private final TickRateManager tickRateManager = new TickRateManager();
    private final Scoreboard scoreboard = new Scoreboard();
    private boolean dayTimeSet;

    TraceLevel(TraceScene scene, Level source) {
        super(new ClientLevelData(Difficulty.NORMAL, false, true), dimension, source.registryAccess(),
                source.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(BuiltinDimensionTypes.OVERWORLD),
                () -> InactiveProfiler.INSTANCE, true, false, 0L, 0);
        this.scene = scene;
        features = source.enabledFeatures();
        biome = registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
    }

    void setDayTime(long dayTime) {
        ((ClientLevelData) levelData).setDayTime(dayTime);
        dayTimeSet = true;
        updateSkyBrightness();
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
        scene.blockUpdated();
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return scene.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public void playSeededSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed) {}

    @Override
    public void playSeededSound(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed) {}

    @Override
    public String gatherChunkSourceStats() {
        return "";
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return scene.getBlockEntity(pos);
    }

    @Override
    public boolean isLoaded(BlockPos pos) {
        return !isOutsideBuildHeight(pos);
    }

    @Override
    public Entity getEntity(int id) {
        return getEntities().get(id);
    }

    @Override
    public long getGameTime() {
        return scene.time();
    }

    @Override
    public TickRateManager tickRateManager() {
        return tickRateManager;
    }

    @Override
    public MapItemSavedData getMapData(MapId mapId) {
        return null;
    }

    @Override
    public void setMapData(MapId mapId, MapItemSavedData mapData) {
        throw new UnsupportedOperationException();
    }

    @Override
    public MapId getFreeMapId() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void destroyBlockProgress(int breakerId, BlockPos pos, int progress) {}

    @Override
    public Scoreboard getScoreboard() {
        return scoreboard;
    }

    @Override
    public RecipeManager getRecipeManager() {
        throw new UnsupportedOperationException();
    }

    @Override
    protected LevelEntityGetter<Entity> getEntities() {
        return entities;
    }

    @Override
    public PotionBrewing potionBrewing() {
        return PotionBrewing.EMPTY;
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public ChunkSource getChunkSource() {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return false;
    }

    @Override
    public void levelEvent(Player player, int type, BlockPos pos, int data) {}

    @Override
    public void gameEvent(Holder<GameEvent> gameEvent, Vec3 pos, GameEvent.Context context) {}

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z) {
        return biome;
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return biome;
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return features;
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return 1.0F;
    }

    @Override
    public int getBrightness(LightLayer lightType, BlockPos blockPos) {
        if (!dayTimeSet) {
            return 15;
        }

        return lightType == LightLayer.SKY ? 15 - getSkyDarken() : scene.blockLight(blockPos);
    }

    @Override
    public int getRawBrightness(BlockPos blockPos, int amount) {
        return Math.max(scene.blockLight(blockPos), 15 - amount);
    }

    @Override
    public boolean canSeeSky(BlockPos blockPos) {
        return true;
    }

    @Override
    public List<Player> players() {
        return List.of();
    }

    @Override
    public void findBlockLightSources(BiConsumer<BlockPos, BlockState> output) {
        for (TraceScene.SceneBlock block : scene.blocks()) {
            BlockState state = block.state();
            if (state.getLightEmission() > 0) {
                output.accept(block.blockPos(), state);
            }
        }
    }

    @Override
    public ChunkSkyLightSources getSkyLightSources() {
        throw new UnsupportedOperationException();
    }

    @Override
    public LightChunk getChunkForLighting(int chunkX, int chunkZ) {
        return this;
    }

    @Override
    public BlockGetter getLevel() {
        return this;
    }

    public void setDayTimeFraction(float dayTimeFraction) {}

    public float getDayTimeFraction() {
        return 0.0F;
    }

    public float getDayTimePerTick() {
        return -1.0F;
    }

    public void setDayTimePerTick(float dayTimePerTick) {}
}
