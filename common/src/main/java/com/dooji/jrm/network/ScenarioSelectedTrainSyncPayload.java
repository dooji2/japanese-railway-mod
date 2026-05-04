package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScenarioSelectedTrainSyncPayload(UUID consistId, List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries, boolean driverEnabled, boolean loopRoute, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) implements CustomPacketPayload {
    public static final Type<ScenarioSelectedTrainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_selected_train_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioSelectedTrainSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.taskEntries().size());
                for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : payload.taskEntries()) {
                    ScenarioTrainRouteRegistry.writeTaskEntry(buffer, taskEntry);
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
                int taskEntryCount = buffer.readVarInt();
                List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries = new ArrayList<>(taskEntryCount);
                for (int taskEntryIndex = 0; taskEntryIndex < taskEntryCount; taskEntryIndex++) {
                    taskEntries.add(ScenarioTrainRouteRegistry.readTaskEntry(buffer));
                }

                return new ScenarioSelectedTrainSyncPayload(consistId, List.copyOf(taskEntries), buffer.readBoolean(), buffer.readBoolean(), buffer.readUtf(64), buffer.readUtf(64), buffer.readInt(), buffer.readInt());
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
