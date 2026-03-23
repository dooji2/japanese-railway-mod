package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SaveScenarioTrainRoutePayload(UUID consistId, List<UUID> routeIds) implements CustomPacketPayload {
    public static final Type<SaveScenarioTrainRoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_train_route"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioTrainRoutePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.routeIds().size());
                for (UUID routeId : payload.routeIds()) {
                    buffer.writeUUID(routeId);
                }
            },
            buffer -> {
                UUID consistId = buffer.readUUID();
                int routeIdCount = buffer.readVarInt();
                List<UUID> routeIds = new ArrayList<>(routeIdCount);
                for (int routeIdIndex = 0; routeIdIndex < routeIdCount; routeIdIndex++) {
                    routeIds.add(buffer.readUUID());
                }

                return new SaveScenarioTrainRoutePayload(consistId, routeIds);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
