package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.SegmentPoint;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ScenarioPlatformMarkersSyncPayload(List<PlatformMarker> markers) implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkersSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_markers_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkersSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markers().size());
                for (PlatformMarker marker : payload.markers()) {
                    writeMarker(buffer, marker);
                }
            },
            buffer -> {
                int markerCount = buffer.readVarInt();
                List<PlatformMarker> markers = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    markers.add(readMarker(buffer));
                }

                return new ScenarioPlatformMarkersSyncPayload(markers);
            }
    );

    private static void writeMarker(RegistryFriendlyByteBuf buffer, PlatformMarker marker) {
        buffer.writeVarInt(marker.markerId());
        buffer.writeUtf(marker.displayName(), 64);
        buffer.writeVarInt(marker.pathSections().size());
        for (PathSection pathSection : marker.pathSections()) {
            writePathSection(buffer, pathSection);
        }

        writeSegmentPoint(buffer, marker.startPoint());
        writeSegmentPoint(buffer, marker.endPoint());
    }

    private static PlatformMarker readMarker(RegistryFriendlyByteBuf buffer) {
        int markerId = buffer.readVarInt();
        String displayName = buffer.readUtf(64);
        int sectionCount = buffer.readVarInt();
        List<PathSection> pathSections = new ArrayList<>(sectionCount);
        for (int sectionIndex = 0; sectionIndex < sectionCount; sectionIndex++) {
            pathSections.add(readPathSection(buffer));
        }

        SegmentPoint startPoint = readSegmentPoint(buffer);
        SegmentPoint endPoint = readSegmentPoint(buffer);
        return new PlatformMarker(markerId, displayName, pathSections, startPoint, endPoint);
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
