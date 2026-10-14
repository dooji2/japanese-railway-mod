package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record RailwayPidsConfigPayload(BlockPos blockPos, List<Integer> watchedPlatformIds, String directionHeading) implements CustomPacketPayload {
    public static final Type<RailwayPidsConfigPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "railway_pids_config"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailwayPidsConfigPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeBlockPos(payload.blockPos());
                buffer.writeVarInt(payload.watchedPlatformIds().size());
                for (Integer watchedPlatformId : payload.watchedPlatformIds()) {
                    buffer.writeVarInt(watchedPlatformId);
                }

                buffer.writeUtf(payload.directionHeading(), ObjModelBlockEntity.maxRailwayPidsDirectionHeadingLength);
            },
            buffer -> {
                BlockPos blockPos = buffer.readBlockPos();
                int watchedPlatformCount = buffer.readVarInt();
                List<Integer> watchedPlatformIds = new ArrayList<>(watchedPlatformCount);
                for (int watchedPlatformIndex = 0; watchedPlatformIndex < watchedPlatformCount; watchedPlatformIndex++) {
                    watchedPlatformIds.add(buffer.readVarInt());
                }

                return new RailwayPidsConfigPayload(blockPos, List.copyOf(watchedPlatformIds), buffer.readUtf(ObjModelBlockEntity.maxRailwayPidsDirectionHeadingLength));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
