package com.dooji.jrm.rail;

import com.dooji.jrm.speed.SpeedLimitMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailSegmentRegistry extends SavedData {
    private static final String dataName = "jrm_speed_limits";
    private static final Map<ResourceKey<Level>, RailSegmentRegistry> clientRegistryByDimension = new HashMap<>();
    private static final double epsilon = 1.0e-4;
    private static final int maxHops = 256;

    private final Map<SegmentKey, List<SpeedLimitMarker>> markersBySegment = new HashMap<>();
    private final Map<BlockPos, Set<SegmentKey>> segmentKeysBySign = new HashMap<>();

    public static RailSegmentRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailSegmentRegistry::new, RailSegmentRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new RailSegmentRegistry());
    }

    public void addMarker(RailSegment railSegment, SpeedLimitMarker marker) {
        SegmentKey segmentKey = SegmentKey.from(railSegment);

        double normalizedDistance = normalizeDistance(railSegment, marker.distance());
        SpeedLimitMarker normalizedMarker = new SpeedLimitMarker(normalizedDistance, marker.speedLimit(), marker.direction(), marker.signPos());

        List<SpeedLimitMarker> markers = markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>());
        markers.add(normalizedMarker);
        markers.sort(Comparator.naturalOrder());

        segmentKeysBySign.computeIfAbsent(marker.signPos(), key -> new HashSet<>()).add(segmentKey);
        setDirty();
    }

    public void removeMarkersForSign(BlockPos signPos) {
        Set<SegmentKey> segmentKeys = segmentKeysBySign.remove(signPos);
        if (segmentKeys == null || segmentKeys.isEmpty()) {
            return;
        }

        for (SegmentKey segmentKey : segmentKeys) {
            List<SpeedLimitMarker> markers = markersBySegment.get(segmentKey);
            if (markers == null) {
                continue;
            }

            markers.removeIf(marker -> marker.signPos().equals(signPos));
            if (markers.isEmpty()) {
                markersBySegment.remove(segmentKey);
            }
        }

        setDirty();
    }

    public List<SpeedLimitMarkerState> markerStates() {
        List<SpeedLimitMarkerState> markerStates = new ArrayList<>();
        for (Map.Entry<SegmentKey, List<SpeedLimitMarker>> entry : markersBySegment.entrySet()) {
            for (SpeedLimitMarker marker : entry.getValue()) {
                markerStates.add(new SpeedLimitMarkerState(
                        entry.getKey().startPos(),
                        entry.getKey().endPos(),
                        marker.distance(),
                        marker.speedLimit(),
                        marker.direction(),
                        marker.signPos()
                ));
            }
        }

        return List.copyOf(markerStates);
    }

    public void setMarkerStates(List<SpeedLimitMarkerState> markerStates) {
        markersBySegment.clear();
        segmentKeysBySign.clear();

        for (SpeedLimitMarkerState markerState : markerStates) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            SpeedLimitMarker marker = new SpeedLimitMarker(
                    markerState.distance(),
                    markerState.speedLimit(),
                    markerState.direction(),
                    markerState.signPos()
            );
            markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(marker);
            segmentKeysBySign.computeIfAbsent(marker.signPos(), key -> new HashSet<>()).add(segmentKey);
        }

        for (List<SpeedLimitMarker> markers : markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        setDirty();
    }

    public List<SpeedLimitMarkerState> markerStatesForSign(BlockPos signPos) {
        Set<SegmentKey> segmentKeys = segmentKeysBySign.get(signPos);
        if (segmentKeys == null || segmentKeys.isEmpty()) {
            return List.of();
        }

        List<SpeedLimitMarkerState> markerStates = new ArrayList<>();
        for (SegmentKey segmentKey : segmentKeys) {
            List<SpeedLimitMarker> markers = markersBySegment.get(segmentKey);
            if (markers == null) {
                continue;
            }

            for (SpeedLimitMarker marker : markers) {
                if (marker.signPos().equals(signPos)) {
                    markerStates.add(new SpeedLimitMarkerState(
                            segmentKey.startPos(),
                            segmentKey.endPos(),
                            marker.distance(),
                            marker.speedLimit(),
                            marker.direction(),
                            marker.signPos()
                    ));
                }
            }
        }

        markerStates.sort(Comparator
                .comparingLong((SpeedLimitMarkerState markerState) -> markerState.startPos().asLong())
                .thenComparingLong(markerState -> markerState.endPos().asLong())
                .thenComparingDouble(SpeedLimitMarkerState::distance)
                .thenComparingInt(SpeedLimitMarkerState::speedLimit)
                .thenComparingInt(SpeedLimitMarkerState::direction)
                .thenComparingLong(markerState -> markerState.signPos().asLong()));
        return List.copyOf(markerStates);
    }

    public int getSpeedLimitAt(RailSegment railSegment, double distanceAlong, boolean increasingRawDistance) {
        SegmentKey segmentKey = SegmentKey.from(railSegment);
        List<SpeedLimitMarker> markers = markersBySegment.get(segmentKey);
        if (markers == null || markers.isEmpty()) {
            return -1;
        }

        double normalizedDistance = normalizeDistance(railSegment, distanceAlong);
        boolean forwardNormalized = normalizedDirection(railSegment, increasingRawDistance);
        int directionFlag = forwardNormalized ? SpeedLimitMarker.directionForward : SpeedLimitMarker.directionBackward;

        if (markers.size() == 1) {
            SpeedLimitMarker marker = markers.get(0);
            if (!directionMatches(marker.direction(), directionFlag)) {
                return -1;
            }

            if (forwardNormalized) {
                return normalizedDistance >= marker.distance() ? marker.speedLimit() : -1;
            }

            return normalizedDistance <= marker.distance() ? marker.speedLimit() : -1;
        }

        if (forwardNormalized) {
            SpeedLimitMarker current = null;
            for (SpeedLimitMarker marker : markers) {
                if (marker.distance() <= normalizedDistance + epsilon && directionMatches(marker.direction(), directionFlag)) {
                    current = marker;
                } else if (marker.distance() > normalizedDistance + epsilon) {
                    break;
                }
            }

            return current != null ? current.speedLimit() : -1;
        }

        for (SpeedLimitMarker marker : markers) {
            if (marker.distance() >= normalizedDistance - epsilon && directionMatches(marker.direction(), directionFlag)) {
                return marker.speedLimit();
            }
        }

        return -1;
    }

    public List<SpeedLimitDistance> findUpcomingSpeedLimits(Level level, RailAnchor railAnchor, boolean increasingRawDistance, int maxCount, double maxDistanceMeters) {
        List<SpeedLimitDistance> results = new ArrayList<>();
        if (level == null || railAnchor == null || maxCount <= 0 || maxDistanceMeters <= 0.0) {
            return results;
        }

        RailSegment railSegment = railAnchor.railSegment();
        double distanceAlong = railAnchor.distanceAlong();
        boolean direction = increasingRawDistance;
        double traveledDistance = 0.0;
        BlockPos originSign = null;
        Set<SegmentVisit> visited = new HashSet<>();

        for (int hop = 0; hop < maxHops && results.size() < maxCount && traveledDistance <= maxDistanceMeters; hop++) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double length = railTrace.length();

            SegmentKey segmentKey = SegmentKey.from(railSegment);
            boolean forwardNormalized = normalizedDirection(railSegment, direction);
            double normalizedDistance = normalizeDistance(railSegment, distanceAlong);

            SpeedLimitMarker nextMarker = findNextMarkerOnSegment(segmentKey, normalizedDistance, forwardNormalized, originSign);
            if (nextMarker != null) {
                double markerRawDistance = denormalizeDistance(railSegment, nextMarker.distance(), length);
                double delta = Math.abs(markerRawDistance - distanceAlong);

                if (traveledDistance + delta > maxDistanceMeters + epsilon) {
                    break;
                }

                traveledDistance += delta;
                results.add(new SpeedLimitDistance(nextMarker.signPos(), traveledDistance, nextMarker.speedLimit()));

                distanceAlong = markerRawDistance;
                originSign = nextMarker.signPos();
                continue;
            }

            double distanceToEdge = direction ? (length - distanceAlong) : distanceAlong;
            traveledDistance += Math.abs(distanceToEdge);
            if (traveledDistance > maxDistanceMeters + epsilon) {
                break;
            }

            if (!visited.add(new SegmentVisit(segmentKey, forwardNormalized))) {
                break;
            }

            BlockPos junctionPos = direction ? railSegment.endPos() : railSegment.startPos();
            Vec3 exitTangent = railTrace.sampleAtDistance(direction ? length : 0.0).tangent();
            if (!direction) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junctionPos, railSegment, exitTangent, null);
            if (nextSegment == null) {
                break;
            }

            RailTrace nextTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            boolean entersAtStart = nextSegment.startPos().distManhattan(junctionPos) <= 1;

            railSegment = nextSegment;
            direction = entersAtStart;
            distanceAlong = direction ? 0.0 : nextTrace.length();
            originSign = null;
        }

        return results;
    }

    public static double normalizeDistance(RailSegment railSegment, double distanceAlong) {
        if (!isFlipped(railSegment)) {
            return distanceAlong;
        }

        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        return Math.max(0.0, railTrace.length() - distanceAlong);
    }

    public static double denormalizeDistance(RailSegment railSegment, double normalizedDistance, double length) {
        if (!isFlipped(railSegment)) {
            return normalizedDistance;
        }

        return Math.max(0.0, length - normalizedDistance);
    }

    public static boolean normalizedDirection(RailSegment railSegment, boolean increasingRawDistance) {
        return isFlipped(railSegment) ? !increasingRawDistance : increasingRawDistance;
    }

    public static boolean isFlipped(RailSegment railSegment) {
        return railSegment.startPos().asLong() > railSegment.endPos().asLong();
    }

    public static int computeSignDirection(RailSegment railSegment, double distanceAlong, float yawDegrees) {
        if (railSegment == null) {
            return SpeedLimitMarker.directionBoth;
        }

        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        return computeSignDirection(railSegment, railTrace.sampleAtDistance(distanceAlong).tangent(), yawDegrees);
    }

    public static int computeSignDirection(RailSegment railSegment, Vec3 tangent, float yawDegrees) {
        Vec3 signForward = forwardFromYaw(yawDegrees + 180.0f);

        boolean forwardRaw = signForward.dot(tangent) >= 0.0;
        boolean forwardNormalized = normalizedDirection(railSegment, forwardRaw);
        forwardNormalized = !forwardNormalized;

        return forwardNormalized ? SpeedLimitMarker.directionForward : SpeedLimitMarker.directionBackward;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();

        for (Map.Entry<SegmentKey, List<SpeedLimitMarker>> entry : markersBySegment.entrySet()) {
            SegmentKey segmentKey = entry.getKey();
            List<SpeedLimitMarker> markers = entry.getValue();

            for (SpeedLimitMarker marker : markers) {
                CompoundTag markerTag = new CompoundTag();
                markerTag.putLong("StartPos", segmentKey.startPos().asLong());
                markerTag.putLong("EndPos", segmentKey.endPos().asLong());
                markerTag.putDouble("Distance", marker.distance());
                markerTag.putInt("SpeedLimit", marker.speedLimit());
                markerTag.putInt("Direction", marker.direction());
                markerTag.putLong("SignPos", marker.signPos().asLong());
                markerList.add(markerTag);
            }
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static RailSegmentRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        RailSegmentRegistry registry = new RailSegmentRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);

        for (int i = 0; i < markerList.size(); i++) {
            CompoundTag markerTag = markerList.getCompound(i);

            BlockPos startPos = BlockPos.of(markerTag.getLong("StartPos"));
            BlockPos endPos = BlockPos.of(markerTag.getLong("EndPos"));
            double distance = markerTag.getDouble("Distance");
            int speedLimit = markerTag.getInt("SpeedLimit");
            int direction = markerTag.getInt("Direction");
            BlockPos signPos = BlockPos.of(markerTag.getLong("SignPos"));

            SegmentKey segmentKey = SegmentKey.from(startPos, endPos);
            SpeedLimitMarker marker = new SpeedLimitMarker(distance, speedLimit, direction, signPos);

            registry.markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(marker);
            registry.segmentKeysBySign.computeIfAbsent(signPos, key -> new HashSet<>()).add(segmentKey);
        }

        for (List<SpeedLimitMarker> markers : registry.markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        return registry;
    }

    public static Vec3 forwardFromYaw(float yawDegrees) {
        float yawRadians = -yawDegrees * Mth.DEG_TO_RAD;
        return new Vec3(Math.sin(yawRadians), 0.0, Math.cos(yawRadians));
    }

    private SpeedLimitMarker findNextMarkerOnSegment(SegmentKey segmentKey, double normalizedDistance, boolean forwardNormalized, BlockPos originSign) {
        List<SpeedLimitMarker> markers = markersBySegment.get(segmentKey);
        if (markers == null || markers.isEmpty()) {
            return null;
        }

        int directionFlag = forwardNormalized ? SpeedLimitMarker.directionForward : SpeedLimitMarker.directionBackward;
        SpeedLimitMarker best = null;

        if (forwardNormalized) {
            for (SpeedLimitMarker marker : markers) {
                if (originSign != null && marker.signPos().equals(originSign)) {
                    continue;
                }

                if (!directionMatches(marker.direction(), directionFlag)) {
                    continue;
                }

                if (marker.distance() < normalizedDistance - epsilon) {
                    continue;
                }

                if (best == null || marker.distance() < best.distance()) {
                    best = marker;
                }
            }

            return best;
        }

        for (SpeedLimitMarker marker : markers) {
            if (originSign != null && marker.signPos().equals(originSign)) {
                continue;
            }

            if (!directionMatches(marker.direction(), directionFlag)) {
                continue;
            }

            if (marker.distance() > normalizedDistance + epsilon) {
                continue;
            }

            if (best == null || marker.distance() > best.distance()) {
                best = marker;
            }
        }

        return best;
    }

    private static boolean directionMatches(int markerDirection, int trainDirection) {
        return markerDirection == SpeedLimitMarker.directionBoth || markerDirection == trainDirection;
    }

    public record SegmentKey(BlockPos startPos, BlockPos endPos) {
        public static SegmentKey from(RailSegment railSegment) {
            return from(railSegment.startPos(), railSegment.endPos());
        }

        public static SegmentKey from(BlockPos startPos, BlockPos endPos) {
            long startKey = startPos.asLong();
            long endKey = endPos.asLong();
            return startKey < endKey ? new SegmentKey(startPos, endPos) : new SegmentKey(endPos, startPos);
        }
    }

    private record SegmentVisit(SegmentKey segmentKey, boolean forward) {}
    public record SpeedLimitDistance(BlockPos signPos, double distanceMeters, int speedLimit) {}
    public record SpeedLimitMarkerState(BlockPos startPos, BlockPos endPos, double distance, int speedLimit, int direction, BlockPos signPos) {}
}
