package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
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

public final class ScenarioPlatformDoorMarkerRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_platform_door_markers";
    private static final Map<ResourceKey<Level>, ScenarioPlatformDoorMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<PlatformDoorMarker> markers = new ArrayList<>();
    private int nextMarkerId = 1;

    public static ScenarioPlatformDoorMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioPlatformDoorMarkerRegistry::new, ScenarioPlatformDoorMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioPlatformDoorMarkerRegistry());
    }

    public void setMarkers(List<PlatformDoorMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        nextMarkerId = 1;
        for (PlatformDoorMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
        }

        setDirty();
    }

    public PlatformDoorMarker addAndReturn(PlatformDoorMarker marker) {
        PlatformDoorMarker normalized = normalizeMarker(marker);
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            PlatformDoorMarker existing = markers.get(markerIndex);
            if (existing.platformMarkerId() != normalized.platformMarkerId() || existing.side() != normalized.side()) {
                continue;
            }

            PlatformDoorMarker replacement = new PlatformDoorMarker(existing.markerId(), normalized.displayName(), normalized.platformMarkerId(), normalized.side(), normalized.point());
            markers.set(markerIndex, replacement);
            setDirty();
            return replacement;
        }

        markers.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean updateMarker(PlatformDoorMarker updatedMarker) {
        PlatformDoorMarker normalized = normalizeMarker(updatedMarker);
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            PlatformDoorMarker existing = markers.get(markerIndex);
            if (existing.markerId() != normalized.markerId()) {
                continue;
            }

            for (int otherIndex = 0; otherIndex < markers.size(); otherIndex++) {
                if (otherIndex == markerIndex) {
                    continue;
                }

                PlatformDoorMarker other = markers.get(otherIndex);
                if (other.platformMarkerId() == normalized.platformMarkerId() && other.side() == normalized.side()) {
                    markers.remove(otherIndex);
                    if (otherIndex < markerIndex) {
                        markerIndex--;
                    }
                    break;
                }
            }

            markers.set(markerIndex, normalized);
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

    public List<PlatformDoorMarker> removeByPlatformMarkerId(int platformMarkerId) {
        List<PlatformDoorMarker> removed = new ArrayList<>();
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            PlatformDoorMarker marker = markers.get(markerIndex);
            if (marker.platformMarkerId() != platformMarkerId) {
                continue;
            }

            removed.add(markers.remove(markerIndex));
        }

        if (!removed.isEmpty()) {
            setDirty();
        }

        return List.copyOf(removed);
    }

    public List<PlatformDoorMarker> removeInvalidMarkers(Level level) {
        List<PlatformDoorMarker> removed = new ArrayList<>();
        for (int markerIndex = markers.size() - 1; markerIndex >= 0; markerIndex--) {
            PlatformDoorMarker marker = markers.get(markerIndex);
            if (isValidMarker(level, marker)) {
                continue;
            }

            removed.add(markers.remove(markerIndex));
        }

        if (!removed.isEmpty()) {
            setDirty();
        }

        return List.copyOf(removed);
    }

    public PlatformDoorMarker marker(int markerId) {
        for (PlatformDoorMarker marker : markers) {
            if (marker.markerId() == markerId) {
                return marker;
            }
        }

        return null;
    }

    public PlatformDoorMarker marker(int platformMarkerId, StopAreaSide side) {
        for (PlatformDoorMarker marker : markers) {
            if (marker.platformMarkerId() == platformMarkerId && marker.side() == side) {
                return marker;
            }
        }

        return null;
    }

    public List<PlatformDoorMarker> markers() {
        return List.copyOf(markers);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (PlatformDoorMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("DisplayName", marker.displayName());
            markerTag.putInt("PlatformMarkerId", marker.platformMarkerId());
            markerTag.putString("Side", marker.side().name());

            CompoundTag pointTag = new CompoundTag();
            ScenarioMarkerPaths.saveRailSegment(pointTag, marker.point().railSegment());
            pointTag.putDouble("Distance", marker.point().distanceAlong());
            markerTag.put("Point", pointTag);
            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioPlatformDoorMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioPlatformDoorMarkerRegistry registry = new ScenarioPlatformDoorMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            int markerId = markerTag.getInt("MarkerId");
            String displayName = markerTag.getString("DisplayName");
            int platformMarkerId = markerTag.getInt("PlatformMarkerId");
            StopAreaSide side = parseSide(markerTag.getString("Side"));
            CompoundTag pointTag = markerTag.getCompound("Point");
            SegmentPoint point = new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(pointTag), pointTag.getDouble("Distance"));
            PlatformDoorMarker normalized = registry.normalizeMarker(new PlatformDoorMarker(markerId, displayName, platformMarkerId, side, point));
            registry.markers.add(normalized);
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalized.markerId() + 1);
        }

        return registry;
    }

    private PlatformDoorMarker normalizeMarker(PlatformDoorMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        String displayName = marker.displayName() == null ? "" : marker.displayName().trim();
        return new PlatformDoorMarker(markerId, displayName, Math.max(0, marker.platformMarkerId()), marker.side(), marker.point());
    }

    private static boolean isValidMarker(Level level, PlatformDoorMarker marker) {
        if (marker == null || marker.side() == null || marker.point() == null || marker.platformMarkerId() <= 0) {
            return false;
        }

        if (!ScenarioPlatformMarkerRegistry.isValidSegmentPoint(level, marker.point())) {
            return false;
        }

        PlatformMarker platformMarker = null;
        for (PlatformMarker candidate : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            if (candidate.markerId() == marker.platformMarkerId()) {
                platformMarker = candidate;
                break;
            }
        }

        if (platformMarker == null) {
            return false;
        }

        return isPointOnPlatform(platformMarker, marker.point());
    }

    private static boolean isPointOnPlatform(PlatformMarker platformMarker, SegmentPoint point) {
        for (ScenarioMarkerPaths.PathSection pathSection : platformMarker.pathSections()) {
            Double resolvedDistance = ScenarioMarkerPaths.resolveDistanceAlong(pathSection.railSegment(), point);
            if (resolvedDistance == null) {
                continue;
            }

            double minDistance = Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) - 0.25;
            double maxDistance = Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) + 0.25;
            if (resolvedDistance >= minDistance && resolvedDistance <= maxDistance) {
                return true;
            }
        }

        return false;
    }

    private static StopAreaSide parseSide(String raw) {
        if ("RIGHT".equalsIgnoreCase(raw)) {
            return StopAreaSide.RIGHT;
        }

        return StopAreaSide.LEFT;
    }

    public record PlatformDoorMarker(int markerId, String displayName, int platformMarkerId, StopAreaSide side, SegmentPoint point) {}
}
