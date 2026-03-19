package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioPlatformMarkersRequestPayload() implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkersRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_markers_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkersRequestPayload> STREAM_CODEC = StreamCodec.of((buffer, payload) -> {}, buffer -> new ScenarioPlatformMarkersRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
