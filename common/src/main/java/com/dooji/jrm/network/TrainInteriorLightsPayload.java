package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainInteriorLightsPayload() implements CustomPacketPayload {
    public static final Type<TrainInteriorLightsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_interior_lights"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainInteriorLightsPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new TrainInteriorLightsPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
