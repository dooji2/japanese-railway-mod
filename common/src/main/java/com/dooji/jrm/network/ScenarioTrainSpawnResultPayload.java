package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioTrainSpawnResultPayload(int requestId, boolean spawned) implements CustomPacketPayload {
    public static final Type<ScenarioTrainSpawnResultPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_spawn_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainSpawnResultPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.requestId());
                buffer.writeBoolean(payload.spawned());
            },
            buffer -> new ScenarioTrainSpawnResultPayload(buffer.readVarInt(), buffer.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
