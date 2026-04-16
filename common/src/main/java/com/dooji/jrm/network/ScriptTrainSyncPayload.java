package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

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
                    buffer.writeVarInt(routeState.routeIds().size());
                    for (UUID routeId : routeState.routeIds()) {
                        buffer.writeUUID(routeId);
                    }
                }

                buffer.writeVarInt(payload.driverStatesByConsist().size());
                for (DriverState driverState : payload.driverStatesByConsist()) {
                    buffer.writeUUID(driverState.consistId());
                    buffer.writeBoolean(driverState.enabled());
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
                    int routeCount = buffer.readVarInt();
                    List<UUID> routeIds = new ArrayList<>(routeCount);
                    for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
                        routeIds.add(buffer.readUUID());
                    }

                    routesByConsist.add(new RouteState(consistId, List.copyOf(routeIds)));
                }

                int driverStateCount = buffer.readVarInt();
                List<DriverState> driverStatesByConsist = new ArrayList<>(driverStateCount);
                for (int driverStateIndex = 0; driverStateIndex < driverStateCount; driverStateIndex++) {
                    UUID consistId = buffer.readUUID();
                    boolean enabled = buffer.readBoolean();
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

                    driverStatesByConsist.add(new DriverState(consistId, enabled, loopRoute, serviceType, serviceName, serviceBackgroundColor, serviceTextColor, runtime));
                }

                return new ScriptTrainSyncPayload(List.copyOf(routesByConsist), List.copyOf(driverStatesByConsist));
            }
    );

    public static ScriptTrainSyncPayload build(Level level) {
        ScenarioTrainRouteRegistry routeRegistry = ScenarioTrainRouteRegistry.get(level);
        List<RouteState> routesByConsist = new ArrayList<>();
        for (UUID consistId : routeRegistry.consistIds()) {
            routesByConsist.add(new RouteState(consistId, routeRegistry.route(consistId)));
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

    public record RouteState(UUID consistId, List<UUID> routeIds) {}

    public record DriverState(
            UUID consistId,
            boolean enabled,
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
                    loopRoute,
                    runtime == null ? null : new ScenarioTrainDriverRegistry.DriverRuntime(
                            consistId,
                            false,
                            Vec3.ZERO,
                            runtime.globalTargetIndex(),
                            0L,
                            runtime.dwelling(),
                            runtime.platformDoorSide(),
                            Double.POSITIVE_INFINITY,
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
