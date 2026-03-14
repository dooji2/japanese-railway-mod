package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainReverserPayload(int reverserDirection) implements CustomPacketPayload {
    public static final Type<TrainReverserPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_reverser"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainReverserPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> buffer.writeByte(payload.reverserDirection()), buffer -> new TrainReverserPayload(buffer.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
