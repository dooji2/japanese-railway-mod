package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SpeedLimitSignPayload(BlockPos blockPos, int speedLimit) implements CustomPacketPayload {
    public static final Type<SpeedLimitSignPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "speed_limit_sign"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SpeedLimitSignPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeBlockPos(payload.blockPos());
                        buffer.writeInt(payload.speedLimit());
                    },
                    buffer -> new SpeedLimitSignPayload(buffer.readBlockPos(), buffer.readInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
