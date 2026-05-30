package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.api.Point;
import com.dooji.jrm.api.Train;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record TrainSnapshotSyncPayload(List<Train> trains) implements CustomPacketPayload {
    public static final Type<TrainSnapshotSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_snapshot_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainSnapshotSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.trains().size());
                for (Train train : payload.trains()) {
                    buffer.writeUUID(train.id());
                    buffer.writeBoolean(train.consistId() != null);
                    if (train.consistId() != null) {
                        buffer.writeUUID(train.consistId());
                    }

                    buffer.writeResourceLocation(train.type());
                    buffer.writeUtf(train.railKey(), 64);
                    buffer.writeDouble(train.distanceMeters());
                    buffer.writeDouble(train.progress());
                    writePoint(buffer, train.position());
                    writePoint(buffer, train.direction());
                    buffer.writeDouble(train.speedMetersPerSecond());
                    buffer.writeDouble(train.lengthMeters());
                    buffer.writeBoolean(train.locomotive());
                }
            },
            buffer -> {
                int trainCount = buffer.readVarInt();
                List<Train> trains = new ArrayList<>(trainCount);
                for (int trainIndex = 0; trainIndex < trainCount; trainIndex++) {
                    UUID trainId = buffer.readUUID();
                    UUID consistId = buffer.readBoolean() ? buffer.readUUID() : null;
                    ResourceLocation type = buffer.readResourceLocation();
                    String railKey = buffer.readUtf(64);
                    double distanceMeters = buffer.readDouble();
                    double progress = buffer.readDouble();
                    Point position = readPoint(buffer);
                    Point direction = readPoint(buffer);
                    double speedMetersPerSecond = buffer.readDouble();
                    double lengthMeters = buffer.readDouble();
                    boolean locomotive = buffer.readBoolean();
                    trains.add(new Train(trainId, consistId, type, railKey, distanceMeters, progress, position, direction, speedMetersPerSecond, lengthMeters, locomotive));
                }

                return new TrainSnapshotSyncPayload(List.copyOf(trains));
            }
    );

    private static void writePoint(RegistryFriendlyByteBuf buffer, Point point) {
        buffer.writeBoolean(point != null);
        if (point == null) {
            return;
        }

        buffer.writeDouble(point.x());
        buffer.writeDouble(point.y());
        buffer.writeDouble(point.z());
    }

    private static Point readPoint(RegistryFriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return null;
        }

        return new Point(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
