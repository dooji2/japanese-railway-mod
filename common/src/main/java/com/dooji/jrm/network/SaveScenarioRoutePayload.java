package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.RouteDefinition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SaveScenarioRoutePayload(RouteDefinition route) implements CustomPacketPayload {
    public static final Type<SaveScenarioRoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_route"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioRoutePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.route().routeId());
                buffer.writeUtf(payload.route().displayName(), 64);
                buffer.writeVarInt(payload.route().platformMarkerIds().size());
                for (Integer markerId : payload.route().platformMarkerIds()) {
                    buffer.writeVarInt(markerId);
                }
            },
            buffer -> {
                UUID routeId = buffer.readUUID();
                String displayName = buffer.readUtf(64);
                int markerCount = buffer.readVarInt();
                List<Integer> platformMarkerIds = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    platformMarkerIds.add(buffer.readVarInt());
                }

                return new SaveScenarioRoutePayload(new RouteDefinition(routeId, displayName, platformMarkerIds));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
