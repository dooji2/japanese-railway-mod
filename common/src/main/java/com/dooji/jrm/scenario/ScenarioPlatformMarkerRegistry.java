package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;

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
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioPlatformMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_platform_markers";
    private static final int defaultDwellSeconds = 10;
    private static final double stopAreaOffset = 1.35;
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

    public boolean updateMarker(PlatformMarker updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            PlatformMarker marker = markers.get(markerIndex);
            if (marker.markerId() != updatedMarker.markerId()) {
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
            markerTag.putInt("DwellSeconds", marker.dwellSeconds());
            markerTag.put("Sections", savePathSections(marker.pathSections()));
            markerTag.put("LeftStopAreaSections", savePathSections(marker.leftStopAreaSections()));
            markerTag.put("RightStopAreaSections", savePathSections(marker.rightStopAreaSections()));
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
            int dwellSeconds = markerTag.contains("DwellSeconds", Tag.TAG_INT) ? markerTag.getInt("DwellSeconds") : defaultDwellSeconds;
            List<PathSection> pathSections = loadPathSections(markerTag.getList("Sections", Tag.TAG_COMPOUND));
            List<PathSection> leftStopAreaSections = loadPathSections(markerTag.getList("LeftStopAreaSections", Tag.TAG_COMPOUND));
            List<PathSection> rightStopAreaSections = loadPathSections(markerTag.getList("RightStopAreaSections", Tag.TAG_COMPOUND));

            CompoundTag startTag = markerTag.getCompound("StartPoint");
            SegmentPoint startPoint = new SegmentPoint(loadRailSegment(startTag), startTag.getDouble("Distance"));

            CompoundTag endTag = markerTag.getCompound("EndPoint");
            SegmentPoint endPoint = new SegmentPoint(loadRailSegment(endTag), endTag.getDouble("Distance"));

            PlatformMarker loadedMarker = new PlatformMarker(markerId, displayName, dwellSeconds, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
            PlatformMarker normalizedMarker = registry.normalizeMarker(loadedMarker);
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private PlatformMarker normalizeMarker(PlatformMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        return new PlatformMarker(
                markerId,
                normalizeDisplayName(markerId, marker.displayName()),
                normalizeDwellSeconds(marker.dwellSeconds()),
                normalizePathSections(marker.pathSections()),
                normalizePathSections(marker.leftStopAreaSections()),
                normalizePathSections(marker.rightStopAreaSections()),
                marker.startPoint(),
                marker.endPoint()
        );
    }

    private static String normalizeDisplayName(int markerId, String displayName) {
        String trimmedName = displayName == null ? "" : displayName.trim();
        return trimmedName.isEmpty() ? ("Platform" + markerId) : trimmedName;
    }

    private static int normalizeDwellSeconds(int dwellSeconds) {
        return Math.max(0, dwellSeconds);
    }

    private static List<PathSection> normalizePathSections(List<PathSection> pathSections) {
        if (pathSections == null || pathSections.isEmpty()) {
            return List.of();
        }

        return List.copyOf(pathSections);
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

    private static ListTag savePathSections(List<PathSection> pathSections) {
        ListTag sectionList = new ListTag();
        for (PathSection pathSection : pathSections) {
            CompoundTag sectionTag = new CompoundTag();
            saveRailSegment(sectionTag, pathSection.railSegment());
            sectionTag.putDouble("StartDistance", pathSection.startDistanceAlong());
            sectionTag.putDouble("EndDistance", pathSection.endDistanceAlong());
            sectionList.add(sectionTag);
        }

        return sectionList;
    }

    private static List<PathSection> loadPathSections(ListTag sectionList) {
        List<PathSection> pathSections = new ArrayList<>();
        for (int sectionIndex = 0; sectionIndex < sectionList.size(); sectionIndex++) {
            CompoundTag sectionTag = sectionList.getCompound(sectionIndex);
            pathSections.add(new PathSection(loadRailSegment(sectionTag), sectionTag.getDouble("StartDistance"), sectionTag.getDouble("EndDistance")));
        }

        return pathSections;
    }

    public static Vec3 stopAreaPosition(PathSection pathSection, double distanceAlong, StopAreaSide stopAreaSide) {
        RailTrace railTrace = RailTrace.build(pathSection.railSegment(), RailTrace.sampleCount(pathSection.railSegment()));
        double clampedDistance = Math.clamp(distanceAlong, 0.0, railTrace.length());
        Vec3 tangent = railTrace.sampleAtDistance(clampedDistance).tangent();
        Vec3 horizontalTangent = new Vec3(tangent.x, 0.0, tangent.z);
        if (horizontalTangent.lengthSqr() < 1.0e-9) {
            return railTrace.sampleAtDistance(clampedDistance).position();
        }

        Vec3 left = new Vec3(-horizontalTangent.z, 0.0, horizontalTangent.x).normalize();
        double offset = stopAreaSide == StopAreaSide.LEFT ? stopAreaOffset : -stopAreaOffset;
        return railTrace.sampleAtDistance(clampedDistance).position().add(left.scale(offset));
    }

    public enum StopAreaSide {
        LEFT,
        RIGHT
    }

    public record PlatformMarker(int markerId, String displayName, int dwellSeconds, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint) {}
    public record SegmentPoint(RailSegment railSegment, double distanceAlong) {}
    public record PathSection(RailSegment railSegment, double startDistanceAlong, double endDistanceAlong) {}
}
