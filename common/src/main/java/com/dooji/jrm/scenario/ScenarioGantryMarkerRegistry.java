package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioGantryMarkerRegistry extends SavedData {
    public static final double maxConnectionDistance = 50.0;
    public static final double maxConnectionDistanceSquared = maxConnectionDistance * maxConnectionDistance;
    private static final String dataName = "jrm_scenario_gantry_markers";
    private static final Map<ResourceKey<Level>, ScenarioGantryMarkerRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<GantryMarker> markers = new ArrayList<>();
    private final Map<Long, List<PathSection>> catenarySectionsBySegment = new HashMap<>();
    private int nextMarkerId = 1;

    public static ScenarioGantryMarkerRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioGantryMarkerRegistry::new, ScenarioGantryMarkerRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioGantryMarkerRegistry());
    }

    public void setMarkers(List<GantryMarker> nextMarkers) {
        markers.clear();
        markers.addAll(nextMarkers);
        catenarySectionsBySegment.clear();
        nextMarkerId = 1;
        for (GantryMarker marker : markers) {
            nextMarkerId = Math.max(nextMarkerId, marker.markerId() + 1);
            addCatenarySections(marker.connections());
        }

        setDirty();
    }

    public GantryMarker addAndReturn(GantryMarker marker) {
        GantryMarker normalized = normalizeMarker(marker);
        markers.add(normalized);
        addCatenarySections(normalized.connections());
        setDirty();
        return normalized;
    }

    public boolean updateMarker(GantryMarker updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            if (markers.get(markerIndex).markerId() != updatedMarker.markerId()) {
                continue;
            }

            GantryMarker marker = markers.get(markerIndex);
            GantryMarker normalized = normalizeMarker(updatedMarker);
            removeCatenarySections(marker.connections());
            addCatenarySections(normalized.connections());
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

            GantryMarker removedMarker = markers.remove(markerIndex);
            removeCatenarySections(removedMarker.connections());
            for (int otherMarkerIndex = 0; otherMarkerIndex < markers.size(); otherMarkerIndex++) {
                GantryMarker marker = markers.get(otherMarkerIndex);
                GantryMarker updatedMarker = marker.withoutConnectionsTo(markerId);
                if (!updatedMarker.equals(marker)) {
                    removeCatenarySections(marker.connections());
                    addCatenarySections(updatedMarker.connections());
                    markers.set(otherMarkerIndex, updatedMarker);
                }
            }

            setDirty();
            return true;
        }

        return false;
    }

    public List<GantryMarker> markers() {
        return List.copyOf(markers);
    }

    public GantryMarker marker(int markerId) {
        for (GantryMarker marker : markers) {
            if (marker.markerId() == markerId) {
                return marker;
            }
        }

        return null;
    }

    public boolean hasCatenary(RailAnchor railAnchor) {
        List<PathSection> pathSections = catenarySectionsBySegment.get(RailSegmentIndex.pairKey(railAnchor.startPos(), railAnchor.endPos()));
        return pathSections != null && ScenarioMarkerPaths.contains(pathSections, railAnchor, 0.0);
    }

    public GantryMarker removeConnection(int markerId, GantryConnectionSelection selection) {
        int ownerMarkerId = Math.min(markerId, selection.otherMarkerId());
        GantryConnectionSelection normalized = markerId == ownerMarkerId ? selection : selection.reverse(markerId);
        GantryMarker owner = marker(ownerMarkerId);
        List<GantryConnection> connections = new ArrayList<>(owner.connections());
        if (!connections.removeIf(connection -> connection.selection().equals(normalized))) {
            return null;
        }

        GantryMarker updatedMarker = owner.withConnections(connections);
        updateMarker(updatedMarker);
        return updatedMarker;
    }

    public GantryMarker addConnection(int markerId, GantryConnectionSelection selection, List<PathSection> pathSections) {
        int ownerMarkerId = Math.min(markerId, selection.otherMarkerId());
        GantryConnectionSelection normalized = markerId == ownerMarkerId ? selection : selection.reverse(markerId);
        GantryMarker owner = marker(ownerMarkerId);
        List<GantryConnection> connections = new ArrayList<>(owner.connections());
        connections.add(normalized.connection(pathSections));

        GantryMarker updatedMarker = owner.withConnections(connections);
        updateMarker(updatedMarker);
        return updatedMarker;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();
        for (GantryMarker marker : markers) {
            CompoundTag markerTag = new CompoundTag();
            markerTag.putInt("MarkerId", marker.markerId());
            markerTag.putString("ModelId", marker.modelId().toString());
            markerTag.putDouble("PositionX", marker.position().x);
            markerTag.putDouble("PositionY", marker.position().y);
            markerTag.putDouble("PositionZ", marker.position().z);
            markerTag.putFloat("Yaw", marker.yaw());
            ListTag trackPointList = new ListTag();
            for (SegmentPoint trackPoint : marker.trackPoints()) {
                CompoundTag trackPointTag = new CompoundTag();
                ScenarioMarkerPaths.saveRailSegment(trackPointTag, trackPoint.railSegment());
                trackPointTag.putDouble("Distance", trackPoint.distanceAlong());
                trackPointList.add(trackPointTag);
            }
            markerTag.put("TrackPoints", trackPointList);

            ListTag connectionList = new ListTag();
            for (GantryConnection connection : marker.connections()) {
                CompoundTag connectionTag = new CompoundTag();
                connectionTag.putString("Type", connection.type().name());
                connectionTag.putInt("OtherMarkerId", connection.otherMarkerId());
                connectionTag.putString("FirstPart", connection.firstPart());
                connectionTag.putString("SecondPart", connection.secondPart());
                connectionTag.putString("OtherFirstPart", connection.otherFirstPart());
                connectionTag.putString("OtherSecondPart", connection.otherSecondPart());
                connectionTag.put("Sections", ScenarioMarkerPaths.savePathSections(connection.pathSections()));
                connectionList.add(connectionTag);
            }
            markerTag.put("Connections", connectionList);
            markerList.add(markerTag);
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static ScenarioGantryMarkerRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioGantryMarkerRegistry registry = new ScenarioGantryMarkerRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);
        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);
            List<SegmentPoint> trackPoints = new ArrayList<>();
            ListTag trackPointList = markerTag.getList("TrackPoints", Tag.TAG_COMPOUND);
            for (int trackPointIndex = 0; trackPointIndex < trackPointList.size(); trackPointIndex++) {
                CompoundTag trackPointTag = trackPointList.getCompound(trackPointIndex);
                trackPoints.add(new SegmentPoint(ScenarioMarkerPaths.loadRailSegment(trackPointTag), trackPointTag.getDouble("Distance")));
            }

            if (trackPoints.isEmpty()) {
                continue;
            }

            List<GantryConnection> connections = new ArrayList<>();
            ListTag connectionList = markerTag.getList("Connections", Tag.TAG_COMPOUND);
            for (int connectionIndex = 0; connectionIndex < connectionList.size(); connectionIndex++) {
                CompoundTag connectionTag = connectionList.getCompound(connectionIndex);
                connections.add(new GantryConnection(
                        WireType.valueOf(connectionTag.getString("Type")),
                        connectionTag.getInt("OtherMarkerId"),
                        connectionTag.getString("FirstPart"),
                        connectionTag.getString("SecondPart"),
                        connectionTag.getString("OtherFirstPart"),
                        connectionTag.getString("OtherSecondPart"),
                        ScenarioMarkerPaths.loadPathSections(connectionTag.getList("Sections", Tag.TAG_COMPOUND))
                ));
            }

            ResourceLocation modelId = ResourceLocation.parse(markerTag.getString("ModelId"));
            Vec3 position = new Vec3(markerTag.getDouble("PositionX"), markerTag.getDouble("PositionY"), markerTag.getDouble("PositionZ"));
            GantryMarker marker = new GantryMarker(markerTag.getInt("MarkerId"), modelId, position, markerTag.getFloat("Yaw"), trackPoints, connections);
            GantryMarker normalizedMarker = registry.normalizeMarker(marker);
            registry.markers.add(normalizedMarker);
            registry.addCatenarySections(normalizedMarker.connections());
            registry.nextMarkerId = Math.max(registry.nextMarkerId, normalizedMarker.markerId() + 1);
        }

        return registry;
    }

    private void addCatenarySections(List<GantryConnection> connections) {
        for (GantryConnection connection : connections) {
            if (connection.type() != WireType.CATENARY) {
                continue;
            }

            for (PathSection pathSection : connection.pathSections()) {
                long segmentKey = RailSegmentIndex.pairKey(pathSection.railSegment().startPos(), pathSection.railSegment().endPos());
                catenarySectionsBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>()).add(pathSection);
            }
        }
    }

    private void removeCatenarySections(List<GantryConnection> connections) {
        for (GantryConnection connection : connections) {
            if (connection.type() != WireType.CATENARY) {
                continue;
            }

            for (PathSection pathSection : connection.pathSections()) {
                long segmentKey = RailSegmentIndex.pairKey(pathSection.railSegment().startPos(), pathSection.railSegment().endPos());
                List<PathSection> pathSections = catenarySectionsBySegment.get(segmentKey);
                pathSections.remove(pathSection);
                if (pathSections.isEmpty()) {
                    catenarySectionsBySegment.remove(segmentKey);
                }
            }
        }
    }

    private GantryMarker normalizeMarker(GantryMarker marker) {
        int markerId = marker.markerId() > 0 ? marker.markerId() : nextMarkerId++;
        return new GantryMarker(markerId, marker.modelId(), marker.position(), marker.yaw(), List.copyOf(marker.trackPoints()), List.copyOf(marker.connections()));
    }

    public static boolean isValidMarker(Level level, GantryMarker marker) {
        if (marker == null || marker.modelId() == null || marker.position() == null) {
            return false;
        }

        if (!Double.isFinite(marker.position().x) || !Double.isFinite(marker.position().y) || !Double.isFinite(marker.position().z)) {
            return false;
        }

        if (!Float.isFinite(marker.yaw()) || marker.trackPoints().isEmpty()) {
            return false;
        }

        for (SegmentPoint trackPoint : marker.trackPoints()) {
            if (!ScenarioPlatformMarkerRegistry.isValidSegmentPoint(level, trackPoint)) {
                return false;
            }
        }

        return true;
    }

    public record GantryMarker(int markerId, ResourceLocation modelId, Vec3 position, float yaw, List<SegmentPoint> trackPoints, List<GantryConnection> connections) {
        public GantryMarker withConnections(List<GantryConnection> connections) {
            return new GantryMarker(markerId, modelId, position, yaw, trackPoints, List.copyOf(connections));
        }

        public GantryMarker withoutConnectionsTo(int otherMarkerId) {
            List<GantryConnection> nextConnections = new ArrayList<>();
            for (GantryConnection connection : connections) {
                if (connection.otherMarkerId() != otherMarkerId) {
                    nextConnections.add(connection);
                }
            }

            if (nextConnections.size() == connections.size()) {
                return this;
            }

            return withConnections(nextConnections);
        }
    }

    public record GantryConnection(WireType type, int otherMarkerId, String firstPart, String secondPart, String otherFirstPart, String otherSecondPart, List<PathSection> pathSections) {
        public GantryConnection {
            pathSections = List.copyOf(pathSections);
        }

        public GantryConnectionSelection selection() {
            return new GantryConnectionSelection(type, otherMarkerId, firstPart, secondPart, otherFirstPart, otherSecondPart);
        }
    }

    public record GantryConnectionSelection(WireType type, int otherMarkerId, String firstPart, String secondPart, String otherFirstPart, String otherSecondPart) {
        public GantryConnection connection(List<PathSection> pathSections) {
            return new GantryConnection(type, otherMarkerId, firstPart, secondPart, otherFirstPart, otherSecondPart, pathSections);
        }

        public GantryConnectionSelection reverse(int otherMarkerId) {
            return new GantryConnectionSelection(type, otherMarkerId, otherFirstPart, otherSecondPart, firstPart, secondPart);
        }
    }

    public enum WireType {
        CATENARY,
        AUXILIARY
    }
}
