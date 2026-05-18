package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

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
        buffer.writeUtf(marker.platformNumber(), 32);
        buffer.writeDouble(marker.stopOffsetMeters());
        writePathSections(buffer, marker.pathSections());
        writePathSections(buffer, marker.leftStopAreaSections());
        writePathSections(buffer, marker.rightStopAreaSections());
        writeSegmentPoint(buffer, marker.startPoint());
        writeSegmentPoint(buffer, marker.endPoint());
        buffer.writeBoolean(marker.linkedBlockPos() != null);
        if (marker.linkedBlockPos() != null) {
            buffer.writeBlockPos(marker.linkedBlockPos());
        }
        buffer.writeVarInt(marker.platformMarkerId());
        buffer.writeUtf(marker.stopAreaSide(), 16);
    }

    public static ScenarioMarkerData readMarker(RegistryFriendlyByteBuf buffer) {
        MarkerType markerType = buffer.readEnum(MarkerType.class);
        int markerId = buffer.readVarInt();
        String displayName = buffer.readUtf(64);
        int dwellSeconds = buffer.readVarInt();
        String platformNumber = buffer.readUtf(32);
        double stopOffsetMeters = buffer.readDouble();
        List<PathSection> pathSections = readPathSections(buffer);
        List<PathSection> leftStopAreaSections = readPathSections(buffer);
        List<PathSection> rightStopAreaSections = readPathSections(buffer);
        SegmentPoint startPoint = readSegmentPoint(buffer);
        SegmentPoint endPoint = readSegmentPoint(buffer);
        BlockPos linkedBlockPos = buffer.readBoolean() ? buffer.readBlockPos() : null;
        int platformMarkerId = buffer.readVarInt();
        String stopAreaSide = buffer.readUtf(16);
        return new ScenarioMarkerData(markerType, markerId, displayName, dwellSeconds, platformNumber, stopOffsetMeters, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint, linkedBlockPos, platformMarkerId, stopAreaSide);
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
        writeRailSegment(buffer, segmentPoint.railSegment());
        buffer.writeDouble(segmentPoint.distanceAlong());
    }

    private static SegmentPoint readSegmentPoint(RegistryFriendlyByteBuf buffer) {
        return new SegmentPoint(readRailSegment(buffer), buffer.readDouble());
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
