package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry.RouteStop;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScenarioSelectedTrainSyncPayload(UUID consistId, List<RouteStop> routeStops) implements CustomPacketPayload {
    public static final Type<ScenarioSelectedTrainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_selected_train_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioSelectedTrainSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.routeStops().size());
                for (RouteStop routeStop : payload.routeStops()) {
                    buffer.writeVarInt(routeStop.platformMarkerId());
                    buffer.writeBoolean(routeStop.enabled());
                }
            },
            buffer -> {
                UUID consistId = buffer.readUUID();
                int routeStopCount = buffer.readVarInt();
                List<RouteStop> routeStops = new ArrayList<>(routeStopCount);
                for (int routeStopIndex = 0; routeStopIndex < routeStopCount; routeStopIndex++) {
                    routeStops.add(new RouteStop(buffer.readVarInt(), buffer.readBoolean()));
                }

                return new ScenarioSelectedTrainSyncPayload(consistId, routeStops);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
