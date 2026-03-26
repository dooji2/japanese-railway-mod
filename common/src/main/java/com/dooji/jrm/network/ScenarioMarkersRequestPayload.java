package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMarkersRequestPayload() implements CustomPacketPayload {
    public static final Type<ScenarioMarkersRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_markers_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkersRequestPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new ScenarioMarkersRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
