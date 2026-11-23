package com.dooji.jrm.rail;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.RailSegmentsPushManager;
import com.dooji.jrm.network.ScriptSync;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class RailNetworkRegistry extends SavedData {
    private static final String dataName = "jrm_rail_network";
    private static final Map<ResourceKey<Level>, RailNetworkRegistry> clientRegistryByDimension = new HashMap<>();
    private static final ResourceLocation defaultModelId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "default");

    private long revision;
    private final Map<ConnectionQuery, List<RailSegment>> connectionsByQuery = new HashMap<>();
    private final Map<Long, SegmentData> segmentDataByKey = new HashMap<>();
    private final Map<BlockPos, Set<Long>> segmentKeysByNode = new HashMap<>();
    private final Map<BlockPos, JunctionData> junctionDataByNode = new HashMap<>();
    private final Map<Long, RailGeometry.RailCant> cantBySegmentKey = new HashMap<>();
    private final Map<Long, Double> segmentLengthByKey = new HashMap<>();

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

        refreshJunction(level, nodePos);
        setDirty();
        ScenarioMapPushManager.markStaticDirty(level);
        RailSegmentsPushManager.markDirty(level);
    }

    public void refreshSegment(Level level, BlockPos startPos, BlockPos endPos) {
        removeSegment(startPos, endPos);

        SegmentData segmentData = createSegmentData(level, startPos, endPos);
        if (segmentData != null) {
            putSegment(segmentData);
        }

        setDirty();
        ScenarioMapPushManager.markStaticDirty(level);
        RailSegmentsPushManager.markDirty(level);
    }

    public void removeSegment(BlockPos startPos, BlockPos endPos) {
        long key = RailSegmentIndex.pairKey(startPos, endPos);
        SegmentData removed = segmentDataByKey.remove(key);
        if (removed == null) {
            return;
        }

        revision++;
        connectionsByQuery.clear();
        removeKey(removed.startPos(), key);
        removeKey(removed.endPos(), key);
        cantBySegmentKey.clear();
        segmentLengthByKey.remove(key);
        setDirty();
    }

    public void removeNode(BlockPos nodePos) {
        Set<Long> keys = segmentKeysByNode.remove(nodePos);
        JunctionData removedJunction = junctionDataByNode.remove(nodePos);
        if (keys == null || keys.isEmpty()) {
            if (removedJunction != null) {
                revision++;
                setDirty();
            }
            return;
        }

        revision++;
        connectionsByQuery.clear();
        for (Long key : List.copyOf(keys)) {
            SegmentData removed = segmentDataByKey.remove(key);
            if (removed == null) {
                continue;
            }

            segmentLengthByKey.remove(key);
            removeKey(removed.startPos(), key);
            removeKey(removed.endPos(), key);
        }

        cantBySegmentKey.clear();
        setDirty();
    }

    public long revision() {
        return revision;
    }

    List<RailSegment> indexedConnections(Level level, BlockPos nodePos, RailSegment ignoredSegment) {
        ConnectionQuery query = new ConnectionQuery(nodePos.immutable(), ignoredSegment);
        List<RailSegment> connections = connectionsByQuery.get(query);
        if (connections != null) {
            return connections;
        }

        connections = RailGraph.getConnectionsNearbyFromIndex(level, nodePos, ignoredSegment);
        if (connections.isEmpty()) {
            return connections;
        }

        for (RailSegment segment : connections) {
            if (!segment.equals(createSegment(segment.startPos(), segment.endPos()))) {
                return connections;
            }
        }

        if (connectionsByQuery.size() >= 8192) {
            connectionsByQuery.clear();
        }

        connections = List.copyOf(connections);
        connectionsByQuery.put(query, connections);
        return connections;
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

    public List<RailSegment> getSegments(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        if (segmentDataByKey.isEmpty()) {
            return List.of();
        }

        List<RailSegment> segments = new ArrayList<>();
        for (SegmentData segmentData : segmentDataByKey.values()) {
            int segmentMinX = Math.min(segmentData.startPos().getX(), segmentData.endPos().getX());
            int segmentMaxX = Math.max(segmentData.startPos().getX(), segmentData.endPos().getX());
            int segmentMinY = Math.min(segmentData.startPos().getY(), segmentData.endPos().getY());
            int segmentMaxY = Math.max(segmentData.startPos().getY(), segmentData.endPos().getY());
            int segmentMinZ = Math.min(segmentData.startPos().getZ(), segmentData.endPos().getZ());
            int segmentMaxZ = Math.max(segmentData.startPos().getZ(), segmentData.endPos().getZ());
            if (segmentMaxX < minX || segmentMinX > maxX || segmentMaxY < minY || segmentMinY > maxY || segmentMaxZ < minZ || segmentMinZ > maxZ) {
                continue;
            }

            segments.add(segmentData.toSegment());
        }

        return segments;
    }

    boolean hasSegments() {
        return !segmentDataByKey.isEmpty();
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

    boolean hasIndexedJunction(BlockPos nodePos) {
        return junctionDataByNode.containsKey(nodePos);
    }

    public JunctionState junctionState(Level level, BlockPos nodePos) {
        if (level != null && level.isClientSide) {
            JunctionData syncedJunction = junctionDataByNode.get(nodePos);
            if (syncedJunction != null) {
                return syncedJunction.toState(nodePos);
            }
        }

        refreshJunction(level, nodePos);
        JunctionData junctionData = junctionDataByNode.get(nodePos);
        return junctionData == null ? null : junctionData.toState(nodePos);
    }

    public void syncJunctionInput(Level level, BlockPos nodePos) {
        JunctionData previousJunction = junctionDataByNode.get(nodePos);
        refreshJunction(level, nodePos);
        ScenarioMapPushManager.markDirty(level);
        JunctionData nextJunction = junctionDataByNode.get(nodePos);
        if (level instanceof ServerLevel serverLevel && !Objects.equals(previousJunction, nextJunction)) {
            ScriptSync.broadcastTrack(serverLevel);
        }
    }

    public List<JunctionState> junctions(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        if (junctionDataByNode.isEmpty()) {
            return List.of();
        }

        List<JunctionState> junctions = new ArrayList<>();
        for (Map.Entry<BlockPos, JunctionData> entry : junctionDataByNode.entrySet()) {
            BlockPos nodePos = entry.getKey();
            if (nodePos.getX() < minX || nodePos.getX() > maxX || nodePos.getY() < minY || nodePos.getY() > maxY || nodePos.getZ() < minZ || nodePos.getZ() > maxZ) {
                continue;
            }

            junctions.add(entry.getValue().toState(nodePos));
        }

        return junctions;
    }

    public List<JunctionState> allJunctions() {
        if (junctionDataByNode.isEmpty()) {
            return List.of();
        }

        List<JunctionState> junctions = new ArrayList<>(junctionDataByNode.size());
        for (Map.Entry<BlockPos, JunctionData> entry : junctionDataByNode.entrySet()) {
            junctions.add(entry.getValue().toState(entry.getKey()));
        }

        return junctions;
    }

    public void setJunctionStates(List<JunctionState> junctionStates) {
        junctionDataByNode.clear();
        for (JunctionState junctionState : junctionStates) {
            junctionDataByNode.put(junctionState.nodePos(), new JunctionData(junctionState.facing(), junctionState.divergingSelected(), true));
        }

        setDirty();
    }

    public void setJunctionOverride(Level level, BlockPos nodePos, boolean divergingSelected) {
        refreshJunction(level, nodePos);
        JunctionData junctionData = junctionDataByNode.get(nodePos);
        if (junctionData == null) {
            return;
        }

        JunctionData next = new JunctionData(junctionData.facing(), divergingSelected, true);
        if (Objects.equals(junctionData, next)) {
            return;
        }

        junctionDataByNode.put(nodePos, next);
        setDirty();
        ScenarioMapPushManager.markDirty(level);
        if (level instanceof ServerLevel serverLevel) {
            ScriptSync.broadcastTrack(serverLevel);
        }
    }

    public void clearJunctionOverride(Level level, BlockPos nodePos) {
        JunctionData previousJunction = junctionDataByNode.get(nodePos);
        JunctionData junctionData = junctionDataByNode.get(nodePos);
        if (junctionData == null || !junctionData.overrideSelection()) {
            refreshJunction(level, nodePos);
            if (level instanceof ServerLevel serverLevel && !Objects.equals(previousJunction, junctionDataByNode.get(nodePos))) {
                ScriptSync.broadcastTrack(serverLevel);
            }
            return;
        }

        junctionDataByNode.put(nodePos, new JunctionData(junctionData.facing(), junctionData.divergingSelected(), false));
        refreshJunction(level, nodePos);
        if (level instanceof ServerLevel serverLevel && !Objects.equals(previousJunction, junctionDataByNode.get(nodePos))) {
            ScriptSync.broadcastTrack(serverLevel);
        }
    }

    public ResourceLocation getModelId(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        return segmentData == null ? defaultModelId : segmentData.modelId();
    }

    public double getRailHeight(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        return segmentData == null ? RailConfig.defaultRailHeight() : segmentData.railHeight();
    }

    public boolean isElectrified(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        return segmentData != null && segmentData.electrified();
    }

    public RailGeometry.RailCant getCant(RailSegment railSegment) {
        SegmentData segmentData = getSegmentData(railSegment);
        if (segmentData == null) {
            return null;
        }

        long key = RailSegmentIndex.pairKey(segmentData.startPos(), segmentData.endPos());
        RailGeometry.RailCant cant = cantBySegmentKey.computeIfAbsent(key, ignored -> resolveCant(segmentData));
        return segmentData.startPos().equals(railSegment.startPos()) ? cant : cant.reversed();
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
            entry.putDouble("Gauge", segmentData.gauge());
            entry.putBoolean("Electrified", segmentData.electrified());
            entry.putDouble("Cant", segmentData.cant());
            segments.add(entry);
        }

        tag.put("Segments", segments);
        ListTag junctions = new ListTag();
        for (Map.Entry<BlockPos, JunctionData> entry : junctionDataByNode.entrySet()) {
            CompoundTag junctionTag = new CompoundTag();
            junctionTag.putLong("Pos", entry.getKey().asLong());
            junctionTag.putString("Facing", entry.getValue().facing().getName());
            junctionTag.putBoolean("DivergingSelected", entry.getValue().divergingSelected());
            junctionTag.putBoolean("OverrideSelection", entry.getValue().overrideSelection());
            junctions.add(junctionTag);
        }

        tag.put("Junctions", junctions);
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
            double railHeight = entry.getDouble("RailHeight");
            double gauge = entry.contains("Gauge") ? entry.getDouble("Gauge") : RailConfig.defaultGauge();
            boolean electrified = entry.getBoolean("Electrified");
            double cant = entry.getDouble("Cant");
            RailGeometry.RailCant railCant = new RailGeometry.RailCant(cant, cant, cant, gauge);
            if (startFacing == null || endFacing == null) {
                continue;
            }

            registry.putSegment(new SegmentData(
                    startPos, endPos, startFacing, endFacing,
                    modelId == null ? defaultModelId : modelId,
                    railHeight, railCant.gauge(), electrified, railCant.target()
            ));
        }

        ListTag junctions = tag.getList("Junctions", Tag.TAG_COMPOUND);
        for (int i = 0; i < junctions.size(); i++) {
            CompoundTag entry = junctions.getCompound(i);
            Direction facing = Direction.byName(entry.getString("Facing"));
            if (facing == null) {
                continue;
            }

            registry.junctionDataByNode.put(BlockPos.of(entry.getLong("Pos")), new JunctionData(facing, entry.getBoolean("DivergingSelected"), entry.getBoolean("OverrideSelection")));
        }

        return registry;
    }

    private void putSegment(SegmentData segmentData) {
        long key = RailSegmentIndex.pairKey(segmentData.startPos(), segmentData.endPos());
        SegmentData previous = segmentDataByKey.put(key, segmentData);
        revision++;
        connectionsByQuery.clear();
        if (previous != null) {
            removeKey(previous.startPos(), key);
            removeKey(previous.endPos(), key);
        }

        segmentKeysByNode.computeIfAbsent(segmentData.startPos(), ignored -> new HashSet<>()).add(key);
        segmentKeysByNode.computeIfAbsent(segmentData.endPos(), ignored -> new HashSet<>()).add(key);
        cantBySegmentKey.clear();
        segmentLengthByKey.remove(key);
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

    private RailGeometry.RailCant resolveCant(SegmentData segmentData) {
        double cant = segmentData.cant();
        if (cant != 0.0) {
            return new RailGeometry.RailCant(cant, cant, cant, segmentData.gauge());
        }

        RailSegment railSegment = segmentData.toSegment();
        return new RailGeometry.RailCant(findCant(railSegment, true), 0.0, findCant(railSegment, false), segmentData.gauge());
    }

    private double findCant(RailSegment railSegment, boolean start) {
        double distance = 0.0;
        BlockPos nodePos = start ? railSegment.startPos() : railSegment.endPos();

        for (int hop = 0; hop < segmentDataByKey.size() * 2 && distance * RailGeometry.cantRate < RailGeometry.maxCant; hop++) {
            SegmentData connectedData = findConnection(nodePos, railSegment);
            if (connectedData == null) {
                return 0.0;
            }

            RailSegment connectedSegment = connectedData.toSegment();
            double cant = connectedData.cant();
            boolean entersAtStart = connectedSegment.startPos().distManhattan(nodePos) <= 1;
            if (start == entersAtStart) {
                cant = -cant;
            }

            if (cant != 0.0) {
                return Math.copySign(Math.max(0.0, Math.abs(cant) - distance * RailGeometry.cantRate), cant);
            }

            long key = RailSegmentIndex.pairKey(connectedSegment.startPos(), connectedSegment.endPos());
            distance += segmentLengthByKey.computeIfAbsent(key, ignored -> RailTrace.build(connectedSegment, RailTrace.sampleCount(connectedSegment)).length());
            nodePos = entersAtStart ? connectedSegment.endPos() : connectedSegment.startPos();
            railSegment = connectedSegment;
        }

        return 0.0;
    }

    private SegmentData findConnection(BlockPos nodePos, RailSegment railSegment) {
        Set<Long> connectedKeys = new HashSet<>();
        Set<Long> nodeKeys = segmentKeysByNode.get(nodePos);
        if (nodeKeys != null) {
            connectedKeys.addAll(nodeKeys);
        }

        for (Direction direction : Direction.values()) {
            nodeKeys = segmentKeysByNode.get(nodePos.relative(direction));
            if (nodeKeys != null) {
                connectedKeys.addAll(nodeKeys);
            }
        }

        connectedKeys.remove(RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
        if (connectedKeys.size() != 1) {
            return null;
        }

        return segmentDataByKey.get(connectedKeys.iterator().next());
    }

    private void refreshJunction(Level level, BlockPos nodePos) {
        if (level == null || !level.isLoaded(nodePos)) {
            return;
        }

        JunctionData previous = junctionDataByNode.get(nodePos);
        JunctionData next = null;
        BlockEntity blockEntity = level.getBlockEntity(nodePos);
        BlockState blockState = level.getBlockState(nodePos);
        if (blockEntity instanceof RailNodeBlockEntity railNode && blockState.getBlock() instanceof RailNodeBlock && railNode.getLinkPositions().size() > 1) {
            boolean divergingSelected = previous != null && previous.overrideSelection() ? previous.divergingSelected() : level.getBlockState(nodePos.below()).is(Blocks.REDSTONE_BLOCK);
            next = new JunctionData(blockState.getValue(RailNodeBlock.facing), divergingSelected, previous != null && previous.overrideSelection());
        }

        if (Objects.equals(previous, next)) {
            return;
        }

        if (previous == null || next == null || previous.facing() != next.facing()) {
            revision++;
        }

        if (next == null) {
            junctionDataByNode.remove(nodePos);
        } else {
            junctionDataByNode.put(nodePos, next);
        }

        setDirty();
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
        double gauge = startNode.getLinkGauge(endPos);
        boolean electrified = startNode.isLinkElectrified(endPos);
        double cant = startNode.getLinkCant(endPos);
        if (startPos.asLong() <= endPos.asLong()) {
            return new SegmentData(
                    startPos, endPos, startFacing, endFacing,
                    modelId, railHeight, gauge, electrified, cant
            );
        }

        return new SegmentData(
                endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite(),
                modelId, railHeight, gauge, electrified, -cant
        );
    }

    private record ConnectionQuery(BlockPos nodePos, RailSegment ignoredSegment) {}

    private record SegmentData(
            BlockPos startPos, BlockPos endPos, Direction startFacing, Direction endFacing,
            ResourceLocation modelId, double railHeight, double gauge, boolean electrified, double cant
    ) {
        private RailSegment toSegment() {
            return new RailSegment(startPos, endPos, startFacing, endFacing);
        }

        private RailSegment toReversedSegment() {
            return new RailSegment(endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite());
        }
    }

    public record JunctionState(BlockPos nodePos, Direction facing, boolean divergingSelected) {}

    private record JunctionData(Direction facing, boolean divergingSelected, boolean overrideSelection) {
        private JunctionState toState(BlockPos nodePos) {
            return new JunctionState(nodePos, facing, divergingSelected);
        }
    }
}
