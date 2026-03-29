package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainPantographPayload() implements CustomPacketPayload {
    public static final Type<TrainPantographPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_pantograph"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainPantographPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new TrainPantographPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
