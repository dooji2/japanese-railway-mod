package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioTrainSelectionModePayload(boolean active) implements CustomPacketPayload {
    public static final Type<ScenarioTrainSelectionModePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_selection_mode"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainSelectionModePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeBoolean(payload.active()),
            buffer -> new ScenarioTrainSelectionModePayload(buffer.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
