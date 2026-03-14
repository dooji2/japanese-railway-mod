package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainAtsAckPayload() implements CustomPacketPayload {
    public static final Type<TrainAtsAckPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_ats_ack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainAtsAckPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new TrainAtsAckPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
