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

public record ScenarioTrainRouteSavePayload(UUID consistId, List<RouteStop> routeStops) implements CustomPacketPayload {
    public static final Type<ScenarioTrainRouteSavePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_train_route_save"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioTrainRouteSavePayload> STREAM_CODEC = StreamCodec.of(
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

                return new ScenarioTrainRouteSavePayload(consistId, routeStops);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
