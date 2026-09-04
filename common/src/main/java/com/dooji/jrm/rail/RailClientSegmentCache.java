package com.dooji.jrm.rail;

import com.dooji.jrm.network.RailSegmentsSyncPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RailClientSegmentCache {
    private static final double segmentCullPadding = 4.0;
    private static final int bucketSizeShift = 4;
    private static final Map<Long, CachedRailSegment> railSegmentsByKey = new HashMap<>();
    private static final Map<Long, List<Integer>> railSegmentIndexesByBucket = new HashMap<>();
    private static final List<CachedRailSegment> cachedRailSegments = new ArrayList<>();
    private static ResourceKey<Level> snapshotDimension;

    private RailClientSegmentCache() {
    }

    public static void applySnapshot(Level level, RailSegmentsSyncPayload payload) {
        clear();
        if (level == null || !level.isClientSide) {
            return;
        }

        snapshotDimension = level.dimension();
        for (RailSegmentsSyncPayload.SegmentData segmentData : payload.segments()) {
            RailSegment railSegment = segmentData.railSegment();
            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            for (Vec3 point : railTrace.points()) {
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                minZ = Math.min(minZ, point.z);
                maxX = Math.max(maxX, point.x);
                maxY = Math.max(maxY, point.y);
                maxZ = Math.max(maxZ, point.z);
            }

            AABB cullingBounds = new AABB(
                    minX - segmentCullPadding,
                    minY - segmentCullPadding,
                    minZ - segmentCullPadding,
                    maxX + segmentCullPadding,
                    maxY + segmentCullPadding,
                    maxZ + segmentCullPadding
            );
            CachedRailSegment cachedRailSegment = new CachedRailSegment(
                    railSegment, segmentData.modelId(), segmentData.railHeight(), segmentData.electrified(),
                    segmentData.cant(),
                    minX, minY, minZ, maxX, maxY, maxZ, cullingBounds
            );
            int railSegmentIndex = cachedRailSegments.size();
            cachedRailSegments.add(cachedRailSegment);
            railSegmentsByKey.put(RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()), cachedRailSegment);

            int minBucketX = Mth.floor(minX) >> bucketSizeShift;
            int maxBucketX = Mth.floor(maxX) >> bucketSizeShift;
            int minBucketY = Mth.floor(minY) >> bucketSizeShift;
            int maxBucketY = Mth.floor(maxY) >> bucketSizeShift;
            int minBucketZ = Mth.floor(minZ) >> bucketSizeShift;
            int maxBucketZ = Mth.floor(maxZ) >> bucketSizeShift;
            for (int bucketX = minBucketX; bucketX <= maxBucketX; bucketX++) {
                for (int bucketY = minBucketY; bucketY <= maxBucketY; bucketY++) {
                    for (int bucketZ = minBucketZ; bucketZ <= maxBucketZ; bucketZ++) {
                        railSegmentIndexesByBucket.computeIfAbsent(bucketKey(bucketX, bucketY, bucketZ), ignored -> new ArrayList<>()).add(railSegmentIndex);
                    }
                }
            }
        }
    }

    public static void clear() {
        railSegmentsByKey.clear();
        railSegmentIndexesByBucket.clear();
        cachedRailSegments.clear();
        snapshotDimension = null;
    }

    public static RailSegment createSegment(Level level, BlockPos startPos, BlockPos endPos) {
        CachedRailSegment cachedRailSegment = cachedRailSegment(level, RailSegmentIndex.pairKey(startPos, endPos));
        if (cachedRailSegment == null) {
            return null;
        }

        RailSegment railSegment = cachedRailSegment.railSegment();
        if (railSegment.startPos().equals(startPos) && railSegment.endPos().equals(endPos)) {
            return railSegment;
        }

        if (railSegment.startPos().equals(endPos) && railSegment.endPos().equals(startPos)) {
            return new RailSegment(startPos, endPos, railSegment.endFacing().getOpposite(), railSegment.startFacing().getOpposite());
        }

        return null;
    }

    public static ResourceLocation getModelId(Level level, RailSegment railSegment) {
        CachedRailSegment cachedRailSegment = cachedRailSegment(level, RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
        return cachedRailSegment == null ? null : cachedRailSegment.modelId();
    }

    public static Double getRailHeight(Level level, RailSegment railSegment) {
        CachedRailSegment cachedRailSegment = cachedRailSegment(level, RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
        return cachedRailSegment == null ? null : cachedRailSegment.railHeight();
    }

    public static Boolean getElectrified(Level level, RailSegment railSegment) {
        CachedRailSegment cachedRailSegment = cachedRailSegment(level, RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
        return cachedRailSegment == null ? null : cachedRailSegment.electrified();
    }

    public static RailGeometry.RailCant getCant(Level level, RailSegment railSegment) {
        CachedRailSegment cachedRailSegment = cachedRailSegment(level, RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()));
        if (cachedRailSegment == null) {
            return null;
        }

        return cachedRailSegment.railSegment().startPos().equals(railSegment.startPos()) ? cachedRailSegment.cant() : cachedRailSegment.cant().reversed();
    }

    public static List<RailSegment> allSegments(Level level) {
        if (!hasSnapshot(level)) {
            return List.of();
        }

        List<RailSegment> collectedRailSegments = new ArrayList<>(cachedRailSegments.size());
        for (CachedRailSegment cachedRailSegment : cachedRailSegments) {
            collectedRailSegments.add(cachedRailSegment.railSegment());
        }

        return List.copyOf(collectedRailSegments);
    }

    public static List<RailSegment> collectSegments(Level level, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        if (!hasSnapshot(level)) {
            return List.of();
        }

        List<RailSegment> collectedRailSegments = new ArrayList<>();
        BitSet seenRailSegments = new BitSet(cachedRailSegments.size());
        int minBucketX = minX >> bucketSizeShift;
        int maxBucketX = maxX >> bucketSizeShift;
        int minBucketY = minY >> bucketSizeShift;
        int maxBucketY = maxY >> bucketSizeShift;
        int minBucketZ = minZ >> bucketSizeShift;
        int maxBucketZ = maxZ >> bucketSizeShift;
        for (int bucketX = minBucketX; bucketX <= maxBucketX; bucketX++) {
            for (int bucketY = minBucketY; bucketY <= maxBucketY; bucketY++) {
                for (int bucketZ = minBucketZ; bucketZ <= maxBucketZ; bucketZ++) {
                    List<Integer> railSegmentIndexes = railSegmentIndexesByBucket.get(bucketKey(bucketX, bucketY, bucketZ));
                    if (railSegmentIndexes == null) {
                        continue;
                    }

                    for (int railSegmentIndex : railSegmentIndexes) {
                        if (seenRailSegments.get(railSegmentIndex)) {
                            continue;
                        }

                        CachedRailSegment cachedRailSegment = cachedRailSegments.get(railSegmentIndex);
                        if (!cachedRailSegment.intersects(minX, maxX, minY, maxY, minZ, maxZ)) {
                            continue;
                        }

                        seenRailSegments.set(railSegmentIndex);
                        collectedRailSegments.add(cachedRailSegment.railSegment());
                    }
                }
            }
        }

        return List.copyOf(collectedRailSegments);
    }

    public static List<RailSegment> getSegments(Level level, BlockPos nodePos) {
        if (!hasSnapshot(level)) {
            return List.of();
        }

        List<RailSegment> nodeRailSegments = new ArrayList<>();
        int minX = nodePos.getX() - 1;
        int maxX = nodePos.getX() + 1;
        int minY = nodePos.getY() - 1;
        int maxY = nodePos.getY() + 1;
        int minZ = nodePos.getZ() - 1;
        int maxZ = nodePos.getZ() + 1;
        for (RailSegment railSegment : collectSegments(level, minX, maxX, minY, maxY, minZ, maxZ)) {
            if (railSegment.startPos().equals(nodePos) || railSegment.endPos().equals(nodePos)) {
                nodeRailSegments.add(railSegment);
            }
        }

        return List.copyOf(nodeRailSegments);
    }

    public static List<CachedRailSegment> collectNearby(Level level, Vec3 position, double radius) {
        if (!hasSnapshot(level)) {
            return List.of();
        }

        List<CachedRailSegment> nearbyRailSegments = new ArrayList<>();
        BitSet seenRailSegments = new BitSet(cachedRailSegments.size());
        int minBucketX = Mth.floor(position.x - radius) >> bucketSizeShift;
        int maxBucketX = Mth.floor(position.x + radius) >> bucketSizeShift;
        int minBucketY = Mth.floor(position.y - radius) >> bucketSizeShift;
        int maxBucketY = Mth.floor(position.y + radius) >> bucketSizeShift;
        int minBucketZ = Mth.floor(position.z - radius) >> bucketSizeShift;
        int maxBucketZ = Mth.floor(position.z + radius) >> bucketSizeShift;
        double maxDistanceSquared = radius * radius;
        for (int bucketX = minBucketX; bucketX <= maxBucketX; bucketX++) {
            for (int bucketY = minBucketY; bucketY <= maxBucketY; bucketY++) {
                for (int bucketZ = minBucketZ; bucketZ <= maxBucketZ; bucketZ++) {
                    List<Integer> railSegmentIndexes = railSegmentIndexesByBucket.get(bucketKey(bucketX, bucketY, bucketZ));
                    if (railSegmentIndexes == null) {
                        continue;
                    }

                    for (int railSegmentIndex : railSegmentIndexes) {
                        if (seenRailSegments.get(railSegmentIndex)) {
                            continue;
                        }

                        CachedRailSegment cachedRailSegment = cachedRailSegments.get(railSegmentIndex);
                        if (!cachedRailSegment.isWithinDistance(position, maxDistanceSquared)) {
                            continue;
                        }

                        seenRailSegments.set(railSegmentIndex);
                        nearbyRailSegments.add(cachedRailSegment);
                    }
                }
            }
        }

        return List.copyOf(nearbyRailSegments);
    }

    private static CachedRailSegment cachedRailSegment(Level level, long railSegmentKey) {
        if (!hasSnapshot(level)) {
            return null;
        }

        return railSegmentsByKey.get(railSegmentKey);
    }

    private static boolean hasSnapshot(Level level) {
        return level != null && level.isClientSide && snapshotDimension != null && snapshotDimension.equals(level.dimension());
    }

    private static long bucketKey(int bucketX, int bucketY, int bucketZ) {
        return BlockPos.asLong(bucketX, bucketY, bucketZ);
    }

    public record CachedRailSegment(
            RailSegment railSegment, ResourceLocation modelId, double railHeight, boolean electrified,
            RailGeometry.RailCant cant,
            double minX, double minY, double minZ, double maxX, double maxY, double maxZ,
            AABB cullingBounds
    ) {
        private boolean intersects(int queryMinX, int queryMaxX, int queryMinY, int queryMaxY, int queryMinZ, int queryMaxZ) {
            return maxX >= queryMinX && minX <= queryMaxX && maxY >= queryMinY && minY <= queryMaxY && maxZ >= queryMinZ && minZ <= queryMaxZ;
        }

        private boolean isWithinDistance(Vec3 position, double maxDistanceSquared) {
            double dx = axisDistance(position.x, minX, maxX);
            double dy = axisDistance(position.y, minY, maxY);
            double dz = axisDistance(position.z, minZ, maxZ);
            return dx * dx + dy * dy + dz * dz <= maxDistanceSquared;
        }

        private static double axisDistance(double coordinate, double min, double max) {
            if (coordinate < min) {
                return min - coordinate;
            }

            if (coordinate > max) {
                return coordinate - max;
            }

            return 0.0;
        }
    }
}
