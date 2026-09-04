package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailSegment;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record RailSegmentsSyncPayload(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, List<SegmentData> segments) implements CustomPacketPayload {
    public static final Type<RailSegmentsSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "rail_segments_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailSegmentsSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.minX());
                buffer.writeVarInt(payload.maxX());
                buffer.writeVarInt(payload.minY());
                buffer.writeVarInt(payload.maxY());
                buffer.writeVarInt(payload.minZ());
                buffer.writeVarInt(payload.maxZ());
                buffer.writeVarInt(payload.segments().size());
                for (SegmentData segmentData : payload.segments()) {
                    RailSegment railSegment = segmentData.railSegment();
                    buffer.writeBlockPos(railSegment.startPos());
                    buffer.writeBlockPos(railSegment.endPos());
                    buffer.writeEnum(railSegment.startFacing());
                    buffer.writeEnum(railSegment.endFacing());
                    buffer.writeResourceLocation(segmentData.modelId());
                    buffer.writeDouble(segmentData.railHeight());
                    buffer.writeBoolean(segmentData.electrified());
                    buffer.writeDouble(segmentData.cant().start());
                    buffer.writeDouble(segmentData.cant().target());
                    buffer.writeDouble(segmentData.cant().end());
                    buffer.writeDouble(segmentData.cant().gauge());
                }
            },
            buffer -> {
                int minX = buffer.readVarInt();
                int maxX = buffer.readVarInt();
                int minY = buffer.readVarInt();
                int maxY = buffer.readVarInt();
                int minZ = buffer.readVarInt();
                int maxZ = buffer.readVarInt();
                int segmentCount = buffer.readVarInt();
                List<SegmentData> segments = new ArrayList<>(segmentCount);
                for (int segmentIndex = 0; segmentIndex < segmentCount; segmentIndex++) {
                    segments.add(new SegmentData(
                            new RailSegment(
                                    buffer.readBlockPos(),
                                    buffer.readBlockPos(),
                                    buffer.readEnum(Direction.class),
                                    buffer.readEnum(Direction.class)
                            ),
                            buffer.readResourceLocation(),
                            buffer.readDouble(),
                            buffer.readBoolean(),
                            new RailGeometry.RailCant(buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble())
                    ));
                }

                return new RailSegmentsSyncPayload(minX, maxX, minY, maxY, minZ, maxZ, segments);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record SegmentData(
            RailSegment railSegment, ResourceLocation modelId, double railHeight, boolean electrified,
            RailGeometry.RailCant cant
    ) {}
}
