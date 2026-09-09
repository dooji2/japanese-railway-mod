package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailSegmentIndex extends SavedData {
    private static final String dataName = "jrm_rail_segments";
    private static final Map<ResourceKey<Level>, RailSegmentIndex> clientIndexByDimension = new HashMap<>();

    private final Map<Long, RailSegment> railSegmentByKey = new HashMap<>();
    private final Map<BlockPos, Set<Long>> railSegmentKeysByNode = new HashMap<>();
    private final List<NodePair> pendingPairs = new ArrayList<>();
    private boolean pendingResolved;
    private long railRevision = -1;
    private final Map<NearestQuery, List<RailSegment>> nearestCandidatesByQuery = new HashMap<>();

    public static RailSegmentIndex get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailSegmentIndex::new, RailSegmentIndex::load, DataFixTypes.LEVEL), dataName);
        }

        return clientIndexByDimension.computeIfAbsent(level.dimension(), key -> new RailSegmentIndex());
    }

    public RailHit findNearest(Level level, Vec3 target, double maxDistance) {
        resolvePending(level);

        List<RailSegment> syncedSegments = RailClientSegmentCache.allSegments(level);
        if (!syncedSegments.isEmpty()) {
            return findNearest(syncedSegments, target, maxDistance);
        }

        RailNetworkRegistry network = RailNetworkRegistry.get(level);
        if (level instanceof ServerLevel && network.hasSegments() && Math.abs(maxDistance) <= 32.0) {
            return findNearest(nearestCandidates(network, target, maxDistance), target, maxDistance);
        }

        List<RailSegment> allSegments = network.allSegments();
        if (!allSegments.isEmpty()) {
            return findNearest(allSegments, target, maxDistance);
        }

        if (railSegmentByKey.isEmpty()) {
            int radius = Math.max(1, (int) Math.ceil(maxDistance) + 2);
            RailHit fallbackHit = RailQuery.findNearest(level, target, radius, radius);
            if (fallbackHit == null) {
                return null;
            }

            if (fallbackHit.bestDistanceSquared() > maxDistance * maxDistance) {
                return null;
            }

            return fallbackHit;
        }

        return findNearest(railSegmentByKey.values(), target, maxDistance);
    }

    public List<RailHit> findWithin(Level level, Vec3 target, double maxDistance) {
        resolvePending(level);

        List<RailSegment> syncedSegments = RailClientSegmentCache.allSegments(level);
        if (!syncedSegments.isEmpty()) {
            return findWithin(syncedSegments, target, maxDistance);
        }

        List<RailSegment> allSegments = RailNetworkRegistry.get(level).allSegments();
        if (!allSegments.isEmpty()) {
            return findWithin(allSegments, target, maxDistance);
        }

        if (railSegmentByKey.isEmpty()) {
            int radius = Math.max(1, (int) Math.ceil(maxDistance) + 2);
            return findWithinFallback(level, target, maxDistance, radius, radius);
        }

        return findWithin(railSegmentByKey.values(), target, maxDistance);
    }

    private List<RailSegment> nearestCandidates(RailNetworkRegistry network, Vec3 target, double maxDistance) {
        long revision = network.revision();
        if (railRevision != revision || nearestCandidatesByQuery.size() >= 4096) {
            nearestCandidatesByQuery.clear();
            railRevision = revision;
        }

        BlockPos section = BlockPos.containing(target.x / 16.0, target.y / 16.0, target.z / 16.0);
        int radius = (int) Math.ceil(Math.abs(maxDistance));
        return nearestCandidatesByQuery.computeIfAbsent(new NearestQuery(section, radius), ignored -> {
            Vec3 center = new Vec3(section.getX() * 16.0 + 8.0, section.getY() * 16.0 + 8.0, section.getZ() * 16.0 + 8.0);
            double paddedRadius = radius + 8.0 * Math.sqrt(3.0) + 1.0e-7;
            double radiusSquared = paddedRadius * paddedRadius;
            return network.allSegments().stream().filter(segment -> RailGeometry.mayBeWithin(segment, center, radiusSquared)).toList();
        });
    }

    private static RailHit findNearest(Iterable<RailSegment> railSegments, Vec3 target, double maxDistance) {
        double bestDistanceSquared = maxDistance * maxDistance;
        RailHit bestHit = null;

        for (RailSegment railSegment : railSegments) {
            if (!RailGeometry.mayBeWithin(railSegment, target, bestDistanceSquared)) {
                continue;
            }

            RailTrace railTrace = RailTrace.cached(railSegment);
            RailHit railHit = railTrace.nearest(target);
            if (railHit.bestDistanceSquared() < bestDistanceSquared) {
                bestDistanceSquared = railHit.bestDistanceSquared();
                bestHit = railHit;
            }
        }

        return bestHit;
    }

    private static List<RailHit> findWithin(Iterable<RailSegment> railSegments, Vec3 target, double maxDistance) {
        double maxDistanceSquared = maxDistance * maxDistance;
        List<RailHit> hits = new ArrayList<>();

        for (RailSegment railSegment : railSegments) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            RailHit railHit = railTrace.nearest(target);
            if (railHit.bestDistanceSquared() <= maxDistanceSquared) {
                hits.add(railHit);
            }
        }

        hits.sort(Comparator.comparingDouble(RailHit::bestDistanceSquared));
        return hits;
    }

    private static List<RailHit> findWithinFallback(Level level, Vec3 target, double maxDistance, int radiusXZ, int radiusY) {
        double maxDistanceSquared = maxDistance * maxDistance;
        List<RailHit> hits = new ArrayList<>();
        Set<Long> visitedPairs = new HashSet<>();

        BlockPos origin = BlockPos.containing(target);
        int minX = origin.getX() - radiusXZ;
        int maxX = origin.getX() + radiusXZ;
        int minY = origin.getY() - radiusY;
        int maxY = origin.getY() + radiusY;
        int minZ = origin.getZ() - radiusXZ;
        int maxZ = origin.getZ() + radiusXZ;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);

                    BlockEntity blockEntity = level.getBlockEntity(cursor);
                    if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
                        continue;
                    }

                    BlockPos startPos = cursor.immutable();
                    for (BlockPos endPos : railNode.getLinkPositions()) {
                        BlockEntity otherBlockEntity = level.getBlockEntity(endPos);
                        if (!(otherBlockEntity instanceof RailNodeBlockEntity otherNode)) {
                            continue;
                        }

                        if (!otherNode.hasLink(startPos)) {
                            continue;
                        }

                        long pairKey = pairKey(startPos, endPos);
                        if (!visitedPairs.add(pairKey)) {
                            continue;
                        }

                        RailSegment railSegment = createSegment(level, startPos, endPos);
                        if (railSegment == null) {
                            continue;
                        }

                        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                        RailHit railHit = railTrace.nearest(target);
                        if (railHit.bestDistanceSquared() <= maxDistanceSquared) {
                            hits.add(railHit);
                        }
                    }
                }
            }
        }

        hits.sort(Comparator.comparingDouble(RailHit::bestDistanceSquared));
        return hits;
    }

    public void refreshNode(Level level, BlockPos nodePos) {
        resolvePending(level);
        removeNodeSegments(nodePos);

        BlockEntity blockEntity = level.getBlockEntity(nodePos);
        if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
            setDirty();
            return;
        }

        for (BlockPos otherPos : railNode.getLinkPositions()) {
            BlockEntity otherEntity = level.getBlockEntity(otherPos);
            if (!(otherEntity instanceof RailNodeBlockEntity otherNode)) {
                continue;
            }
            if (!otherNode.hasLink(nodePos)) {
                continue;
            }

            RailSegment railSegment = createSegment(level, nodePos, otherPos);
            if (railSegment == null) {
                continue;
            }

            long key = pairKey(railSegment.startPos(), railSegment.endPos());
            railSegmentByKey.put(key, railSegment);
            railSegmentKeysByNode.computeIfAbsent(railSegment.startPos(), ignored -> new HashSet<>()).add(key);
            railSegmentKeysByNode.computeIfAbsent(railSegment.endPos(), ignored -> new HashSet<>()).add(key);
        }

        setDirty();
    }

    public List<RailSegment> getSegments(Level level, BlockPos nodePos) {
        resolvePending(level);
        List<RailSegment> syncedSegments = RailClientSegmentCache.getSegments(level, nodePos);
        if (!syncedSegments.isEmpty()) {
            return List.copyOf(syncedSegments);
        }

        List<RailSegment> networkSegments = RailNetworkRegistry.get(level).getSegments(nodePos);
        if (!networkSegments.isEmpty()) {
            return networkSegments;
        }

        return getSegments(nodePos);
    }

    public List<RailSegment> getSegments(BlockPos nodePos) {
        Set<Long> keys = railSegmentKeysByNode.get(nodePos);
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }

        List<RailSegment> segments = new ArrayList<>(keys.size());
        for (Long key : keys) {
            RailSegment railSegment = railSegmentByKey.get(key);
            if (railSegment != null) {
                segments.add(railSegment);
            }
        }

        return segments;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();

        for (RailSegment railSegment : railSegmentByKey.values()) {
            CompoundTag entry = new CompoundTag();

            long startKey = railSegment.startPos().asLong();
            long endKey = railSegment.endPos().asLong();
            if (startKey < endKey) {
                entry.putLong("A", startKey);
                entry.putLong("B", endKey);
            } else {
                entry.putLong("A", endKey);
                entry.putLong("B", startKey);
            }

            list.add(entry);
        }

        tag.put("Segments", list);
        return tag;
    }

    private static RailSegmentIndex load(CompoundTag tag, HolderLookup.Provider provider) {
        RailSegmentIndex index = new RailSegmentIndex();
        ListTag list = tag.getList("Segments", Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            BlockPos a = BlockPos.of(entry.getLong("A"));
            BlockPos b = BlockPos.of(entry.getLong("B"));
            index.pendingPairs.add(new NodePair(a, b));
        }

        return index;
    }

    private void resolvePending(Level level) {
        if (pendingResolved) {
            return;
        }

        pendingResolved = true;
        if (pendingPairs.isEmpty()) {
            return;
        }

        RailNetworkRegistry registry = RailNetworkRegistry.get(level);
        for (NodePair nodePair : pendingPairs) {
            RailSegment railSegment = registry.createSegment(nodePair.a(), nodePair.b());
            boolean missing = railSegment == null;
            if (missing) {
                railSegment = createSegment(level, nodePair.a(), nodePair.b());
                if (railSegment == null) {
                    continue;
                }
            }

            long key = pairKey(railSegment.startPos(), railSegment.endPos());
            railSegmentByKey.put(key, railSegment);
            railSegmentKeysByNode.computeIfAbsent(railSegment.startPos(), ignored -> new HashSet<>()).add(key);
            railSegmentKeysByNode.computeIfAbsent(railSegment.endPos(), ignored -> new HashSet<>()).add(key);
            if (missing) {
                registry.refreshSegment(level, nodePair.a(), nodePair.b());
            }
        }

        pendingPairs.clear();
    }

    private void removeNodeSegments(BlockPos nodePos) {
        Set<Long> oldKeys = railSegmentKeysByNode.remove(nodePos);
        if (oldKeys == null || oldKeys.isEmpty()) {
            return;
        }

        for (Long oldKey : oldKeys) {
            RailSegment removed = railSegmentByKey.remove(oldKey);
            if (removed == null) {
                continue;
            }

            removeKey(removed.startPos(), oldKey);
            removeKey(removed.endPos(), oldKey);
        }
    }

    private void removeKey(BlockPos nodePos, long key) {
        Set<Long> keys = railSegmentKeysByNode.get(nodePos);
        if (keys == null) {
            return;
        }

        keys.remove(key);
        if (keys.isEmpty()) {
            railSegmentKeysByNode.remove(nodePos);
        }
    }

    public static long pairKey(BlockPos a, BlockPos b) {
        long aKey = a.asLong();
        long bKey = b.asLong();
        return aKey < bKey ? (aKey * 31L) ^ bKey : (bKey * 31L) ^ aKey;
    }

    public static RailSegment createSegment(Level level, BlockPos startPos, BlockPos endPos) {
        RailSegment syncedSegment = RailClientSegmentCache.createSegment(level, startPos, endPos);
        if (syncedSegment != null) {
            return syncedSegment;
        }

        RailSegment railSegment = RailNetworkRegistry.get(level).createSegment(startPos, endPos);
        if (railSegment != null) {
            return railSegment;
        }

        // BlockEntity startEntity = level.getBlockEntity(startPos);
        // BlockEntity endEntity = level.getBlockEntity(endPos);
        // if (!(startEntity instanceof RailNodeBlockEntity startNode) || !(endEntity instanceof RailNodeBlockEntity endNode)) {
        //     return null;
        // }

        // if (!startNode.hasLink(endPos) || !endNode.hasLink(startPos)) {
        //     return null;
        // }

        BlockState startState = level.getBlockState(startPos);
        BlockState endState = level.getBlockState(endPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            return null;
        }

        Direction startFacing = startState.getValue(RailNodeBlock.facing);
        Direction endFacing = endState.getValue(RailNodeBlock.facing).getOpposite();
        return new RailSegment(startPos, endPos, startFacing, endFacing);
    }

    private record NodePair(BlockPos a, BlockPos b) {}
    private record NearestQuery(BlockPos section, int radius) {}
}
