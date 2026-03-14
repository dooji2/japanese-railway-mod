package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainHornPayload(int trainId) implements CustomPacketPayload {
    public static final Type<TrainHornPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_horn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainHornPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> buffer.writeVarInt(payload.trainId()), buffer -> new TrainHornPayload(buffer.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
