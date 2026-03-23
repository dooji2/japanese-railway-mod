package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScenarioSelectedTrainSyncPayload(UUID consistId, List<UUID> routeIds, boolean driverEnabled, boolean loopRoute) implements CustomPacketPayload {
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
            },
            buffer -> {
                UUID consistId = buffer.readUUID();
                int routeIdCount = buffer.readVarInt();
                List<UUID> routeIds = new ArrayList<>(routeIdCount);
                for (int routeIdIndex = 0; routeIdIndex < routeIdCount; routeIdIndex++) {
                    routeIds.add(buffer.readUUID());
                }

                return new ScenarioSelectedTrainSyncPayload(consistId, routeIds, buffer.readBoolean(), buffer.readBoolean());
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
