package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScenarioMapDataPayload(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, List<Line> lines, List<Marker> markers, List<Label> labels) implements CustomPacketPayload {
    public static final int markerSignalRed = 0;
    public static final int markerSignalYellow = 1;
    public static final int markerSignalGreen = 2;
    public static final int markerDeadEnd = 3;
    public static final Type<ScenarioMapDataPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_map_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMapDataPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.minX());
                buffer.writeVarInt(payload.maxX());
                buffer.writeVarInt(payload.minY());
                buffer.writeVarInt(payload.maxY());
                buffer.writeVarInt(payload.minZ());
                buffer.writeVarInt(payload.maxZ());

                buffer.writeVarInt(payload.lines().size());
                for (Line line : payload.lines()) {
                    buffer.writeDouble(line.x1());
                    buffer.writeDouble(line.z1());
                    buffer.writeDouble(line.x2());
                    buffer.writeDouble(line.z2());
                    buffer.writeInt(line.color());
                }

                buffer.writeVarInt(payload.markers().size());
                for (Marker marker : payload.markers()) {
                    buffer.writeDouble(marker.x());
                    buffer.writeDouble(marker.z());
                    buffer.writeVarInt(marker.kind());
                    buffer.writeDouble(marker.dirX());
                    buffer.writeDouble(marker.dirZ());
                }

                buffer.writeVarInt(payload.labels().size());
                for (Label label : payload.labels()) {
                    buffer.writeDouble(label.x());
                    buffer.writeDouble(label.z());
                    buffer.writeDouble(label.dirX());
                    buffer.writeDouble(label.dirZ());
                    buffer.writeUtf(label.text());
                    buffer.writeInt(label.color());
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
                List<Line> lines = new ArrayList<>(lineCount);
                for (int lineIndex = 0; lineIndex < lineCount; lineIndex++) {
                    lines.add(new Line(
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readInt()
                    ));
                }

                int markerCount = buffer.readVarInt();
                List<Marker> markers = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    markers.add(new Marker(
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readVarInt(),
                            buffer.readDouble(),
                            buffer.readDouble()
                    ));
                }

                int labelCount = buffer.readVarInt();
                List<Label> labels = new ArrayList<>(labelCount);
                for (int labelIndex = 0; labelIndex < labelCount; labelIndex++) {
                    labels.add(new Label(
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readDouble(),
                            buffer.readUtf(),
                            buffer.readInt()
                    ));
                }

                return new ScenarioMapDataPayload(minX, maxX, minY, maxY, minZ, maxZ, lines, markers, labels);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Line(double x1, double z1, double x2, double z2, int color) {}
    public record Marker(double x, double z, int kind, double dirX, double dirZ) {}
    public record Label(double x, double z, double dirX, double dirZ, String text, int color) {}
    public record TrainMarker(UUID trainId, UUID consistId, int consistIndex, double x, double z, double dirX, double dirZ, double length, boolean locomotive) {}
}
