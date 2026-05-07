package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public record ScriptTrackSyncPayload(List<RailSignalRegistry.SignalMarkerState> signalMarkers, List<RailSegmentRegistry.SpeedLimitMarkerState> speedLimitMarkers, List<RailBeaconRegistry.BeaconMarkerState> beaconMarkers, List<RailNetworkRegistry.JunctionState> junctionStates) implements CustomPacketPayload {
    public static final Type<ScriptTrackSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "script_track_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScriptTrackSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.signalMarkers().size());
                for (RailSignalRegistry.SignalMarkerState signalMarker : payload.signalMarkers()) {
                    buffer.writeBlockPos(signalMarker.startPos());
                    buffer.writeBlockPos(signalMarker.endPos());
                    buffer.writeDouble(signalMarker.distance());
                    buffer.writeBoolean(signalMarker.forward());
                    buffer.writeBlockPos(signalMarker.signPos());
                }

                buffer.writeVarInt(payload.speedLimitMarkers().size());
                for (RailSegmentRegistry.SpeedLimitMarkerState speedLimitMarker : payload.speedLimitMarkers()) {
                    buffer.writeBlockPos(speedLimitMarker.startPos());
                    buffer.writeBlockPos(speedLimitMarker.endPos());
                    buffer.writeDouble(speedLimitMarker.distance());
                    buffer.writeVarInt(speedLimitMarker.speedLimit());
                    buffer.writeVarInt(speedLimitMarker.direction());
                    buffer.writeBlockPos(speedLimitMarker.signPos());
                }

                buffer.writeVarInt(payload.beaconMarkers().size());
                for (RailBeaconRegistry.BeaconMarkerState beaconMarker : payload.beaconMarkers()) {
                    buffer.writeBlockPos(beaconMarker.startPos());
                    buffer.writeBlockPos(beaconMarker.endPos());
                    buffer.writeDouble(beaconMarker.distance());
                    buffer.writeBlockPos(beaconMarker.blockPos());
                }

                buffer.writeVarInt(payload.junctionStates().size());
                for (RailNetworkRegistry.JunctionState junctionState : payload.junctionStates()) {
                    buffer.writeBlockPos(junctionState.nodePos());
                    buffer.writeVarInt(junctionState.facing().get3DDataValue());
                    buffer.writeBoolean(junctionState.divergingSelected());
                }
            },
            buffer -> {
                int signalMarkerCount = buffer.readVarInt();
                List<RailSignalRegistry.SignalMarkerState> signalMarkers = new ArrayList<>(signalMarkerCount);
                for (int signalMarkerIndex = 0; signalMarkerIndex < signalMarkerCount; signalMarkerIndex++) {
                    signalMarkers.add(new RailSignalRegistry.SignalMarkerState(
                            buffer.readBlockPos(),
                            buffer.readBlockPos(),
                            buffer.readDouble(),
                            buffer.readBoolean(),
                            buffer.readBlockPos()
                    ));
                }

                int speedLimitMarkerCount = buffer.readVarInt();
                List<RailSegmentRegistry.SpeedLimitMarkerState> speedLimitMarkers = new ArrayList<>(speedLimitMarkerCount);
                for (int speedLimitMarkerIndex = 0; speedLimitMarkerIndex < speedLimitMarkerCount; speedLimitMarkerIndex++) {
                    speedLimitMarkers.add(new RailSegmentRegistry.SpeedLimitMarkerState(
                            buffer.readBlockPos(),
                            buffer.readBlockPos(),
                            buffer.readDouble(),
                            buffer.readVarInt(),
                            buffer.readVarInt(),
                            buffer.readBlockPos()
                    ));
                }

                int beaconMarkerCount = buffer.readVarInt();
                List<RailBeaconRegistry.BeaconMarkerState> beaconMarkers = new ArrayList<>(beaconMarkerCount);
                for (int beaconMarkerIndex = 0; beaconMarkerIndex < beaconMarkerCount; beaconMarkerIndex++) {
                    beaconMarkers.add(new RailBeaconRegistry.BeaconMarkerState(
                            buffer.readBlockPos(),
                            buffer.readBlockPos(),
                            buffer.readDouble(),
                            buffer.readBlockPos()
                    ));
                }

                int junctionStateCount = buffer.readVarInt();
                List<RailNetworkRegistry.JunctionState> junctionStates = new ArrayList<>(junctionStateCount);
                for (int junctionStateIndex = 0; junctionStateIndex < junctionStateCount; junctionStateIndex++) {
                    junctionStates.add(new RailNetworkRegistry.JunctionState(
                            buffer.readBlockPos(),
                            Direction.from3DDataValue(buffer.readVarInt()),
                            buffer.readBoolean()
                    ));
                }

                return new ScriptTrackSyncPayload(List.copyOf(signalMarkers), List.copyOf(speedLimitMarkers), List.copyOf(beaconMarkers), List.copyOf(junctionStates));
            }
    );

    public static ScriptTrackSyncPayload build(Level level) {
        return new ScriptTrackSyncPayload(
                RailSignalRegistry.get(level).markerStates(),
                RailSegmentRegistry.get(level).markerStates(),
                RailBeaconRegistry.get(level).markerStates(),
                RailNetworkRegistry.get(level).allJunctions()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
