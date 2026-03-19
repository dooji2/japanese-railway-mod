package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioPlatformMarkerDeletePayload(int markerId) implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkerDeletePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_marker_delete"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkerDeletePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeVarInt(payload.markerId()),
            buffer -> new ScenarioPlatformMarkerDeletePayload(buffer.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
