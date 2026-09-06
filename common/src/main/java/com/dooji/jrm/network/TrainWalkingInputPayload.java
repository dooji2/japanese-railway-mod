package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TrainWalkingInputPayload(int trainEntityId, float strafe, float forward, boolean shiftKeyDown) implements CustomPacketPayload {
    public static final Type<TrainWalkingInputPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_walking_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrainWalkingInputPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.trainEntityId());
                buffer.writeFloat(payload.strafe());
                buffer.writeFloat(payload.forward());
                buffer.writeBoolean(payload.shiftKeyDown());
            },
            buffer -> new TrainWalkingInputPayload(buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
