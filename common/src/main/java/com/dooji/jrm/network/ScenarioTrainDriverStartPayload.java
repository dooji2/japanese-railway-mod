package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record ScenarioTrainDriverStartPayload(UUID consistId) implements CustomPacketPayload {
    public static final Type<ScenarioTrainDriverStartPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_driver_start"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainDriverStartPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeUUID(payload.consistId()),
            buffer -> new ScenarioTrainDriverStartPayload(buffer.readUUID())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
