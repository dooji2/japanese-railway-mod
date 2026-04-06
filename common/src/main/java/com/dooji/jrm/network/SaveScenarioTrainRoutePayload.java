package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SaveScenarioTrainRoutePayload(UUID consistId, List<UUID> routeIds, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) implements CustomPacketPayload {
    public static final Type<SaveScenarioTrainRoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_train_route"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioTrainRoutePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.routeIds().size());
                for (UUID routeId : payload.routeIds()) {
                    buffer.writeUUID(routeId);
                }

                buffer.writeUtf(payload.serviceType(), 64);
                buffer.writeUtf(payload.serviceName(), 64);
                buffer.writeInt(payload.serviceBackgroundColor());
                buffer.writeInt(payload.serviceTextColor());
            },
            buffer -> {
                UUID consistId = buffer.readUUID();
                int routeIdCount = buffer.readVarInt();
                List<UUID> routeIds = new ArrayList<>(routeIdCount);
                for (int routeIdIndex = 0; routeIdIndex < routeIdCount; routeIdIndex++) {
                    routeIds.add(buffer.readUUID());
                }

                return new SaveScenarioTrainRoutePayload(consistId, List.copyOf(routeIds), buffer.readUtf(64), buffer.readUtf(64), buffer.readInt(), buffer.readInt());
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
