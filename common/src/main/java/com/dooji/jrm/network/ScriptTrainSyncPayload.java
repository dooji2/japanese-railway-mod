package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.train.script.ServerTrainScriptVars;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ScriptTrainSyncPayload(List<RouteState> routesByConsist, List<DriverState> driverStatesByConsist, List<ScriptVarState> scriptVarsByTrain) implements CustomPacketPayload {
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

                buffer.writeVarInt(payload.scriptVarsByTrain().size());
                for (ScriptVarState state : payload.scriptVarsByTrain()) {
                    buffer.writeUUID(state.trainId());
                    buffer.writeVarInt(state.vars().size());
                    for (ScriptVar var : state.vars()) {
                        buffer.writeUtf(var.name(), 64);
                        buffer.writeByte(var.type());
                        if (var.type() == ScriptVar.STRING) {
                            buffer.writeUtf(var.text(), 256);
                        } else {
                            buffer.writeDouble(var.number());
                        }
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

                int scriptStateCount = buffer.readVarInt();
                List<ScriptVarState> scriptVarsByTrain = new ArrayList<>(scriptStateCount);
                for (int scriptStateIndex = 0; scriptStateIndex < scriptStateCount; scriptStateIndex++) {
                    UUID trainId = buffer.readUUID();
                    int varCount = buffer.readVarInt();
                    List<ScriptVar> vars = new ArrayList<>(varCount);
                    for (int varIndex = 0; varIndex < varCount; varIndex++) {
                        String name = buffer.readUtf(64);
                        byte type = buffer.readByte();
                        if (type == ScriptVar.STRING) {
                            vars.add(new ScriptVar(name, type, 0.0, buffer.readUtf(256)));
                        } else {
                            vars.add(new ScriptVar(name, type, buffer.readDouble(), ""));
                        }
                    }

                    scriptVarsByTrain.add(new ScriptVarState(trainId, List.copyOf(vars)));
                }

                return new ScriptTrainSyncPayload(List.copyOf(routesByConsist), List.copyOf(driverStatesByConsist), List.copyOf(scriptVarsByTrain));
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

        List<ScriptVarState> scriptVarsByTrain = new ArrayList<>();
        for (Map.Entry<UUID, Map<String, ServerTrainScriptVars.Value>> entry : ServerTrainScriptVars.all().entrySet()) {
            List<ScriptVar> vars = new ArrayList<>();
            for (Map.Entry<String, ServerTrainScriptVars.Value> varEntry : entry.getValue().entrySet()) {
                ServerTrainScriptVars.Value value = varEntry.getValue();
                vars.add(new ScriptVar(varEntry.getKey(), value.type(), value.number(), value.text()));
            }

            scriptVarsByTrain.add(new ScriptVarState(entry.getKey(), List.copyOf(vars)));
        }

        return new ScriptTrainSyncPayload(List.copyOf(routesByConsist), List.copyOf(driverStatesByConsist), List.copyOf(scriptVarsByTrain));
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

    public record ScriptVarState(UUID trainId, List<ScriptVar> vars) {}

    public record ScriptVar(String name, byte type, double number, String text) {
        public static final byte NUMBER = 0;
        public static final byte STRING = 1;
        public static final byte BOOL = 2;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
