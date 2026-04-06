package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RailwayPidsOverlayPayload(BlockPos blockPos, String overlayId) implements CustomPacketPayload {
    private static final int maxOverlayIdLength = 256;

    public static final Type<RailwayPidsOverlayPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "railway_pids_overlay"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailwayPidsOverlayPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeBlockPos(payload.blockPos());
                        buffer.writeUtf(payload.overlayId(), maxOverlayIdLength);
                    },
                    buffer -> new RailwayPidsOverlayPayload(buffer.readBlockPos(), buffer.readUtf(maxOverlayIdLength))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
