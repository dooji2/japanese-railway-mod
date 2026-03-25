package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioMapSubscriptionPayload(int minX, int maxX, int minY, int maxY, int minZ, int maxZ, boolean active) implements CustomPacketPayload {
    public static final Type<ScenarioMapSubscriptionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_map_subscription"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMapSubscriptionPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.minX());
                buffer.writeVarInt(payload.maxX());
                buffer.writeVarInt(payload.minY());
                buffer.writeVarInt(payload.maxY());
                buffer.writeVarInt(payload.minZ());
                buffer.writeVarInt(payload.maxZ());
                buffer.writeBoolean(payload.active());
            },
            buffer -> new ScenarioMapSubscriptionPayload(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readBoolean()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
