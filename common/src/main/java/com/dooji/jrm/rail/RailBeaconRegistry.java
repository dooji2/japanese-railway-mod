package com.dooji.jrm.rail;

import com.dooji.jrm.rail.RailSegmentRegistry.SegmentKey;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RailBeaconRegistry extends SavedData {
    private static final String dataName = "jrm_ats_beacons";
    private static final Map<ResourceKey<Level>, RailBeaconRegistry> clientRegistryByDimension = new HashMap<>();

    private final Map<SegmentKey, List<BeaconMarker>> markersBySegment = new HashMap<>();
    private final Map<BlockPos, SegmentKey> segmentKeyByBeaconPos = new HashMap<>();
    private final Map<BlockPos, BeaconMarker> markerByBeaconPos = new HashMap<>();

    public static RailBeaconRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailBeaconRegistry::new, RailBeaconRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new RailBeaconRegistry());
    }

    public void updateBeacon(Level level, BlockPos beaconPos, RailAnchor railAnchor) {
        if (level == null || level.isClientSide || railAnchor == null) {
            return;
        }

        removeBeacon(beaconPos);

        RailSegment railSegment = railAnchor.railSegment();
        double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, railAnchor.distanceAlong());

        SegmentKey segmentKey = SegmentKey.from(railSegment);
        BeaconMarker marker = new BeaconMarker(normalizedDistance, beaconPos);

        List<BeaconMarker> markers = markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>());
        markers.add(marker);
        markers.sort(Comparator.naturalOrder());

        segmentKeyByBeaconPos.put(beaconPos, segmentKey);
        markerByBeaconPos.put(beaconPos, marker);
        setDirty();
    }

    public void removeBeacon(BlockPos beaconPos) {
        SegmentKey segmentKey = segmentKeyByBeaconPos.remove(beaconPos);
        BeaconMarker marker = markerByBeaconPos.remove(beaconPos);
        if (segmentKey == null || marker == null) {
            return;
        }

        List<BeaconMarker> markers = markersBySegment.get(segmentKey);
        if (markers != null) {
            markers.removeIf(beaconMarker -> beaconMarker.blockPos().equals(beaconPos));
            if (markers.isEmpty()) {
                markersBySegment.remove(segmentKey);
            }
        }

        setDirty();
    }

    public List<BeaconMarker> getMarkersOnSegment(RailSegment railSegment) {
        if (railSegment == null) {
            return List.of();
        }

        List<BeaconMarker> markers = markersBySegment.get(SegmentKey.from(railSegment));
        return markers == null ? List.of() : List.copyOf(markers);
    }

    public List<BeaconMarkerState> markerStates() {
        List<BeaconMarkerState> markerStates = new ArrayList<>();
        for (Map.Entry<SegmentKey, List<BeaconMarker>> entry : markersBySegment.entrySet()) {
            for (BeaconMarker marker : entry.getValue()) {
                markerStates.add(new BeaconMarkerState(
                        entry.getKey().startPos(),
                        entry.getKey().endPos(),
                        marker.distance(),
                        marker.blockPos()
                ));
            }
        }

        return List.copyOf(markerStates);
    }

    public void setMarkerStates(List<BeaconMarkerState> markerStates) {
        markersBySegment.clear();
        segmentKeyByBeaconPos.clear();
        markerByBeaconPos.clear();

        for (BeaconMarkerState markerState : markerStates) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            BeaconMarker marker = new BeaconMarker(markerState.distance(), markerState.blockPos());
            markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(marker);
            segmentKeyByBeaconPos.put(marker.blockPos(), segmentKey);
            markerByBeaconPos.put(marker.blockPos(), marker);
        }

        for (List<BeaconMarker> markers : markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();

        for (Map.Entry<SegmentKey, List<BeaconMarker>> entry : markersBySegment.entrySet()) {
            SegmentKey segmentKey = entry.getKey();

            for (BeaconMarker marker : entry.getValue()) {
                CompoundTag markerTag = new CompoundTag();
                markerTag.putLong("StartPos", segmentKey.startPos().asLong());
                markerTag.putLong("EndPos", segmentKey.endPos().asLong());
                markerTag.putDouble("Distance", marker.distance());
                markerTag.putLong("BeaconPos", marker.blockPos().asLong());
                markerList.add(markerTag);
            }
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static RailBeaconRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        RailBeaconRegistry registry = new RailBeaconRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);

        for (int i = 0; i < markerList.size(); i++) {
            CompoundTag markerTag = markerList.getCompound(i);

            BlockPos startPos = BlockPos.of(markerTag.getLong("StartPos"));
            BlockPos endPos = BlockPos.of(markerTag.getLong("EndPos"));
            double distance = markerTag.getDouble("Distance");
            BlockPos beaconPos = BlockPos.of(markerTag.getLong("BeaconPos"));

            SegmentKey segmentKey = SegmentKey.from(startPos, endPos);
            BeaconMarker marker = new BeaconMarker(distance, beaconPos);

            registry.markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(marker);
            registry.segmentKeyByBeaconPos.put(beaconPos, segmentKey);
            registry.markerByBeaconPos.put(beaconPos, marker);
        }

        for (List<BeaconMarker> markers : registry.markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        return registry;
    }

    public record BeaconMarker(double distance, BlockPos blockPos) implements Comparable<BeaconMarker> {
        @Override
        public int compareTo(BeaconMarker other) {
            return Double.compare(distance, other.distance);
        }
    }

    public record BeaconMarkerState(BlockPos startPos, BlockPos endPos, double distance, BlockPos blockPos) {}
}
