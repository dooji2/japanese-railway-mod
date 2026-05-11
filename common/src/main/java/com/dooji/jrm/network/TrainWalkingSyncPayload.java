package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainWalkingSyncPayload(int playerEntityId, int trainEntityId, double localX, double localY, double localZ, float width, float height, boolean attached) implements CustomPacketPayload {
    public static final Type<TrainWalkingSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_walking_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainWalkingSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.playerEntityId());
                buffer.writeVarInt(payload.trainEntityId());
                buffer.writeDouble(payload.localX());
                buffer.writeDouble(payload.localY());
                buffer.writeDouble(payload.localZ());
                buffer.writeFloat(payload.width());
                buffer.writeFloat(payload.height());
                buffer.writeBoolean(payload.attached());
            },
            buffer -> new TrainWalkingSyncPayload(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readFloat(),
                    buffer.readFloat(),
                    buffer.readBoolean()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
