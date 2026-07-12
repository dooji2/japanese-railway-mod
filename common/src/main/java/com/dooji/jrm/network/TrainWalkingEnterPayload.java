package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainWalkingEnterPayload(int trainEntityId, double localX, double localY, double localZ, float strafe, float forward) implements CustomPacketPayload {
    public static final Type<TrainWalkingEnterPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_walking_enter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainWalkingEnterPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.trainEntityId());
                buffer.writeDouble(payload.localX());
                buffer.writeDouble(payload.localY());
                buffer.writeDouble(payload.localZ());
                buffer.writeFloat(payload.strafe());
                buffer.writeFloat(payload.forward());
            },
            buffer -> new TrainWalkingEnterPayload(
                    buffer.readVarInt(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readDouble(),
                    buffer.readFloat(),
                    buffer.readFloat()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
