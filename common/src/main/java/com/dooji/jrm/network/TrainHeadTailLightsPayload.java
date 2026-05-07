package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainHeadTailLightsPayload() implements CustomPacketPayload {
    public static final Type<TrainHeadTailLightsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_head_tail_lights"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainHeadTailLightsPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new TrainHeadTailLightsPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
