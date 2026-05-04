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

public record SaveScenarioTrainRoutePayload(UUID consistId, List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) implements CustomPacketPayload {
    public static final Type<SaveScenarioTrainRoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_train_route"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioTrainRoutePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.consistId());
                buffer.writeVarInt(payload.taskEntries().size());
                for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : payload.taskEntries()) {
                    ScenarioTrainRouteRegistry.writeTaskEntry(buffer, taskEntry);
                }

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

                return new SaveScenarioTrainRoutePayload(consistId, List.copyOf(taskEntries), buffer.readUtf(64), buffer.readUtf(64), buffer.readInt(), buffer.readInt());
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
