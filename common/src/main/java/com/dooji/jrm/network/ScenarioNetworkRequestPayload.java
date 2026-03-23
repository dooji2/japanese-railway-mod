package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioNetworkRequestPayload() implements CustomPacketPayload {
    public static final Type<ScenarioNetworkRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_network_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioNetworkRequestPayload> STREAM_CODEC = StreamCodec.unit(new ScenarioNetworkRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
