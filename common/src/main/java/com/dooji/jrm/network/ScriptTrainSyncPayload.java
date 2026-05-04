package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ScriptTrainSyncPayload(List<RouteState> routesByConsist, List<DriverState> driverStatesByConsist) implements CustomPacketPayload {
    public static final Type<ScriptTrainSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "script_train_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScriptTrainSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.routesByConsist().size());
                for (RouteState routeState : payload.routesByConsist()) {
                    buffer.writeUUID(routeState.consistId());
                    buffer.writeVarInt(routeState.taskEntries().size());
                    for (ScenarioTrainRouteRegistry.TaskEntry taskEntry : routeState.taskEntries()) {
                        ScenarioTrainRouteRegistry.writeTaskEntry(buffer, taskEntry);
                    }
                }

                buffer.writeVarInt(payload.driverStatesByConsist().size());
                for (DriverState driverState : payload.driverStatesByConsist()) {
                    buffer.writeUUID(driverState.consistId());
                    buffer.writeBoolean(driverState.enabled());
                    buffer.writeBoolean(driverState.manualScheduleActive());
                    buffer.writeBoolean(driverState.loopRoute());
                    buffer.writeUtf(driverState.serviceType(), 64);
                    buffer.writeUtf(driverState.serviceName(), 64);
                    buffer.writeInt(driverState.serviceBackgroundColor());
                    buffer.writeInt(driverState.serviceTextColor());
                    buffer.writeBoolean(driverState.runtime() != null);
                    if (driverState.runtime() != null) {
                        buffer.writeVarInt(driverState.runtime().globalTargetIndex());
                        buffer.writeBoolean(driverState.runtime().dwelling());
                        buffer.writeUtf(driverState.runtime().platformDoorSide(), 16);
                        buffer.writeVarInt(driverState.runtime().occupiedPassengerSeatCount());
                    }
                }
            },
            buffer -> {
                int routeStateCount = buffer.readVarInt();
                List<RouteState> routesByConsist = new ArrayList<>(routeStateCount);
                for (int routeStateIndex = 0; routeStateIndex < routeStateCount; routeStateIndex++) {
                    UUID consistId = buffer.readUUID();
                    int taskCount = buffer.readVarInt();
                    List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries = new ArrayList<>(taskCount);
                    for (int taskIndex = 0; taskIndex < taskCount; taskIndex++) {
                        taskEntries.add(ScenarioTrainRouteRegistry.readTaskEntry(buffer));
                    }

                    routesByConsist.add(new RouteState(consistId, List.copyOf(taskEntries)));
                }

                int driverStateCount = buffer.readVarInt();
                List<DriverState> driverStatesByConsist = new ArrayList<>(driverStateCount);
                for (int driverStateIndex = 0; driverStateIndex < driverStateCount; driverStateIndex++) {
                    UUID consistId = buffer.readUUID();
                    boolean enabled = buffer.readBoolean();
                    boolean manualScheduleActive = buffer.readBoolean();
                    boolean loopRoute = buffer.readBoolean();
                    String serviceType = buffer.readUtf(64);
                    String serviceName = buffer.readUtf(64);
                    int serviceBackgroundColor = buffer.readInt();
                    int serviceTextColor = buffer.readInt();
                    DriverRuntime runtime = null;
                    if (buffer.readBoolean()) {
                        runtime = new DriverRuntime(
                                buffer.readVarInt(),
                                buffer.readBoolean(),
                                buffer.readUtf(16),
                                buffer.readVarInt()
                        );
                    }

                    driverStatesByConsist.add(new DriverState(consistId, enabled, manualScheduleActive, loopRoute, serviceType, serviceName, serviceBackgroundColor, serviceTextColor, runtime));
                }

                return new ScriptTrainSyncPayload(List.copyOf(routesByConsist), List.copyOf(driverStatesByConsist));
            }
    );

    public static ScriptTrainSyncPayload build(Level level) {
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(level);
        List<RouteState> routesByConsist = new ArrayList<>();
        for (UUID consistId : routeRegistry.consistIds()) {
            routesByConsist.add(new RouteState(consistId, routeRegistry.taskEntries(consistId)));
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        List<DriverState> driverStatesByConsist = new ArrayList<>();
        for (UUID consistId : driverRegistry.consistIds()) {
            ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
            ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
            DriverRuntime runtime = driverRuntime == null ? null : new DriverRuntime(
                    driverRuntime.globalTargetIndex(),
                    driverRuntime.dwelling(),
                    driverRuntime.platformDoorSide(),
                    driverRuntime.occupiedPassengerSeatCount()
            );
            driverStatesByConsist.add(new DriverState(
                    consistId,
                    driverState.enabled(),
                    driverState.manualScheduleActive(),
                    driverState.loopRoute(),
                    driverState.serviceType(),
                    driverState.serviceName(),
                    driverState.serviceBackgroundColor(),
                    driverState.serviceTextColor(),
                    runtime
            ));
        }

        return new ScriptTrainSyncPayload(List.copyOf(routesByConsist), List.copyOf(driverStatesByConsist));
    }

    public record RouteState(UUID consistId, List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries) {}

    public record DriverState(
            UUID consistId,
            boolean enabled,
            boolean manualScheduleActive,
            boolean loopRoute,
            String serviceType,
            String serviceName,
            int serviceBackgroundColor,
            int serviceTextColor,
            DriverRuntime runtime
    ) {
        public ScenarioTrainDriverRegistry.DriverState toRegistryState() {
            return new ScenarioTrainDriverRegistry.DriverState(
                    enabled,
                    manualScheduleActive,
                    loopRoute,
                    runtime == null ? null : ScenarioTrainDriverRegistry.DriverRuntime.script(
                            runtime.globalTargetIndex(),
                            runtime.dwelling(),
                            runtime.platformDoorSide(),
                            runtime.occupiedPassengerSeatCount()
                    ),
                    serviceType,
                    serviceName,
                    serviceBackgroundColor,
                    serviceTextColor
            ).normalized();
        }
    }

    public record DriverRuntime(int globalTargetIndex, boolean dwelling, String platformDoorSide, int occupiedPassengerSeatCount) {}

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
