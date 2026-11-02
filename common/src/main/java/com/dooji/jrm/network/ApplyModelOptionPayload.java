package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ApplyModelOptionPayload(TargetType targetType, RailSegment railSegment, int trainEntityId, ResourceLocation modelId, double railHeight, double gauge, boolean electrified, double cant, CompoundTag runtimeProfile, double couplerFrontOffset, double couplerRearOffset, BlockPos blockPos) implements CustomPacketPayload {
    public enum TargetType {
        RAIL_SEGMENT,
        TRAIN_ENTITY,
        PIDS,
        TRACKSIDE
    }

    public static final Type<ApplyModelOptionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "set_model"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ApplyModelOptionPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeEnum(payload.targetType());
                if (payload.targetType() == TargetType.PIDS || payload.targetType() == TargetType.TRACKSIDE) {
                    buffer.writeBlockPos(payload.blockPos());
                    buffer.writeResourceLocation(payload.modelId());
                    return;
                }

                if (payload.targetType() == TargetType.RAIL_SEGMENT) {
                    RailSegment railSegment = payload.railSegment();
                    buffer.writeBlockPos(railSegment.startPos());
                    buffer.writeBlockPos(railSegment.endPos());
                    buffer.writeEnum(railSegment.startFacing());
                    buffer.writeEnum(railSegment.endFacing());
                    buffer.writeDouble(payload.gauge());
                    buffer.writeDouble(payload.cant());
                } else {
                    buffer.writeVarInt(payload.trainEntityId());
                }

                buffer.writeResourceLocation(payload.modelId());
                buffer.writeDouble(payload.railHeight());
                buffer.writeBoolean(payload.electrified());

                boolean hasRuntimeProfile = payload.runtimeProfile() != null;
                buffer.writeBoolean(hasRuntimeProfile);

                if (hasRuntimeProfile) {
                    buffer.writeNbt(payload.runtimeProfile());
                }

                buffer.writeDouble(payload.couplerFrontOffset());
                buffer.writeDouble(payload.couplerRearOffset());
            },
            buffer -> {
                TargetType targetType = buffer.readEnum(TargetType.class);
                if (targetType == TargetType.PIDS) {
                    return forPids(buffer.readBlockPos(), buffer.readResourceLocation());
                }

                if (targetType == TargetType.TRACKSIDE) {
                    return forTrackside(buffer.readBlockPos(), buffer.readResourceLocation());
                }

                if (targetType == TargetType.RAIL_SEGMENT) {
                    RailSegment railSegment = new RailSegment(buffer.readBlockPos(), buffer.readBlockPos(), buffer.readEnum(Direction.class), buffer.readEnum(Direction.class));
                    double gauge = buffer.readDouble();
                    double cant = buffer.readDouble();
                    ResourceLocation modelId = buffer.readResourceLocation();
                    double railHeight = buffer.readDouble();
                    boolean electrified = buffer.readBoolean();
                    if (buffer.readBoolean()) {
                        buffer.readNbt();
                    }
                    
                    buffer.readDouble();
                    buffer.readDouble();
                    
                    return forRail(railSegment, modelId, railHeight, gauge, electrified, cant);
                }

                int trainEntityId = buffer.readVarInt();
                ResourceLocation modelId = buffer.readResourceLocation();
                buffer.readDouble();
                buffer.readBoolean();
                CompoundTag runtimeProfile = buffer.readBoolean() ? buffer.readNbt() : null;
                double couplerFrontOffset = buffer.readDouble();
                double couplerRearOffset = buffer.readDouble();
                return forTrainEntity(trainEntityId, modelId, runtimeProfile, couplerFrontOffset, couplerRearOffset);
            }
    );

    public static ApplyModelOptionPayload forRail(RailSegment railSegment, ResourceLocation modelId, double railHeight, double gauge, boolean electrified, double cant) {
        return new ApplyModelOptionPayload(TargetType.RAIL_SEGMENT, railSegment, -1, modelId, railHeight, gauge, electrified, cant, null, Double.NaN, Double.NaN, null);
    }

    public static ApplyModelOptionPayload forTrainEntity(int trainEntityId, ResourceLocation modelId, CompoundTag runtimeProfile, double couplerFrontOffset, double couplerRearOffset) {
        return new ApplyModelOptionPayload(TargetType.TRAIN_ENTITY, null, trainEntityId, modelId, 0.0, 0.0, false, 0.0, runtimeProfile, couplerFrontOffset, couplerRearOffset, null);
    }

    public static ApplyModelOptionPayload forPids(BlockPos blockPos, ResourceLocation modelId) {
        return new ApplyModelOptionPayload(TargetType.PIDS, null, -1, modelId, 0.0, 0.0, false, 0.0, null, Double.NaN, Double.NaN, blockPos);
    }

    public static ApplyModelOptionPayload forTrackside(BlockPos blockPos, ResourceLocation modelId) {
        return new ApplyModelOptionPayload(TargetType.TRACKSIDE, null, -1, modelId, 0.0, 0.0, false, 0.0, null, Double.NaN, Double.NaN, blockPos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
