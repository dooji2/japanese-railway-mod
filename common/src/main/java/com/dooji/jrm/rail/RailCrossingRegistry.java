package com.dooji.jrm.rail;

import com.dooji.jrm.rail.RailSegmentRegistry.SegmentKey;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailCrossingRegistry extends SavedData {
    private static final String dataName = "jrm_crossings";
    private static final Map<ResourceKey<Level>, RailCrossingRegistry> clientRegistryByDimension = new HashMap<>();

    private static final double trackSearchRadius = 6.0;
    private static final double warningTime = 25.0;
    private static final double minApproachDistance = 30.0;
    private static final double maxApproachDistance = 1500.0;
    private static final double epsilon = 1.0e-4;
    private static final int maxHops = 256;

    private final Map<SegmentKey, List<CrossingMarker>> markersBySegment = new HashMap<>();
    private final Map<BlockPos, Set<SegmentKey>> segmentKeysByCrossingPos = new HashMap<>();
    private final Map<BlockPos, List<CrossingEntry>> entriesByCrossingPos = new HashMap<>();

    public static RailCrossingRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailCrossingRegistry::new, RailCrossingRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new RailCrossingRegistry());
    }

    public void updateCrossing(Level level, BlockPos crossingPos) {
        if (level == null || level.isClientSide) {
            return;
        }

        removeCrossing(crossingPos);

        List<ScenarioLinkMarkerRegistry.LinkMarker> linkMarkers = ScenarioLinkMarkerRegistry.get(level).findAllByLinkedBlockPos(crossingPos);
        if (linkMarkers.isEmpty()) {
            return;
        }

        Set<SegmentKey> segmentKeys = new HashSet<>();
        List<CrossingEntry> entries = new ArrayList<>();

        for (ScenarioLinkMarkerRegistry.LinkMarker linkMarker : linkMarkers) {
            if (linkMarker.point() == null || linkMarker.point().railSegment() == null) {
                continue;
            }

            RailSegment centerSegment = linkMarker.point().railSegment();
            RailTrace centerTrace = RailTrace.build(centerSegment, RailTrace.sampleCount(centerSegment));
            double centerDistanceAlong = Math.max(0.0, Math.min(centerTrace.length(), linkMarker.point().distanceAlong()));
            Vec3 centerPosition = centerTrace.sampleAtDistance(centerDistanceAlong).position();

            List<RailHit> hits = RailSegmentIndex.get(level).findWithin(level, centerPosition, trackSearchRadius);
            for (RailHit railHit : hits) {
                RailSegment railSegment = railHit.railSegment();
                double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, railHit.bestDistanceAlong());

                SegmentKey segmentKey = SegmentKey.from(railSegment);
                segmentKeys.add(segmentKey);

                List<CrossingMarker> markers = markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>());
                CrossingMarker crossingMarker = new CrossingMarker(normalizedDistance, crossingPos);
                if (!markers.contains(crossingMarker)) {
                    markers.add(crossingMarker);
                }

                CrossingEntry crossingEntry = new CrossingEntry(segmentKey, normalizedDistance);
                if (!entries.contains(crossingEntry)) {
                    entries.add(crossingEntry);
                }
            }
        }

        if (entries.isEmpty()) {
            return;
        }

        for (SegmentKey segmentKey : segmentKeys) {
            List<CrossingMarker> markers = markersBySegment.get(segmentKey);
            if (markers != null) {
                markers.sort(Comparator.naturalOrder());
            }
        }

        segmentKeysByCrossingPos.put(crossingPos, segmentKeys);
        entriesByCrossingPos.put(crossingPos, entries);
        setDirty();
    }

    public void removeCrossing(BlockPos crossingPos) {
        Set<SegmentKey> segmentKeys = segmentKeysByCrossingPos.remove(crossingPos);
        List<CrossingEntry> entries = entriesByCrossingPos.remove(crossingPos);
        if (segmentKeys == null && entries == null) {
            return;
        }

        if (segmentKeys != null) {
            for (SegmentKey segmentKey : segmentKeys) {
                List<CrossingMarker> markers = markersBySegment.get(segmentKey);
                if (markers == null) {
                    continue;
                }

                markers.removeIf(marker -> marker.blockPos().equals(crossingPos));
                if (markers.isEmpty()) {
                    markersBySegment.remove(segmentKey);
                }
            }
        }

        setDirty();
    }

    public boolean isActive(Level level, BlockPos crossingPos) {
        if (level == null) {
            return false;
        }

        List<CrossingEntry> entries = entriesByCrossingPos.get(crossingPos);
        if (entries == null || entries.isEmpty()) {
            return false;
        }

        List<SegmentRange> maxBounds = new ArrayList<>();
        for (CrossingEntry entry : entries) {
            RailSegment railSegment = RailSegmentIndex.createSegment(level, entry.segmentKey().startPos(), entry.segmentKey().endPos());
            if (railSegment == null) {
                continue;
            }

            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double crossingRawDistance = RailSegmentRegistry.denormalizeDistance(railSegment, entry.distance(), railTrace.length());

            maxBounds.addAll(buildRangesDistance(level, railSegment, crossingRawDistance, true, maxApproachDistance));
            maxBounds.addAll(buildRangesDistance(level, railSegment, crossingRawDistance, false, maxApproachDistance));
        }

        if (maxBounds.isEmpty()) {
            return false;
        }

        AABB aabb = buildBounds(level, maxBounds);
        if (aabb == null) {
            return false;
        }

        List<TrainBogieEntity> bogies = level.getEntitiesOfClass(TrainBogieEntity.class, aabb);
        if (bogies.isEmpty()) {
            return false;
        }

        for (TrainBogieEntity bogie : bogies) {
            double speedMetersPerSecond = 0.0;
            TrainEntity train = bogie.getTrain();
            if (train != null) {
                speedMetersPerSecond = Math.abs(train.getSpeed() * 20.0);
            }

            double approachDistance = computeApproachDistance(speedMetersPerSecond);

            for (CrossingEntry entry : entries) {
                RailSegment railSegment = RailSegmentIndex.createSegment(level, entry.segmentKey().startPos(), entry.segmentKey().endPos());
                if (railSegment == null) {
                    continue;
                }

                RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                double crossingRawDistance = RailSegmentRegistry.denormalizeDistance(railSegment, entry.distance(), railTrace.length());

                List<SegmentRange> ranges = new ArrayList<>();
                ranges.addAll(buildRangesDistance(level, railSegment, crossingRawDistance, true, approachDistance));
                ranges.addAll(buildRangesDistance(level, railSegment, crossingRawDistance, false, approachDistance));

                if (isBogieInRanges(bogie, ranges)) {
                    return true;
                }
            }
        }

        return false;
    }

    private List<SegmentRange> buildRangesDistance(Level level, RailSegment railSegment, double distanceAlong, boolean increasingRawDistance, double remainingDistance) {
        List<SegmentRange> ranges = new ArrayList<>();

        RailSegment currentSegment = railSegment;
        double currentDistance = distanceAlong;
        boolean currentDirection = increasingRawDistance;
        Set<SegmentVisit> visited = new HashSet<>();

        for (int hop = 0; hop < maxHops && remainingDistance > 1.0e-6; hop++) {
            if (currentSegment == null) {
                break;
            }

            RailTrace railTrace = RailTrace.build(currentSegment, RailTrace.sampleCount(currentSegment));
            double length = railTrace.length();

            SegmentKey segmentKey = SegmentKey.from(currentSegment);
            boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(currentSegment, currentDirection);

            double startNormalized = RailSegmentRegistry.normalizeDistance(currentSegment, currentDistance);
            double rawEdgeDistance = currentDirection ? length : 0.0;
            double segmentAvailableDistance = Math.abs(rawEdgeDistance - currentDistance);

            if (segmentAvailableDistance + 1.0e-9 >= remainingDistance) {
                double rawTarget = currentDirection ? (currentDistance + remainingDistance) : (currentDistance - remainingDistance);
                double endNormalized = RailSegmentRegistry.normalizeDistance(currentSegment, rawTarget);
                ranges.add(new SegmentRange(segmentKey, startNormalized, endNormalized));
                break;
            }

            double endNormalized = forwardNormalized ? length : 0.0;
            ranges.add(new SegmentRange(segmentKey, startNormalized, endNormalized));
            remainingDistance -= segmentAvailableDistance;

            if (!visited.add(new SegmentVisit(segmentKey, forwardNormalized))) {
                break;
            }

            BlockPos junctionPos = currentDirection ? currentSegment.endPos() : currentSegment.startPos();
            Vec3 exitTangent = railTrace.sampleAtDistance(currentDirection ? length : 0.0).tangent();
            if (!currentDirection) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junctionPos, currentSegment, exitTangent, null);
            if (nextSegment == null) {
                break;
            }

            RailTrace nextTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            boolean entersAtStart = nextSegment.startPos().distManhattan(junctionPos) <= 1;

            currentSegment = nextSegment;
            currentDirection = entersAtStart;
            currentDistance = currentDirection ? 0.0 : nextTrace.length();
        }

        return ranges;
    }

    private static boolean isBogieInRanges(TrainBogieEntity bogie, List<SegmentRange> ranges) {
        if (ranges.isEmpty()) {
            return false;
        }

        RailAnchor railAnchor = bogie.getAnchor();
        if (railAnchor == null) {
            return false;
        }

        RailSegment railSegment = railAnchor.railSegment();
        SegmentKey segmentKey = SegmentKey.from(railSegment);
        double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, railAnchor.distanceAlong());

        for (SegmentRange range : ranges) {
            if (!range.segmentKey().equals(segmentKey)) {
                continue;
            }

            double min = Math.min(range.min(), range.max());
            double max = Math.max(range.min(), range.max());
            if (normalizedDistance + epsilon >= min && normalizedDistance - epsilon <= max) {
                return true;
            }
        }

        return false;
    }

    private static double computeApproachDistance(double speedMetersPerSecond) {
        double distance = speedMetersPerSecond * warningTime;
        if (!Double.isFinite(distance)) {
            distance = 0.0;
        }

        distance = Math.max(distance, minApproachDistance);
        distance = Math.min(distance, maxApproachDistance);
        return distance;
    }

    private static AABB buildBounds(Level level, List<SegmentRange> ranges) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;

        Set<SegmentKey> seen = new HashSet<>();
        for (SegmentRange range : ranges) {
            if (!seen.add(range.segmentKey())) {
                continue;
            }

            RailSegment railSegment = RailSegmentIndex.createSegment(level, range.segmentKey().startPos(), range.segmentKey().endPos());
            if (railSegment == null) {
                continue;
            }

            int samples = RailTrace.sampleCount(railSegment);
            for (Vec3 point : RailGeometry.samplePoints(railSegment, samples)) {
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                minZ = Math.min(minZ, point.z);
                maxX = Math.max(maxX, point.x);
                maxY = Math.max(maxY, point.y);
                maxZ = Math.max(maxZ, point.z);
            }
        }

        if (!Double.isFinite(minX)) {
            return null;
        }

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(2.0);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();

        for (Map.Entry<SegmentKey, List<CrossingMarker>> entry : markersBySegment.entrySet()) {
            SegmentKey segmentKey = entry.getKey();

            for (CrossingMarker marker : entry.getValue()) {
                CompoundTag markerTag = new CompoundTag();
                markerTag.putLong("StartPos", segmentKey.startPos().asLong());
                markerTag.putLong("EndPos", segmentKey.endPos().asLong());
                markerTag.putDouble("Distance", marker.distance());
                markerTag.putLong("CrossingPos", marker.blockPos().asLong());
                markerList.add(markerTag);
            }
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static RailCrossingRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        RailCrossingRegistry registry = new RailCrossingRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);

        Map<BlockPos, Set<SegmentKey>> keysByCrossing = new HashMap<>();
        Map<BlockPos, List<CrossingEntry>> entriesByCrossing = new HashMap<>();

        for (int i = 0; i < markerList.size(); i++) {
            CompoundTag markerTag = markerList.getCompound(i);

            BlockPos startPos = BlockPos.of(markerTag.getLong("StartPos"));
            BlockPos endPos = BlockPos.of(markerTag.getLong("EndPos"));
            double distance = markerTag.getDouble("Distance");
            BlockPos crossingPos = BlockPos.of(markerTag.getLong("CrossingPos"));

            SegmentKey segmentKey = SegmentKey.from(startPos, endPos);
            CrossingMarker marker = new CrossingMarker(distance, crossingPos);

            registry.markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(marker);
            keysByCrossing.computeIfAbsent(crossingPos, key -> new HashSet<>()).add(segmentKey);
            entriesByCrossing.computeIfAbsent(crossingPos, key -> new ArrayList<>()).add(new CrossingEntry(segmentKey, distance));
        }

        for (List<CrossingMarker> markers : registry.markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        registry.segmentKeysByCrossingPos.putAll(keysByCrossing);
        registry.entriesByCrossingPos.putAll(entriesByCrossing);
        return registry;
    }

    private record SegmentRange(SegmentKey segmentKey, double min, double max) {}
    private record SegmentVisit(SegmentKey segmentKey, boolean forward) {}
    private record CrossingEntry(SegmentKey segmentKey, double distance) {}

    private record CrossingMarker(double distance, BlockPos blockPos) implements Comparable<CrossingMarker> {
        @Override
        public int compareTo(CrossingMarker other) {
            return Double.compare(distance, other.distance);
        }
    }
}
