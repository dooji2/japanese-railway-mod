package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMarkersCreatePayload(ScenarioMarkerData marker) implements CustomPacketPayload {
    public static final Type<ScenarioMarkersCreatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_markers_create"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkersCreatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> ScenarioMarkerUpdatePayload.writeMarker(buffer, payload.marker()),
            buffer -> new ScenarioMarkersCreatePayload(ScenarioMarkerUpdatePayload.readMarker(buffer))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
