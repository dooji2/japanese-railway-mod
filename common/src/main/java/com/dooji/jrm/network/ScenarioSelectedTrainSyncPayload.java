package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScenarioSelectedTrainSyncPayload(UUID consistId, List<UUID> routeIds, boolean driverEnabled, boolean loopRoute, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) implements CustomPacketPayload {
    public static final Type<ScenarioSelectedTrainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_selected_train_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioSelectedTrainSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.routeIds().size());
                for (UUID routeId : payload.routeIds()) {
                    buffer.writeUUID(routeId);
                }

                buffer.writeBoolean(payload.driverEnabled());
                buffer.writeBoolean(payload.loopRoute());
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

                return new ScenarioSelectedTrainSyncPayload(consistId, List.copyOf(routeIds), buffer.readBoolean(), buffer.readBoolean(), buffer.readUtf(64), buffer.readUtf(64), buffer.readInt(), buffer.readInt());
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
