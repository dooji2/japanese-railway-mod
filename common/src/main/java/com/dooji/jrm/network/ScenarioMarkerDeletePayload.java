package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.MarkerType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMarkerDeletePayload(MarkerType markerType, int markerId) implements CustomPacketPayload {
    public static final Type<ScenarioMarkerDeletePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_marker_delete"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkerDeletePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeEnum(payload.markerType());
                buffer.writeVarInt(payload.markerId());
            },
            buffer -> new ScenarioMarkerDeletePayload(buffer.readEnum(MarkerType.class), buffer.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
