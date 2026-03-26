package com.dooji.jrm.network;

import com.dooji.jrm.client.gui.ModelPickerScreen;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.render.ScenarioEditorMapRenderer;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainSelectionManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public class JRMNetworking {
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(TrainThrottlePayload.TYPE, JRMNetworking::handleThrottle);
        ServerPlayNetworking.registerGlobalReceiver(TrainHornPayload.TYPE, JRMNetworking::handleHorn);
        ServerPlayNetworking.registerGlobalReceiver(TrainReverserPayload.TYPE, JRMNetworking::handleReverser);
        ServerPlayNetworking.registerGlobalReceiver(TrainDoorPayload.TYPE, JRMNetworking::handleDoor);
        ServerPlayNetworking.registerGlobalReceiver(TrainAtsAckPayload.TYPE, JRMNetworking::handleAtsAck);
        ServerPlayNetworking.registerGlobalReceiver(TrainInteriorLightsPayload.TYPE, JRMNetworking::handleInteriorLights);
        ServerPlayNetworking.registerGlobalReceiver(TrainTakeLeadPayload.TYPE, JRMNetworking::handleTakeLead);
        ServerPlayNetworking.registerGlobalReceiver(SpeedLimitSignPayload.TYPE, JRMNetworking::handleSpeedLimit);
        ServerPlayNetworking.registerGlobalReceiver(OpenModelPickerScreenPayload.TYPE, JRMNetworking::handleOpenModelPickerRequest);
        ServerPlayNetworking.registerGlobalReceiver(ApplyModelOptionPayload.TYPE, JRMNetworking::handleApplyModel);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkersRequestPayload.TYPE, JRMNetworking::handleScenarioPlatformMarkersRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkersCreatePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkersCreate);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkerUpdatePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkerUpdate);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkerDeletePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkerDelete);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioNetworkRequestPayload.TYPE, JRMNetworking::handleScenarioNetworkRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMapRequestPayload.TYPE, JRMNetworking::handleScenarioMapRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMapSubscriptionPayload.TYPE, JRMNetworking::handleScenarioMapSubscription);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioStationPayload.TYPE, JRMNetworking::handleSaveScenarioStation);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioStationDeletePayload.TYPE, JRMNetworking::handleScenarioStationDelete);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioRoutePayload.TYPE, JRMNetworking::handleSaveScenarioRoute);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioRouteDeletePayload.TYPE, JRMNetworking::handleScenarioRouteDelete);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainSelectionModePayload.TYPE, JRMNetworking::handleScenarioTrainSelectionMode);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioTrainRoutePayload.TYPE, JRMNetworking::handleSaveScenarioTrainRoute);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainDriverTogglePayload.TYPE, JRMNetworking::handleScenarioTrainDriverToggle);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainDriverLoopPayload.TYPE, JRMNetworking::handleScenarioTrainDriverLoop);

        ClientPlayNetworking.registerGlobalReceiver(OpenModelPickerScreenPayload.TYPE, JRMNetworking::handleOpenModelPickerClient);
        ClientPlayNetworking.registerGlobalReceiver(TrainHornClientPayload.TYPE, JRMNetworking::handleHornClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkersCreatePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkersCreateClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkersSyncPayload.TYPE, JRMNetworking::handleScenarioPlatformMarkersSyncClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkerUpdatePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkerUpdateClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioPlatformMarkerDeletePayload.TYPE, JRMNetworking::handleScenarioPlatformMarkerDeleteClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioNetworkSyncPayload.TYPE, JRMNetworking::handleScenarioNetworkSyncClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMapDataPayload.TYPE, JRMNetworking::handleScenarioMapDataClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMapDynamicPayload.TYPE, JRMNetworking::handleScenarioMapDynamicClient);
        ClientPlayNetworking.registerGlobalReceiver(ScenarioSelectedTrainSyncPayload.TYPE, JRMNetworking::handleScenarioSelectedTrainSyncClient);
    }

    public static void sendThrottleDelta(int throttleDelta) {
        sendToServer(new TrainThrottlePayload(throttleDelta));
    }

    public static void sendHorn(int trainId) {
        sendToServer(new TrainHornPayload(trainId));
    }

    public static void sendReverser(int reverserDirection) {
        sendToServer(new TrainReverserPayload(reverserDirection));
    }

    public static void sendDoor(byte doorSide) {
        sendToServer(new TrainDoorPayload(doorSide));
    }

    public static void sendAtsAck() {
        sendToServer(new TrainAtsAckPayload());
    }

    public static void sendInteriorLightsToggle() {
        sendToServer(new TrainInteriorLightsPayload());
    }

    public static void sendTakeLead() {
        sendToServer(new TrainTakeLeadPayload());
    }

    private static void sendToServer(CustomPacketPayload payload) {
        ClientPlayNetworking.send(payload);
    }

    private static void handleThrottle(TrainThrottlePayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.applyThrottle(player, payload.throttleDelta()));
    }

    private static void handleHorn(TrainHornPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> broadcastHorn(player));
    }

    private static void handleReverser(TrainReverserPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.applyReverser(player, payload.reverserDirection()));
    }

    private static void handleDoor(TrainDoorPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.applyDoor(player, payload.doorSide()));
    }

    private static void handleAtsAck(TrainAtsAckPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.acknowledgeAts(player));
    }

    private static void handleInteriorLights(TrainInteriorLightsPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.toggleInteriorLights(player));
    }

    private static void handleTakeLead(TrainTakeLeadPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.takeLead(player));
    }

    private static void handleSpeedLimit(SpeedLimitSignPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.applySpeedLimit(player, payload.blockPos(), payload.speedLimit()));
    }

    private static void handleOpenModelPickerRequest(OpenModelPickerScreenPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (player.hasPermissions(4)) {
                ServerPlayNetworking.send(player, payload);
            }
        });
    }

    private static void handleOpenModelPickerClient(OpenModelPickerScreenPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> Minecraft.getInstance().setScreen(new ModelPickerScreen(payload)));
    }

    private static void handleApplyModel(ApplyModelOptionPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!player.hasPermissions(4)) {
                return;
            }

            switch (payload.targetType()) {
                case RAIL_SEGMENT -> {
                    RailSegment railSegment = payload.railSegment();
                    if (railSegment == null) {
                        return;
                    }

                    if (player.level().getBlockEntity(railSegment.startPos()) instanceof RailNodeBlockEntity startNode && player.level().getBlockEntity(railSegment.endPos()) instanceof RailNodeBlockEntity endNode) {
                        startNode.setLinkModel(railSegment.endPos(), payload.modelId(), payload.railHeight());
                        endNode.setLinkModel(railSegment.startPos(), payload.modelId(), payload.railHeight());
                    }
                }

                case TRAIN_ENTITY -> {
                    Entity entity = player.level().getEntity(payload.trainEntityId());
                    if (!(entity instanceof TrainEntity train)) {
                        return;
                    }

                    CompoundTag runtimeProfile = payload.runtimeProfile();
                    if (runtimeProfile != null) {
                        TrainDefinition fallbackDefinition = TrainRegistry.get(payload.modelId());
                        TrainDefinition runtimeDefinition = TrainRuntimeProfile.load(runtimeProfile, fallbackDefinition, payload.modelId());
                        if (runtimeDefinition.id().equals(payload.modelId())) {
                            train.setRuntimeDefinition(runtimeDefinition);
                        } else {
                            train.clearRuntimeDefinition();
                        }
                    } else {
                        train.clearRuntimeDefinition();
                    }

                    train.setTrainType(payload.modelId());
                    train.setCouplerOffsets(payload.couplerFrontOffset(), payload.couplerRearOffset());
                }
            }
        });
    }

    private static void handleScenarioPlatformMarkersRequest(ScenarioPlatformMarkersRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            ServerPlayNetworking.send(player, new ScenarioPlatformMarkersSyncPayload(markerRegistry.markers()));
        });
    }

    private static void handleScenarioPlatformMarkersCreate(ScenarioPlatformMarkersCreatePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            ScenarioPlatformMarkersCreatePayload createPayload = new ScenarioPlatformMarkersCreatePayload(markerRegistry.addAndReturn(payload.marker()));
            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                ServerPlayNetworking.send(target, createPayload);
            }
        });
    }

    private static void handleScenarioPlatformMarkerUpdate(ScenarioPlatformMarkerUpdatePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            if (!markerRegistry.updateMarker(payload.marker())) {
                return;
            }

            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                ServerPlayNetworking.send(target, payload);
            }
        });
    }

    private static void handleScenarioPlatformMarkerDelete(ScenarioPlatformMarkerDeletePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            if (!markerRegistry.removeMarker(payload.markerId())) {
                return;
            }

            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                ServerPlayNetworking.send(target, payload);
            }
        });
    }

    private static void handleScenarioNetworkRequest(ScenarioNetworkRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> sendScenarioNetworkSync(context.player()));
    }

    private static void handleScenarioMapRequest(ScenarioMapRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ServerPlayNetworking.send(context.player(), ScenarioMapSync.build(context.player().serverLevel(), payload)));
    }

    private static void handleScenarioMapSubscription(ScenarioMapSubscriptionPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioMapPushManager.updateSubscription(context.player(), payload));
    }

    private static void handleSaveScenarioStation(SaveScenarioStationPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertStation(payload.station());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioStationDelete(ScenarioStationDeletePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeStation(payload.stationId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleSaveScenarioRoute(SaveScenarioRoutePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertRoute(payload.route());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioRouteDelete(ScenarioRouteDeletePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeRoute(payload.routeId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioTrainSelectionMode(ScenarioTrainSelectionModePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainSelectionManager.setSelecting(context.player(), payload.active()));
    }

    private static void handleSaveScenarioTrainRoute(SaveScenarioTrainRoutePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleRouteSave(context.player(), payload.consistId(), payload.routeIds()));
    }

    private static void handleScenarioTrainDriverToggle(ScenarioTrainDriverTogglePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleToggle(context.player(), payload.consistId(), payload.enabled()));
    }

    private static void handleScenarioTrainDriverLoop(ScenarioTrainDriverLoopPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleLoop(context.player(), payload.consistId(), payload.loopRoute()));
    }

    private static void handleScenarioPlatformMarkersCreateClient(ScenarioPlatformMarkersCreatePayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioPlatformMarkerClient.addSyncedMarker(payload.marker()));
    }

    private static void handleScenarioPlatformMarkersSyncClient(ScenarioPlatformMarkersSyncPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioPlatformMarkerClient.applySyncedMarkers(payload.markers()));
    }

    private static void handleScenarioPlatformMarkerUpdateClient(ScenarioPlatformMarkerUpdatePayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioPlatformMarkerClient.updateSyncedMarker(payload.marker()));
    }

    private static void handleScenarioPlatformMarkerDeleteClient(ScenarioPlatformMarkerDeletePayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioPlatformMarkerClient.removeSyncedMarker(payload.markerId()));
    }

    private static void handleScenarioNetworkSyncClient(ScenarioNetworkSyncPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> {
            if (Minecraft.getInstance().level == null) {
                return;
            }

            ScenarioNetworkRegistry.get(Minecraft.getInstance().level).setData(payload.stations(), payload.routes());
        });
    }

    private static void handleScenarioMapDataClient(ScenarioMapDataPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioEditorMapRenderer.applyNetworkData(payload));
    }

    private static void handleScenarioMapDynamicClient(ScenarioMapDynamicPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioEditorMapRenderer.applyDynamicData(payload));
    }

    private static void handleScenarioSelectedTrainSyncClient(ScenarioSelectedTrainSyncPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> ScenarioEditorClient.applySelectedTrain(payload.consistId(), payload.routeIds(), payload.driverEnabled(), payload.loopRoute()));
    }

    private static void handleHornClient(TrainHornClientPayload payload, ClientPlayNetworking.Context context) {
        context.client().execute(() -> {
            if (context.player() != null) {
                TrainSoundManager.playHorn(context.player().level(), payload.trainId());
            }
        });
    }

    private static void broadcastHorn(ServerPlayer player) {
        Integer hornTrainId = TrainControlHandlers.resolveHornTrainId(player);
        if (hornTrainId == null) {
            return;
        }

        TrainHornClientPayload payload = new TrainHornClientPayload(hornTrainId);
        for (ServerPlayer target : player.serverLevel().players()) {
            ServerPlayNetworking.send(target, payload);
        }
    }

    private static void sendScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        ServerPlayNetworking.send(player, new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes()));
    }

    private static void broadcastScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        ScenarioNetworkSyncPayload payload = new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes());
        for (ServerPlayer target : player.serverLevel().players()) {
            ServerPlayNetworking.send(target, payload);
        }
    }
}
