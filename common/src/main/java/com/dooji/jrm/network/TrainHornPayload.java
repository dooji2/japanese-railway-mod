package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainHornPayload() implements CustomPacketPayload {
    public static final Type<TrainHornPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_horn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainHornPayload> STREAM_CODEC = StreamCodec.unit(new TrainHornPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
