package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainPartInteractPayload(int trainEntityId, String part, String action, double hitX, double hitY, double hitZ, double delta) implements CustomPacketPayload {
    public static final Type<TrainPartInteractPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_part_interact"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainPartInteractPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.trainEntityId());
                buffer.writeUtf(payload.part(), 128);
                buffer.writeUtf(payload.action(), 16);
                buffer.writeDouble(payload.hitX());
                buffer.writeDouble(payload.hitY());
                buffer.writeDouble(payload.hitZ());
                buffer.writeDouble(payload.delta());
            },
            buffer -> new TrainPartInteractPayload(
                    buffer.readVarInt(),
                    buffer.readUtf(128),
                    buffer.readUtf(16),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readDouble()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
