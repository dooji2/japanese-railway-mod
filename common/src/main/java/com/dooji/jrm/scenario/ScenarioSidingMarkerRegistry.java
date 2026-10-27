package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioSidingMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_siding_markers";
    private static final Map<ResourceKey<Level>, ScenarioSidingMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<SidingMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;

    public static ScenarioSidingMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioSidingMarkerRegistry::new, ScenarioSidingMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioSidingMarkerRegistry());
    }

    public void setMarkers(List<SidingMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (SidingMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }

        setDirty();
    }

    public SidingMarker addAndReturn(SidingMarker marker) {
        SidingMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean updateMarker(SidingMarker updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            if (markers.get(markerIndex).markerId() != updatedMarker.markerId()) {
                continue;
            }

            markers.set(markerIndex, normalizeMarker(updatedMarker));
            setDirty();
            return true;
        }

        return false;
    }

    public boolean removeMarker(int markerId) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            if (markers.get(markerIndex).markerId() != markerId) {
                continue;
            }

            markers.remove(markerIndex);
            setDirty();
            return true;
        }

        return false;
    }

    public List<SidingMarker> markers() {
        return List.copyOf(markers);
    }

    public SidingMarker marker(int markerId) {
        for (SidingMarker marker : markers) {
            if (marker.markerId() == markerId) {
                return marker;
            }
        }

        return null;
    }

    public List<PathSection> spawnPath(ServerLevel level, int markerId) {
        SidingMarker marker = marker(markerId);
        if (marker == null) {
            return List.of();
        }

        RailNetworkRegistry network = RailNetworkRegistry.get(level);
        List<PathSection> sections = new ArrayList<>();
        for (PathSection section : marker.pathSections()) {
            RailSegment railSegment = section.railSegment();
            if (!railSegment.equals(network.createSegment(railSegment.startPos(), railSegment.endPos()))) {
                return List.of();
            }

            long key = RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos());
            if (ScenarioTrainInterlocking.hasReservedPath(level, List.of(key))) {
                return List.of();
            }

            double length = RailTrace.cached(railSegment).length();
            double start = section.startDistanceAlong();
            double end = section.endDistanceAlong();
            if (!(start >= 0.0 && start <= length && end >= 0.0 && end <= length)) {
                return List.of();
            }

            if (start > end) {
                RailSegment reversed = network.createSegment(railSegment.endPos(), railSegment.startPos());
                sections.add(new PathSection(reversed, length - start, length - end));
            } else {
                sections.add(section);
            }
        }

        return sections;
    }

    public boolean removeInvalidMarkers(Level level) {
        boolean removed = false;
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            SidingMarker marker = markers.get(markerIndex);
            if (isValidMarker(level, marker)) {
                continue;
            }

            markers.remove(markerIndex);
            removed = true;
        }

        if (removed) {
            setDirty();
        }

        return removed;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (SidingMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());
            markerTag.put("Sections", ScenarioMarkerPaths.savePathSections(marker.pathSections()));

            CompoundTag startTag = new CompoundTag();
            ScenarioMarkerPaths.saveRailSegment(startTag, marker.startPoint().railSegment());
            startTag.putDouble("Distance", marker.startPoint().distanceAlong());
            markerTag.put("StartPoint", startTag);

            CompoundTag endTag = new CompoundTag();
            ScenarioMarkerPaths.saveRailSegment(endTag, marker.endPoint().railSegment());
            endTag.putDouble("Distance", marker.endPoint().distanceAlong());
            markerTag.put("EndPoint", endTag);

            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioSidingMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioSidingMarkerRegistry registry = new ScenarioSidingMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            int markerId = markerTag.getInt("MarkerId");
            String displayName = markerTag.getString("DisplayName");
            List<PathSection> pathSections = ScenarioMarkerPaths.loadPathSections(markerTag.getList("Sections", Tag.TAG_COMPOUND));

            CompoundTag startTag = markerTag.getCompound("StartPoint");
            SegmentPoint startPoint = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(startTag), startTag.getDouble("Distance"));

            CompoundTag endTag = markerTag.getCompound("EndPoint");
            SegmentPoint endPoint = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(endTag), endTag.getDouble("Distance"));

            SidingMarker normalizedMarker = registry.normalizeMarker(new SidingMarker(markerId, displayName, pathSections, startPoint, endPoint));
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private SidingMarker normalizeMarker(SidingMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        String trimmedName = marker.displayName() == null ? "" : marker.displayName().trim();
        String displayName = trimmedName.isEmpty() ? ("Siding" + markerId) : trimmedName;
        List<PathSection> pathSections = marker.pathSections() == null || marker.pathSections().isEmpty() ? List.of() : List.copyOf(marker.pathSections());
        return new SidingMarker(markerId, displayName, pathSections, marker.startPoint(), marker.endPoint());
    }

    private static boolean isValidMarker(Level level, SidingMarker marker) {
        if (!ScenarioPlatformMarkerRegistry.areValidPathSections(level, marker.pathSections(), false)) {
            return false;
        }

        if (!ScenarioPlatformMarkerRegistry.isValidSegmentPoint(level, marker.startPoint())) {
            return false;
        }

        return ScenarioPlatformMarkerRegistry.isValidSegmentPoint(level, marker.endPoint());
    }

    public record SidingMarker(int markerId, String displayName, List<PathSection> pathSections, SegmentPoint startPoint, SegmentPoint endPoint) {}
}
