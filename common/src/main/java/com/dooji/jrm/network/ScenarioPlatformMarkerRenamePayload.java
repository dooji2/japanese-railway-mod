package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioPlatformMarkerRenamePayload(int markerId, String displayName) implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkerRenamePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_marker_rename"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkerRenamePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markerId());
                buffer.writeUtf(payload.displayName(), 64);
            },
            buffer -> new ScenarioPlatformMarkerRenamePayload(buffer.readVarInt(), buffer.readUtf(64))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
