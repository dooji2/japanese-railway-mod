package com.dooji.jrm.scenario;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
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
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ScenarioPlatformMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_platform_markers";
    private static final int defaultDwellSeconds = 10;
    private static final int defaultMinDwellSeconds = 20;
    private static final double defaultStopOffsetMeters = 0.0;
    private static final double stopAreaOffset = 1.35;
    private static final Map<ResourceKey<Level>, ScenarioPlatformMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<PlatformMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;
    private long revision = 0L;

    public static ScenarioPlatformMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioPlatformMarkerRegistry::new, ScenarioPlatformMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioPlatformMarkerRegistry());
    }

    public static void removeInvalidMarkers(Level level) {
        ScenarioPlatformMarkerRegistry platformRegistry = get(level);
        List<Integer> removedPlatformMarkerIds = platformRegistry.removeInvalidPlatformMarkers(level);

        ScenarioSidingMarkerRegistry sidingRegistry = ScenarioSidingMarkerRegistry.get(level);
        boolean removedSidingMarkers = sidingRegistry.removeInvalidMarkers(level);
        ScenarioLinkMarkerRegistry linkRegistry = ScenarioLinkMarkerRegistry.get(level);
        boolean removedLinkMarkers = linkRegistry.removeInvalidMarkers(level);
        boolean removedPlatformDoorMarkers = !ScenarioPlatformDoorMarkerRegistry.get(level).removeInvalidMarkers(level).isEmpty();
        boolean removedSoundMarkers = ScenarioSoundMarkerRegistry.get(level).removeInvalidMarkers(level);

        boolean removedPlatformMarkers = !removedPlatformMarkerIds.isEmpty();
        if (!removedPlatformMarkers && !removedSidingMarkers && !removedLinkMarkers && !removedPlatformDoorMarkers && !removedSoundMarkers) {
            return;
        }

        if (removedPlatformMarkers) {
            ScenarioNetworkRegistry.get(level).removePlatformMarkerReferences(removedPlatformMarkerIds);
            ScenarioPlatformDoorMarkerRegistry platformDoorRegistry = ScenarioPlatformDoorMarkerRegistry.get(level);
            for (int removedPlatformMarkerId : removedPlatformMarkerIds) {
                platformDoorRegistry.removeByPlatformMarkerId(removedPlatformMarkerId);
            }
        }

        ScenarioMapPushManager.markStaticDirty(level);
    }

    public void setMarkers(List<PlatformMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (PlatformMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }
        revision++;
        setDirty();
    }

    public void addMarker(PlatformMarker marker) {
        PlatformMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        revision++;
        setDirty();
    }

    public PlatformMarker addAndReturn(PlatformMarker marker) {
        PlatformMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        revision++;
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
            revision++;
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
            revision++;
            setDirty();
            return true;
        }

        return false;
    }

    public List<PlatformMarker> markers() {
        return List.copyOf(markers);
    }

    private List<Integer> removeInvalidPlatformMarkers(Level level) {
        Set<Integer> removedMarkerIds = new HashSet<>();
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            PlatformMarker marker = markers.get(markerIndex);
            if (isValidMarker(level, marker)) {
                continue;
            }

            removedMarkerIds.add(marker.markerId());
            markers.remove(markerIndex);
        }

        if (!removedMarkerIds.isEmpty()) {
            revision++;
            setDirty();
        }

        return List.copyOf(removedMarkerIds);
    }

    public static int defaultDwellSeconds() {
        return defaultDwellSeconds;
    }

    public static int defaultMinDwellSeconds() {
        return defaultMinDwellSeconds;
    }

    public static double defaultStopOffsetMeters() {
        return defaultStopOffsetMeters;
    }

    public long revision() {
        return revision;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (PlatformMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());
            markerTag.putInt("DwellSeconds", marker.dwellSeconds());
            markerTag.putInt("MinDwellSeconds", marker.minDwellSeconds());
            markerTag.putString("PlatformNumber", marker.platformNumber());
            markerTag.putDouble("StopOffsetMeters", marker.stopOffsetMeters());
            markerTag.put("Sections", ScenarioMarkerPaths.savePathSections(marker.pathSections()));
            markerTag.put("LeftStopAreaSections", ScenarioMarkerPaths.savePathSections(marker.leftStopAreaSections()));
            markerTag.put("RightStopAreaSections", ScenarioMarkerPaths.savePathSections(marker.rightStopAreaSections()));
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
        tag.putLong("Revision", revision);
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
            int minDwellSeconds = markerTag.contains("MinDwellSeconds", Tag.TAG_INT) ? markerTag.getInt("MinDwellSeconds") : defaultMinDwellSeconds;
            String platformNumber = markerTag.getString("PlatformNumber");
            double stopOffsetMeters = markerTag.contains("StopOffsetMeters", Tag.TAG_ANY_NUMERIC) ? markerTag.getDouble("StopOffsetMeters") : defaultStopOffsetMeters;
            List<PathSection> pathSections = ScenarioMarkerPaths.loadPathSections(markerTag.getList("Sections", Tag.TAG_COMPOUND));
            List<PathSection> leftStopAreaSections = ScenarioMarkerPaths.loadPathSections(markerTag.getList("LeftStopAreaSections", Tag.TAG_COMPOUND));
            List<PathSection> rightStopAreaSections = ScenarioMarkerPaths.loadPathSections(markerTag.getList("RightStopAreaSections", Tag.TAG_COMPOUND));

            CompoundTag startTag = markerTag.getCompound("StartPoint");
            SegmentPoint startPoint = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(startTag), startTag.getDouble("Distance"));

            CompoundTag endTag = markerTag.getCompound("EndPoint");
            SegmentPoint endPoint = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(endTag), endTag.getDouble("Distance"));

            PlatformMarker loadedMarker = new PlatformMarker(markerId, displayName, dwellSeconds, minDwellSeconds, platformNumber, stopOffsetMeters, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
            PlatformMarker normalizedMarker = registry.normalizeMarker(loadedMarker);
            registry.markers.add(normalizedMarker);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        registry.revision = tag.getLong("Revision");
        return registry;
    }

    private PlatformMarker normalizeMarker(PlatformMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        return new PlatformMarker(
                markerId,
                normalizeDisplayName(markerId, marker.displayName()),
                normalizeDwellSeconds(marker.dwellSeconds()),
                normalizeMinDwellSeconds(marker.minDwellSeconds()),
                normalizePlatformNumber(marker.platformNumber()),
                normalizeStopOffsetMeters(marker.stopOffsetMeters()),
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

    private static int normalizeMinDwellSeconds(int minDwellSeconds) {
        return Math.max(0, minDwellSeconds);
    }

    private static String normalizePlatformNumber(String platformNumber) {
        return platformNumber == null ? "" : platformNumber.trim();
    }

    private static double normalizeStopOffsetMeters(double stopOffsetMeters) {
        return Double.isFinite(stopOffsetMeters) && stopOffsetMeters >= 0.0 ? stopOffsetMeters : defaultStopOffsetMeters;
    }

    private static List<PathSection> normalizePathSections(List<PathSection> pathSections) {
        if (pathSections == null || pathSections.isEmpty()) {
            return List.of();
        }

        return List.copyOf(pathSections);
    }

    private static boolean isValidMarker(Level level, PlatformMarker marker) {
        if (!areValidPathSections(level, marker.pathSections(), false)) {
            return false;
        }

        if (!areValidPathSections(level, marker.leftStopAreaSections(), true)) {
            return false;
        }

        if (!areValidPathSections(level, marker.rightStopAreaSections(), true)) {
            return false;
        }

        if (!isValidSegmentPoint(level, marker.startPoint())) {
            return false;
        }

        return isValidSegmentPoint(level, marker.endPoint());
    }

    static boolean areValidPathSections(Level level, List<PathSection> pathSections, boolean allowEmpty) {
        if (pathSections == null || pathSections.isEmpty()) {
            return allowEmpty;
        }

        for (PathSection pathSection : pathSections) {
            if (!isValidPathSection(level, pathSection)) {
                return false;
            }
        }

        return true;
    }

    static boolean isValidSegmentPoint(Level level, SegmentPoint segmentPoint) {
        return segmentPoint != null && isValidRailSegment(level, segmentPoint.railSegment());
    }

    private static boolean isValidPathSection(Level level, PathSection pathSection) {
        return pathSection != null && isValidRailSegment(level, pathSection.railSegment());
    }

    private static boolean isValidRailSegment(Level level, RailSegment railSegment) {
        if (railSegment == null) {
            return false;
        }

        RailSegment currentSegment = RailNetworkRegistry.get(level).createSegment(railSegment.startPos(), railSegment.endPos());
        return currentSegment != null;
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

    public static Vec3 stopAreaPosition(SegmentPoint segmentPoint, StopAreaSide stopAreaSide) {
        if (segmentPoint == null) {
            return null;
        }

        return stopAreaPosition(new PathSection(segmentPoint.railSegment(), segmentPoint.distanceAlong(), segmentPoint.distanceAlong()), segmentPoint.distanceAlong(), stopAreaSide);
    }

    public enum StopAreaSide {
        LEFT,
        RIGHT
    }

    public record PlatformMarker(int markerId, String displayName, int dwellSeconds, int minDwellSeconds, String platformNumber, double stopOffsetMeters, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint) {}
}
