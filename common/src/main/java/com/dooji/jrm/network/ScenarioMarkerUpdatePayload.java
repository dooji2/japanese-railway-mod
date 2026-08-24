package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record ScenarioMarkerUpdatePayload(ScenarioMarkerData marker) implements CustomPacketPayload {
    public static final Type<ScenarioMarkerUpdatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_marker_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkerUpdatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> writeMarker(buffer, payload.marker()),
            buffer -> new ScenarioMarkerUpdatePayload(readMarker(buffer))
    );

    public static void writeMarker(RegistryFriendlyByteBuf buffer, ScenarioMarkerData marker) {
        buffer.writeEnum(marker.markerType());
        buffer.writeVarInt(marker.markerId());
        buffer.writeUtf(marker.displayName(), 64);
        buffer.writeVarInt(marker.dwellSeconds());
        buffer.writeVarInt(marker.minDwellSeconds());
        buffer.writeUtf(marker.platformNumber(), 32);
        buffer.writeDouble(marker.stopOffsetMeters());
        writePathSections(buffer, marker.pathSections());
        writePathSections(buffer, marker.leftStopAreaSections());
        writePathSections(buffer, marker.rightStopAreaSections());
        writeSegmentPoint(buffer, marker.startPoint());
        writeSegmentPoint(buffer, marker.endPoint());
        writeBlockPos(buffer, marker.linkedBlockPos());
        buffer.writeVarInt(marker.platformMarkerId());
        buffer.writeUtf(marker.stopAreaSide(), 16);
        writeBlockPos(buffer, marker.soundSupportBlockPos());
        writeVec3(buffer, marker.soundPosition());
        buffer.writeDouble(marker.soundHorizontalRadius());
        buffer.writeDouble(marker.soundVerticalTop());
        buffer.writeDouble(marker.soundVerticalBottom());
        buffer.writeUtf(marker.soundId(), 256);
        buffer.writeDouble(marker.soundIntervalSeconds());
        writeGantryMarker(buffer, marker.gantryMarker());
    }

    public static ScenarioMarkerData readMarker(RegistryFriendlyByteBuf buffer) {
        MarkerType markerType = buffer.readEnum(MarkerType.class);
        int markerId = buffer.readVarInt();
        String displayName = buffer.readUtf(64);
        int dwellSeconds = buffer.readVarInt();
        int minDwellSeconds = buffer.readVarInt();
        String platformNumber = buffer.readUtf(32);
        double stopOffsetMeters = buffer.readDouble();
        List<PathSection> pathSections = readPathSections(buffer);
        List<PathSection> leftStopAreaSections = readPathSections(buffer);
        List<PathSection> rightStopAreaSections = readPathSections(buffer);
        SegmentPoint startPoint = readSegmentPoint(buffer);
        SegmentPoint endPoint = readSegmentPoint(buffer);
        BlockPos linkedBlockPos = readBlockPos(buffer);
        int platformMarkerId = buffer.readVarInt();
        String stopAreaSide = buffer.readUtf(16);
        BlockPos soundSupportBlockPos = readBlockPos(buffer);
        Vec3 soundPosition = readVec3(buffer);
        double soundHorizontalRadius = buffer.readDouble();
        double soundVerticalTop = buffer.readDouble();
        double soundVerticalBottom = buffer.readDouble();
        String soundId = buffer.readUtf(256);
        double soundIntervalSeconds = buffer.readDouble();
        GantryMarker gantryMarker = readGantryMarker(buffer, markerId);
        return new ScenarioMarkerData(markerType, markerId, displayName, dwellSeconds, minDwellSeconds, platformNumber, stopOffsetMeters, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint, linkedBlockPos, platformMarkerId, stopAreaSide, soundSupportBlockPos, soundPosition, soundHorizontalRadius, soundVerticalTop, soundVerticalBottom, soundId, soundIntervalSeconds, gantryMarker);
    }

    private static void writeGantryMarker(RegistryFriendlyByteBuf buffer, GantryMarker marker) {
        buffer.writeBoolean(marker != null);
        if (marker == null) {
            return;
        }

        buffer.writeResourceLocation(marker.modelId());
        writeVec3(buffer, marker.position());
        buffer.writeFloat(marker.yaw());
        buffer.writeVarInt(marker.trackPoints().size());
        for (SegmentPoint trackPoint : marker.trackPoints()) {
            writeSegmentPoint(buffer, trackPoint);
        }

        buffer.writeVarInt(marker.connections().size());
        for (GantryConnection connection : marker.connections()) {
            ScenarioGantryConnectionPayload.writeSelection(buffer, connection.selection());
            writePathSections(buffer, connection.pathSections());
        }
    }

    private static GantryMarker readGantryMarker(RegistryFriendlyByteBuf buffer, int markerId) {
        if (!buffer.readBoolean()) {
            return null;
        }

        ResourceLocation modelId = buffer.readResourceLocation();
        Vec3 position = readVec3(buffer);
        float yaw = buffer.readFloat();
        int trackPointCount = buffer.readVarInt();
        List<SegmentPoint> trackPoints = new ArrayList<>(trackPointCount);
        for (int trackPointIndex = 0; trackPointIndex < trackPointCount; trackPointIndex++) {
            trackPoints.add(readSegmentPoint(buffer));
        }

        int connectionCount = buffer.readVarInt();
        List<GantryConnection> connections = new ArrayList<>(connectionCount);
        for (int connectionIndex = 0; connectionIndex < connectionCount; connectionIndex++) {
            connections.add(ScenarioGantryConnectionPayload.readSelection(buffer).connection(readPathSections(buffer)));
        }

        return new GantryMarker(markerId, modelId, position, yaw, trackPoints, connections);
    }

    private static void writePathSections(RegistryFriendlyByteBuf buffer, List<PathSection> pathSections) {
        buffer.writeVarInt(pathSections.size());
        for (PathSection pathSection : pathSections) {
            writePathSection(buffer, pathSection);
        }
    }

    private static List<PathSection> readPathSections(RegistryFriendlyByteBuf buffer) {
        int sectionCount = buffer.readVarInt();
        List<PathSection> pathSections = new ArrayList<>(sectionCount);
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            pathSections.add(readPathSection(buffer));
        }

        return pathSections;
    }

    private static void writePathSection(RegistryFriendlyByteBuf buffer, PathSection pathSection) {
        writeRailSegment(buffer, pathSection.railSegment());
        buffer.writeDouble(pathSection.startDistanceAlong());
        buffer.writeDouble(pathSection.endDistanceAlong());
    }

    private static PathSection readPathSection(RegistryFriendlyByteBuf buffer) {
        return new PathSection(readRailSegment(buffer), buffer.readDouble(), buffer.readDouble());
    }

    private static void writeSegmentPoint(RegistryFriendlyByteBuf buffer, SegmentPoint segmentPoint) {
        buffer.writeBoolean(segmentPoint != null);
        if (segmentPoint == null) {
            return;
        }

        writeRailSegment(buffer, segmentPoint.railSegment());
        buffer.writeDouble(segmentPoint.distanceAlong());
    }

    private static SegmentPoint readSegmentPoint(RegistryFriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return null;
        }

        return new SegmentPoint(readRailSegment(buffer), buffer.readDouble());
    }

    private static void writeBlockPos(RegistryFriendlyByteBuf buffer, BlockPos blockPos) {
        buffer.writeBoolean(blockPos != null);
        if (blockPos != null) {
            buffer.writeBlockPos(blockPos);
        }
    }

    private static BlockPos readBlockPos(RegistryFriendlyByteBuf buffer) {
        return buffer.readBoolean() ? buffer.readBlockPos() : null;
    }

    private static void writeVec3(RegistryFriendlyByteBuf buffer, Vec3 vec3) {
        buffer.writeBoolean(vec3 != null);
        if (vec3 != null) {
            buffer.writeDouble(vec3.x);
            buffer.writeDouble(vec3.y);
            buffer.writeDouble(vec3.z);
        }
    }

    private static Vec3 readVec3(RegistryFriendlyByteBuf buffer) {
        return buffer.readBoolean() ? new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()) : null;
    }

    private static void writeRailSegment(RegistryFriendlyByteBuf buffer, RailSegment railSegment) {
        buffer.writeBlockPos(railSegment.startPos());
        buffer.writeBlockPos(railSegment.endPos());
        buffer.writeEnum(railSegment.startFacing());
        buffer.writeEnum(railSegment.endFacing());
    }

    private static RailSegment readRailSegment(RegistryFriendlyByteBuf buffer) {
        return new RailSegment(buffer.readBlockPos(), buffer.readBlockPos(), buffer.readEnum(Direction.class), buffer.readEnum(Direction.class));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
