package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailSegment;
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
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioPlatformMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_platform_markers";
    private static final Map<ResourceKey<Level>, ScenarioPlatformMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<PlatformMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;

    public static ScenarioPlatformMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioPlatformMarkerRegistry::new, ScenarioPlatformMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioPlatformMarkerRegistry());
    }

    public void setMarkers(List<PlatformMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (PlatformMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }
        
        setDirty();
    }

    public void addMarker(PlatformMarker marker) {
        PlatformMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        setDirty();
    }

    public PlatformMarker addAndReturn(PlatformMarker marker) {
        PlatformMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean renameMarker(int markerId, String displayName) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            PlatformMarker marker = markers.get(markerIndex);
            if (marker.markerId() != markerId) {
                continue;
            }

            String trimmedName = displayName == null ? "" : displayName.trim();
            String resolvedName = trimmedName.isEmpty() ? ("Platform" + markerId) : trimmedName;
            markers.set(markerIndex, new PlatformMarker(marker.markerId(), resolvedName, marker.pathSections(), marker.startPoint(), marker.endPoint()));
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

    public List<PlatformMarker> markers() {
        return List.copyOf(markers);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (PlatformMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());

            ListTag sectionList = new ListTag();
            for (PathSection pathSection : marker.pathSections()) {
                CompoundTag sectionTag = new CompoundTag();
                saveRailSegment(sectionTag, pathSection.railSegment());
                sectionTag.putDouble("StartDistance", pathSection.startDistanceAlong());
                sectionTag.putDouble("EndDistance", pathSection.endDistanceAlong());
                sectionList.add(sectionTag);
            }

            markerTag.put("Sections", sectionList);
            CompoundTag startTag = new CompoundTag();
            saveRailSegment(startTag, marker.startPoint().railSegment());
            startTag.putDouble("Distance", marker.startPoint().distanceAlong());
            markerTag.put("StartPoint", startTag);

            CompoundTag endTag = new CompoundTag();
            saveRailSegment(endTag, marker.endPoint().railSegment());
            endTag.putDouble("Distance", marker.endPoint().distanceAlong());
            markerTag.put("EndPoint", endTag);

            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioPlatformMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioPlatformMarkerRegistry registry = new ScenarioPlatformMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            int markerId = markerTag.getInt("MarkerId");
            String displayName = markerTag.getString("DisplayName");

            List<PathSection> pathSections = new ArrayList<>();
            ListTag sectionList = markerTag.getList("Sections", Tag.TAG_COMPOUND);
            for (int sectionIndex = 0; sectionIndex < sectionList.size(); sectionIndex++) {
                CompoundTag sectionTag = sectionList.getCompound(sectionIndex);
                pathSections.add(new PathSection(loadRailSegment(sectionTag), sectionTag.getDouble("StartDistance"), sectionTag.getDouble("EndDistance")));
            }

            CompoundTag startTag = markerTag.getCompound("StartPoint");
            SegmentPoint startPoint = new SegmentPoint(loadRailSegment(startTag), startTag.getDouble("Distance"));

            CompoundTag endTag = markerTag.getCompound("EndPoint");
            SegmentPoint endPoint = new SegmentPoint(loadRailSegment(endTag), endTag.getDouble("Distance"));

            PlatformMarker loadedMarker = new PlatformMarker(markerId, displayName, pathSections, startPoint, endPoint);
            PlatformMarker normalizedMarker = registry.normalizeMarker(loadedMarker);
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private PlatformMarker normalizeMarker(PlatformMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        String displayName = marker.displayName() == null ? "" : marker.displayName().trim();
        if (displayName.isEmpty()) {
            displayName = "Platform" + markerId;
        }

        return new PlatformMarker(markerId, displayName, marker.pathSections(), marker.startPoint(), marker.endPoint());
    }

    private static void saveRailSegment(CompoundTag tag, RailSegment railSegment) {
        tag.putLong("StartPos", railSegment.startPos().asLong());
        tag.putLong("EndPos", railSegment.endPos().asLong());
        tag.putInt("StartFacing", railSegment.startFacing().ordinal());
        tag.putInt("EndFacing", railSegment.endFacing().ordinal());
    }

    private static RailSegment loadRailSegment(CompoundTag tag) {
        return new RailSegment(BlockPos.of(tag.getLong("StartPos")), BlockPos.of(tag.getLong("EndPos")), Direction.values()[tag.getInt("StartFacing")], Direction.values()[tag.getInt("EndFacing")]);
    }

    public record PlatformMarker(int markerId, String displayName, List<PathSection> pathSections, SegmentPoint startPoint, SegmentPoint endPoint) {}
    public record SegmentPoint(RailSegment railSegment, double distanceAlong) {}
    public record PathSection(RailSegment railSegment, double startDistanceAlong, double endDistanceAlong) {}
}
