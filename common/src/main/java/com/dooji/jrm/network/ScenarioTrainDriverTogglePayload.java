package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record ScenarioTrainDriverTogglePayload(UUID consistId, boolean enabled) implements CustomPacketPayload {
    public static final Type<ScenarioTrainDriverTogglePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_driver_toggle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainDriverTogglePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeBoolean(payload.enabled());
            },
            buffer -> new ScenarioTrainDriverTogglePayload(buffer.readUUID(), buffer.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
