package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainDoorPayload(String door, boolean entireSide) implements CustomPacketPayload {
    public static final Type<TrainDoorPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_door"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainDoorPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {
        buffer.writeUtf(payload.door());
        buffer.writeBoolean(payload.entireSide());
    }, buffer -> new TrainDoorPayload(buffer.readUtf(), buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
