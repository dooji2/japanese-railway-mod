package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMapRequestPayload(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) implements CustomPacketPayload {
    public static final Type<ScenarioMapRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_map_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMapRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.minX());
                buffer.writeVarInt(payload.maxX());
                buffer.writeVarInt(payload.minY());
                buffer.writeVarInt(payload.maxY());
                buffer.writeVarInt(payload.minZ());
                buffer.writeVarInt(payload.maxZ());
            },
            buffer -> new ScenarioMapRequestPayload(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
