package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainTakeLeadPayload() implements CustomPacketPayload {
    public static final Type<TrainTakeLeadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_take_lead"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainTakeLeadPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new TrainTakeLeadPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
