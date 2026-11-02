package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record OpenModelPickerScreenPayload(TargetType targetType, RailSegment railSegment, int trainEntityId, BlockPos blockPos) implements CustomPacketPayload {
    public enum TargetType {
        RAIL_SEGMENT,
        TRAIN_ENTITY,
        GANTRY,
        PIDS,
        TRACKSIDE
    }

    public static final Type<OpenModelPickerScreenPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "open_model_picker"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenModelPickerScreenPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeEnum(payload.targetType());
                if (payload.targetType() == TargetType.RAIL_SEGMENT) {
                    RailSegment railSegment = payload.railSegment();
                    buffer.writeBlockPos(railSegment.startPos());
                    buffer.writeBlockPos(railSegment.endPos());
                    buffer.writeEnum(railSegment.startFacing());
                    buffer.writeEnum(railSegment.endFacing());
                } else if (payload.targetType() == TargetType.TRAIN_ENTITY) {
                    buffer.writeVarInt(payload.trainEntityId());
                } else if (payload.targetType() == TargetType.PIDS || payload.targetType() == TargetType.TRACKSIDE) {
                    buffer.writeBlockPos(payload.blockPos());
                }
            },
            buffer -> {
                TargetType targetType = buffer.readEnum(TargetType.class);
                if (targetType == TargetType.RAIL_SEGMENT) {
                    RailSegment railSegment = new RailSegment(buffer.readBlockPos(), buffer.readBlockPos(), buffer.readEnum(Direction.class), buffer.readEnum(Direction.class));
                    return forRail(railSegment);
                }
                
                if (targetType == TargetType.TRAIN_ENTITY) {
                    return forTrainEntity(buffer.readVarInt());
                }

                if (targetType == TargetType.TRACKSIDE) {
                    return forTrackside(buffer.readBlockPos());
                }

                return targetType == TargetType.PIDS ? forPids(buffer.readBlockPos()) : forGantry();
            }
    );

    public static OpenModelPickerScreenPayload forRail(RailSegment railSegment) {
        return new OpenModelPickerScreenPayload(TargetType.RAIL_SEGMENT, railSegment, -1, null);
    }

    public static OpenModelPickerScreenPayload forTrainEntity(int trainEntityId) {
        return new OpenModelPickerScreenPayload(TargetType.TRAIN_ENTITY, null, trainEntityId, null);
    }

    public static OpenModelPickerScreenPayload forGantry() {
        return new OpenModelPickerScreenPayload(TargetType.GANTRY, null, -1, null);
    }

    public static OpenModelPickerScreenPayload forPids(BlockPos blockPos) {
        return new OpenModelPickerScreenPayload(TargetType.PIDS, null, -1, blockPos);
    }

    public static OpenModelPickerScreenPayload forTrackside(BlockPos blockPos) {
        return new OpenModelPickerScreenPayload(TargetType.TRACKSIDE, null, -1, blockPos);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
