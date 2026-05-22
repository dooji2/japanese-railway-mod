package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SaveScenarioStationPayload(StationDefinition station) implements CustomPacketPayload {
    public static final Type<SaveScenarioStationPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_station"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioStationPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.station().stationId());
                buffer.writeUtf(payload.station().displayName(), 64);
                buffer.writeVarInt(payload.station().platformMarkerIds().size());
                for (Integer markerId : payload.station().platformMarkerIds()) {
                    buffer.writeVarInt(markerId);
                }

                Vec3 pos = payload.station().teleportPosition();
                buffer.writeBoolean(pos != null);
                if (pos != null) {
                    buffer.writeDouble(pos.x);
                    buffer.writeDouble(pos.y);
                    buffer.writeDouble(pos.z);
                }
            },
            buffer -> {
                UUID stationId = buffer.readUUID();
                String displayName = buffer.readUtf(64);
                int markerCount = buffer.readVarInt();
                List<Integer> platformMarkerIds = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    platformMarkerIds.add(buffer.readVarInt());
                }

                if (!buffer.readBoolean()) {
                    return new SaveScenarioStationPayload(new StationDefinition(stationId, displayName, platformMarkerIds, null));
                }

                return new SaveScenarioStationPayload(new StationDefinition(stationId, displayName, platformMarkerIds, new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
