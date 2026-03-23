package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailNetworkRegistry extends SavedData {
    private static final String dataName = "jrm_rail_network";
    private static final Map<ResourceKey<Level>, RailNetworkRegistry> clientRegistryByDimension = new HashMap<>();
    private static final ResourceLocation defaultModelId = ResourceLocation.fromNamespaceAndPath("jrm", "default");

    private final Map<Long, SegmentData> segmentDataByKey = new HashMap<>();
    private final Map<BlockPos, Set<Long>> segmentKeysByNode = new HashMap<>();

    public static RailNetworkRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailNetworkRegistry::new, RailNetworkRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new RailNetworkRegistry());
    }

    public void refreshNode(Level level, BlockPos nodePos) {
        removeNode(nodePos);

        if (level == null) {
            setDirty();
            return;
        }

        BlockEntity blockEntity = level.getBlockEntity(nodePos);
        if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
            setDirty();
            return;
        }

        for (BlockPos otherPos : railNode.getLinkPositions()) {
            BlockEntity otherBlockEntity = level.getBlockEntity(otherPos);
            if (!(otherBlockEntity instanceof RailNodeBlockEntity otherNode)) {
                continue;
            }

            if (!otherNode.hasLink(nodePos)) {
                continue;
            }

            SegmentData segmentData = createSegmentData(level, nodePos, otherPos);
            if (segmentData != null) {
                putSegment(segmentData);
            }
        }

        setDirty();
    }

    public void refreshSegment(Level level, BlockPos startPos, BlockPos endPos) {
        removeSegment(startPos, endPos);

        SegmentData segmentData = createSegmentData(level, startPos, endPos);
        if (segmentData != null) {
            putSegment(segmentData);
        }

        setDirty();
    }

    public void removeSegment(BlockPos startPos, BlockPos endPos) {
        long key = RailSegmentIndex.pairKey(startPos, endPos);
        SegmentData removed = segmentDataByKey.remove(key);
        if (removed == null) {
            return;
        }

        removeKey(removed.startPos(), key);
        removeKey(removed.endPos(), key);
        setDirty();
    }

    public void removeNode(BlockPos nodePos) {
        Set<Long> keys = segmentKeysByNode.remove(nodePos);
        if (keys == null || keys.isEmpty()) {
            return;
        }

        for (Long key : List.copyOf(keys)) {
            SegmentData removed = segmentDataByKey.remove(key);
            if (removed == null) {
                continue;
            }

            removeKey(removed.startPos(), key);
            removeKey(removed.endPos(), key);
        }

        setDirty();
    }

    public RailSegment createSegment(BlockPos startPos, BlockPos endPos) {
        SegmentData segmentData = segmentDataByKey.get(RailSegmentIndex.pairKey(startPos, endPos));
        if (segmentData == null) {
            return null;
        }

        if (segmentData.startPos().equals(startPos) && segmentData.endPos().equals(endPos)) {
            return segmentData.toSegment();
        }

        if (segmentData.startPos().equals(endPos) && segmentData.endPos().equals(startPos)) {
            return segmentData.toReversedSegment();
        }

        return null;
    }

    public List<RailSegment> getSegments(BlockPos nodePos) {
        Set<Long> keys = segmentKeysByNode.get(nodePos);
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }

        List<RailSegment> segments = new ArrayList<>(keys.size());
        for (Long key : keys) {
            SegmentData segmentData = segmentDataByKey.get(key);
            if (segmentData != null) {
                segments.add(segmentData.toSegment());
            }
        }

        return segments;
    }

    public List<RailSegment> allSegments() {
        if (segmentDataByKey.isEmpty()) {
            return List.of();
        }

        List<RailSegment> segments = new ArrayList<>(segmentDataByKey.size());
        for (SegmentData segmentData : segmentDataByKey.values()) {
            segments.add(segmentData.toSegment());
        }

        return segments;
    }

    public ResourceLocation getModelId(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        return segmentData == null ? defaultModelId : segmentData.modelId();
    }

    public double getRailHeight(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        return segmentData == null ? RailConfig.defaultRailHeight() : segmentData.railHeight();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag segments = new ListTag();
        for (SegmentData segmentData : segmentDataByKey.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Start", segmentData.startPos().asLong());
            entry.putLong("End", segmentData.endPos().asLong());
            entry.putString("StartFacing", segmentData.startFacing().getName());
            entry.putString("EndFacing", segmentData.endFacing().getName());
            entry.putString("ModelId", segmentData.modelId().toString());
            entry.putDouble("RailHeight", segmentData.railHeight());
            segments.add(entry);
        }

        tag.put("Segments", segments);
        return tag;
    }

    private static RailNetworkRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        RailNetworkRegistry registry = new RailNetworkRegistry();
        ListTag segments = tag.getList("Segments", Tag.TAG_COMPOUND);
        for (int i = 0; i < segments.size(); i++) {
            CompoundTag entry = segments.getCompound(i);
            BlockPos startPos = BlockPos.of(entry.getLong("Start"));
            BlockPos endPos = BlockPos.of(entry.getLong("End"));
            Direction startFacing = Direction.byName(entry.getString("StartFacing"));
            Direction endFacing = Direction.byName(entry.getString("EndFacing"));
            ResourceLocation modelId = ResourceLocation.tryParse(entry.getString("ModelId"));
            double railHeight = entry.contains("RailHeight") ? entry.getDouble("RailHeight") : RailConfig.defaultRailHeight();
            if (startFacing == null || endFacing == null) {
                continue;
            }

            registry.putSegment(new SegmentData(startPos, endPos, startFacing, endFacing, modelId == null ? defaultModelId : modelId, railHeight));
        }

        return registry;
    }

    private void putSegment(SegmentData segmentData) {
        long key = RailSegmentIndex.pairKey(segmentData.startPos(), segmentData.endPos());
        SegmentData previous = segmentDataByKey.put(key, segmentData);
        if (previous != null) {
            removeKey(previous.startPos(), key);
            removeKey(previous.endPos(), key);
        }

        segmentKeysByNode.computeIfAbsent(segmentData.startPos(), ignored -> new HashSet<>()).add(key);
        segmentKeysByNode.computeIfAbsent(segmentData.endPos(), ignored -> new HashSet<>()).add(key);
    }

    private void removeKey(BlockPos nodePos, long key) {
        Set<Long> keys = segmentKeysByNode.get(nodePos);
        if (keys == null) {
            return;
        }

        keys.remove(key);
        if (keys.isEmpty()) {
            segmentKeysByNode.remove(nodePos);
        }
    }

    private SegmentData getSegmentData(RailSegment railSegment) {
        if (railSegment == null) {
            return null;
        }

        return segmentDataByKey.get(RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
    }

    private static SegmentData createSegmentData(Level level, BlockPos startPos, BlockPos endPos) {
        if (level == null) {
            return null;
        }

        BlockState startState = level.getBlockState(startPos);
        BlockState endState = level.getBlockState(endPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            return null;
        }

        BlockEntity startEntity = level.getBlockEntity(startPos);
        BlockEntity endEntity = level.getBlockEntity(endPos);
        if (!(startEntity instanceof RailNodeBlockEntity startNode) || !(endEntity instanceof RailNodeBlockEntity endNode)) {
            return null;
        }

        if (!startNode.hasLink(endPos) || !endNode.hasLink(startPos)) {
            return null;
        }

        Direction startFacing = startState.getValue(RailNodeBlock.facing);
        Direction endFacing = endState.getValue(RailNodeBlock.facing).getOpposite();
        ResourceLocation modelId = startNode.getLinkModelId(endPos);
        if (modelId == null) {
            modelId = defaultModelId;
        }

        double railHeight = startNode.getLinkRailHeight(endPos);
        if (startPos.asLong() <= endPos.asLong()) {
            return new SegmentData(startPos, endPos, startFacing, endFacing, modelId, railHeight);
        }

        return new SegmentData(endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite(), modelId, railHeight);
    }

    private record SegmentData(BlockPos startPos, BlockPos endPos, Direction startFacing, Direction endFacing, ResourceLocation modelId, double railHeight) {
        private RailSegment toSegment() {
            return new RailSegment(startPos, endPos, startFacing, endFacing);
        }

        private RailSegment toReversedSegment() {
            return new RailSegment(endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite());
        }
    }
}
