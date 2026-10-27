package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public record ScenarioTrainSpawnPayload(int requestId, int sidingMarkerId, List<Car> cars, Map<ResourceLocation, CompoundTag> runtimeProfiles) implements CustomPacketPayload {
    public static final Type<ScenarioTrainSpawnPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_spawn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainSpawnPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.requestId());
                buffer.writeVarInt(payload.sidingMarkerId());
                buffer.writeCollection(payload.cars(), (buf, car) -> {
                    buf.writeResourceLocation(car.modelId());
                    buf.writeBoolean(car.inverted());
                });
                buffer.writeMap(payload.runtimeProfiles(), FriendlyByteBuf::writeResourceLocation, (buf, profile) -> buf.writeNbt(profile));
            },
            buffer -> new ScenarioTrainSpawnPayload(
                    buffer.readVarInt(),
                    buffer.readVarInt(),
                    buffer.readList(buf -> new Car(buf.readResourceLocation(), buf.readBoolean())),
                    buffer.readMap(FriendlyByteBuf::readResourceLocation, buf -> buf.readNbt())
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Car(ResourceLocation modelId, boolean inverted) {}
}
