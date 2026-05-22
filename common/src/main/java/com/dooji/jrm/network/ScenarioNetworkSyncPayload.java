package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.RouteDefinition;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record ScenarioNetworkSyncPayload(List<StationDefinition> stations, List<RouteDefinition> routes) implements CustomPacketPayload {
    public static final Type<ScenarioNetworkSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_network_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioNetworkSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.stations().size());
                for (StationDefinition station : payload.stations()) {
                    writeStation(buffer, station);
                }

                buffer.writeVarInt(payload.routes().size());
                for (RouteDefinition route : payload.routes()) {
                    writeRoute(buffer, route);
                }
            },
            buffer -> {
                int stationCount = buffer.readVarInt();
                List<StationDefinition> stations = new ArrayList<>(stationCount);
                for (int stationIndex = 0; stationIndex < stationCount; stationIndex++) {
                    stations.add(readStation(buffer));
                }

                int routeCount = buffer.readVarInt();
                List<RouteDefinition> routes = new ArrayList<>(routeCount);
                for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
                    routes.add(readRoute(buffer));
                }

                return new ScenarioNetworkSyncPayload(stations, routes);
            }
    );

    private static void writeStation(RegistryFriendlyByteBuf buffer, StationDefinition station) {
        buffer.writeUUID(station.stationId());
        buffer.writeUtf(station.displayName(), 64);
        writeIds(buffer, station.platformMarkerIds());
        Vec3 pos = station.teleportPosition();
        buffer.writeBoolean(pos != null);
        if (pos != null) {
            buffer.writeDouble(pos.x);
            buffer.writeDouble(pos.y);
            buffer.writeDouble(pos.z);
        }
    }

    private static StationDefinition readStation(RegistryFriendlyByteBuf buffer) {
        StationDefinition station = new StationDefinition(buffer.readUUID(), buffer.readUtf(64), readIds(buffer), null);
        if (!buffer.readBoolean()) {
            return station;
        }

        return new StationDefinition(station.stationId(), station.displayName(), station.platformMarkerIds(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
    }

    private static void writeRoute(RegistryFriendlyByteBuf buffer, RouteDefinition route) {
        buffer.writeUUID(route.routeId());
        buffer.writeUtf(route.displayName(), 64);
        writeIds(buffer, route.platformMarkerIds());
    }

    private static RouteDefinition readRoute(RegistryFriendlyByteBuf buffer) {
        return new RouteDefinition(buffer.readUUID(), buffer.readUtf(64), readIds(buffer));
    }

    private static void writeIds(RegistryFriendlyByteBuf buffer, List<Integer> ids) {
        buffer.writeVarInt(ids.size());
        for (Integer id : ids) {
            buffer.writeVarInt(id);
        }
    }

    private static List<Integer> readIds(RegistryFriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        List<Integer> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            ids.add(buffer.readVarInt());
        }

        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
