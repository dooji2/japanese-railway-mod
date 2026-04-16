package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public record ScriptTrackSyncPayload(List<RailSignalRegistry.SignalMarkerState> signalMarkers, List<RailSegmentRegistry.SpeedLimitMarkerState> speedLimitMarkers, List<RailNetworkRegistry.JunctionState> junctionStates) implements CustomPacketPayload {
    public static final Type<ScriptTrackSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "script_track_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScriptTrackSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.signalMarkers().size());
                for (RailSignalRegistry.SignalMarkerState signalMarker : payload.signalMarkers()) {
                    writeBlockPos(buffer, signalMarker.startPos());
                    writeBlockPos(buffer, signalMarker.endPos());
                    buffer.writeDouble(signalMarker.distance());
                    buffer.writeBoolean(signalMarker.forward());
                    writeBlockPos(buffer, signalMarker.signPos());
                }

                buffer.writeVarInt(payload.speedLimitMarkers().size());
                for (RailSegmentRegistry.SpeedLimitMarkerState speedLimitMarker : payload.speedLimitMarkers()) {
                    writeBlockPos(buffer, speedLimitMarker.startPos());
                    writeBlockPos(buffer, speedLimitMarker.endPos());
                    buffer.writeDouble(speedLimitMarker.distance());
                    buffer.writeVarInt(speedLimitMarker.speedLimit());
                    buffer.writeVarInt(speedLimitMarker.direction());
                    writeBlockPos(buffer, speedLimitMarker.signPos());
                }

                buffer.writeVarInt(payload.junctionStates().size());
                for (RailNetworkRegistry.JunctionState junctionState : payload.junctionStates()) {
                    writeBlockPos(buffer, junctionState.nodePos());
                    buffer.writeVarInt(junctionState.facing().get3DDataValue());
                    buffer.writeBoolean(junctionState.divergingSelected());
                }
            },
            buffer -> {
                int signalMarkerCount = buffer.readVarInt();
                List<RailSignalRegistry.SignalMarkerState> signalMarkers = new ArrayList<>(signalMarkerCount);
                for (int signalMarkerIndex = 0; signalMarkerIndex < signalMarkerCount; signalMarkerIndex++) {
                    signalMarkers.add(new RailSignalRegistry.SignalMarkerState(
                            readBlockPos(buffer),
                            readBlockPos(buffer),
                            buffer.readDouble(),
                            buffer.readBoolean(),
                            readBlockPos(buffer)
                    ));
                }

                int speedLimitMarkerCount = buffer.readVarInt();
                List<RailSegmentRegistry.SpeedLimitMarkerState> speedLimitMarkers = new ArrayList<>(speedLimitMarkerCount);
                for (int speedLimitMarkerIndex = 0; speedLimitMarkerIndex < speedLimitMarkerCount; speedLimitMarkerIndex++) {
                    speedLimitMarkers.add(new RailSegmentRegistry.SpeedLimitMarkerState(
                            readBlockPos(buffer),
                            readBlockPos(buffer),
                            buffer.readDouble(),
                            buffer.readVarInt(),
                            buffer.readVarInt(),
                            readBlockPos(buffer)
                    ));
                }

                int junctionStateCount = buffer.readVarInt();
                List<RailNetworkRegistry.JunctionState> junctionStates = new ArrayList<>(junctionStateCount);
                for (int junctionStateIndex = 0; junctionStateIndex < junctionStateCount; junctionStateIndex++) {
                    junctionStates.add(new RailNetworkRegistry.JunctionState(
                            readBlockPos(buffer),
                            Direction.from3DDataValue(buffer.readVarInt()),
                            buffer.readBoolean()
                    ));
                }

                return new ScriptTrackSyncPayload(List.copyOf(signalMarkers), List.copyOf(speedLimitMarkers), List.copyOf(junctionStates));
            }
    );

    public static ScriptTrackSyncPayload build(Level level) {
        return new ScriptTrackSyncPayload(
                RailSignalRegistry.get(level).markerStates(),
                RailSegmentRegistry.get(level).markerStates(),
                RailNetworkRegistry.get(level).allJunctions()
        );
    }

    private static void writeBlockPos(RegistryFriendlyByteBuf buffer, BlockPos blockPos) {
        buffer.writeLong(blockPos.asLong());
    }

    private static BlockPos readBlockPos(RegistryFriendlyByteBuf buffer) {
        return BlockPos.of(buffer.readLong());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
