package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioPlatformMarkersCreatePayload(PlatformMarker marker) implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkersCreatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_markers_create"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkersCreatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> ScenarioPlatformMarkerUpdatePayload.writeMarker(buffer, payload.marker()),
            buffer -> new ScenarioPlatformMarkersCreatePayload(ScenarioPlatformMarkerUpdatePayload.readMarker(buffer))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
