package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMarkerCreatePayload(ScenarioMarkerData marker) implements CustomPacketPayload {
    public static final Type<ScenarioMarkerCreatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_markers_create"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkerCreatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> ScenarioMarkerUpdatePayload.writeMarker(buffer, payload.marker()),
            buffer -> new ScenarioMarkerCreatePayload(ScenarioMarkerUpdatePayload.readMarker(buffer))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
