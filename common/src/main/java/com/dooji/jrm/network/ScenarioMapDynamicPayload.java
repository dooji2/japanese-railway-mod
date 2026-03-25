package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ScenarioMapDynamicPayload(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, List<ScenarioMapDataPayload.Marker> markers, List<ScenarioMapDataPayload.TrainMarker> trains) implements CustomPacketPayload {
    public static final Type<ScenarioMapDynamicPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_map_dynamic"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMapDynamicPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.minX());
                buffer.writeVarInt(payload.maxX());
                buffer.writeVarInt(payload.minY());
                buffer.writeVarInt(payload.maxY());
                buffer.writeVarInt(payload.minZ());
                buffer.writeVarInt(payload.maxZ());

                buffer.writeVarInt(payload.lines().size());
                for (ScenarioMapDataPayload.Line line : payload.lines()) {
                    buffer.writeDouble(line.x1());
                    buffer.writeDouble(line.z1());
                    buffer.writeDouble(line.x2());
                    buffer.writeDouble(line.z2());
                    buffer.writeInt(line.color());
                }

                buffer.writeVarInt(payload.markers().size());
                for (ScenarioMapDataPayload.Marker marker : payload.markers()) {
                    buffer.writeDouble(marker.x());
                    buffer.writeDouble(marker.z());
                    buffer.writeVarInt(marker.kind());
                    buffer.writeDouble(marker.dirX());
                    buffer.writeDouble(marker.dirZ());
                }

                buffer.writeVarInt(payload.trains().size());
                for (ScenarioMapDataPayload.TrainMarker train : payload.trains()) {
                    buffer.writeUUID(train.trainId());
                    buffer.writeUUID(train.consistId());
                    buffer.writeVarInt(train.consistIndex());
                    buffer.writeDouble(train.x());
                    buffer.writeDouble(train.z());
                    buffer.writeDouble(train.dirX());
                    buffer.writeDouble(train.dirZ());
                    buffer.writeDouble(train.length());
                    buffer.writeBoolean(train.locomotive());
                }
            },
            buffer -> {
                int minX = buffer.readVarInt();
                int maxX = buffer.readVarInt();
                int minY = buffer.readVarInt();
                int maxY = buffer.readVarInt();
                int minZ = buffer.readVarInt();
                int maxZ = buffer.readVarInt();

                int lineCount = buffer.readVarInt();
                List<ScenarioMapDataPayload.Line> lines = new ArrayList<>(lineCount);
                for (int lineIndex = 0; lineIndex < lineCount; lineIndex++) {
                    lines.add(new ScenarioMapDataPayload.Line(
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readInt()
                    ));
                }

                int markerCount = buffer.readVarInt();
                List<ScenarioMapDataPayload.Marker> markers = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    markers.add(new ScenarioMapDataPayload.Marker(
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readVarInt(),
                            buffer.readDouble(),
                            buffer.readDouble()
                    ));
                }

                int trainCount = buffer.readVarInt();
                List<ScenarioMapDataPayload.TrainMarker> trains = new ArrayList<>(trainCount);
                for (int trainIndex = 0; trainIndex < trainCount; trainIndex++) {
                    trains.add(new ScenarioMapDataPayload.TrainMarker(
                            buffer.readUUID(),
                            buffer.readUUID(),
                            buffer.readVarInt(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readBoolean()
                    ));
                }

                return new ScenarioMapDynamicPayload(minX, maxX, minY, maxY, minZ, maxZ, lines, markers, trains);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
