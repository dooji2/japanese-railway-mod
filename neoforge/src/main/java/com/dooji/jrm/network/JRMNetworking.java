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
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class JRMNetworking {
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToServer(TrainThrottlePayload.TYPE, TrainThrottlePayload.STREAM_CODEC, JRMNetworking::handleThrottle);
        registrar.playToServer(TrainHornPayload.TYPE, TrainHornPayload.STREAM_CODEC, JRMNetworking::handleHorn);
        registrar.playToServer(TrainReverserPayload.TYPE, TrainReverserPayload.STREAM_CODEC, JRMNetworking::handleReverser);
        registrar.playToServer(TrainDoorPayload.TYPE, TrainDoorPayload.STREAM_CODEC, JRMNetworking::handleDoor);
        registrar.playToServer(TrainAtsAckPayload.TYPE, TrainAtsAckPayload.STREAM_CODEC, JRMNetworking::handleAtsAck);
        registrar.playToServer(TrainInteriorLightsPayload.TYPE, TrainInteriorLightsPayload.STREAM_CODEC, JRMNetworking::handleInteriorLights);
        registrar.playToServer(TrainTakeLeadPayload.TYPE, TrainTakeLeadPayload.STREAM_CODEC, JRMNetworking::handleTakeLead);
        registrar.playToServer(SpeedLimitSignPayload.TYPE, SpeedLimitSignPayload.STREAM_CODEC, JRMNetworking::handleSpeedLimit);
        registrar.playBidirectional(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC, new DirectionalPayloadHandler<>(JRMNetworking::handleOpenModelPickerClient, JRMNetworking::handleOpenModelPickerRequest));
        registrar.playToServer(ApplyModelOptionPayload.TYPE, ApplyModelOptionPayload.STREAM_CODEC, JRMNetworking::handleApplyModel);
        registrar.playToServer(ScenarioPlatformMarkersRequestPayload.TYPE, ScenarioPlatformMarkersRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkersRequest);
        registrar.playToServer(ScenarioPlatformMarkersCreatePayload.TYPE, ScenarioPlatformMarkersCreatePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkersCreate);
        registrar.playToServer(ScenarioPlatformMarkerUpdatePayload.TYPE, ScenarioPlatformMarkerUpdatePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkerUpdate);
        registrar.playToServer(ScenarioPlatformMarkerDeletePayload.TYPE, ScenarioPlatformMarkerDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkerDelete);
        registrar.playToServer(ScenarioNetworkRequestPayload.TYPE, ScenarioNetworkRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioNetworkRequest);
        registrar.playToServer(ScenarioMapRequestPayload.TYPE, ScenarioMapRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapRequest);
        registrar.playToServer(ScenarioMapSubscriptionPayload.TYPE, ScenarioMapSubscriptionPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapSubscription);
        registrar.playToServer(SaveScenarioStationPayload.TYPE, SaveScenarioStationPayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioStation);
        registrar.playToServer(ScenarioStationDeletePayload.TYPE, ScenarioStationDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioStationDelete);
        registrar.playToServer(SaveScenarioRoutePayload.TYPE, SaveScenarioRoutePayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioRoute);
        registrar.playToServer(ScenarioRouteDeletePayload.TYPE, ScenarioRouteDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioRouteDelete);
        registrar.playToServer(ScenarioTrainSelectionModePayload.TYPE, ScenarioTrainSelectionModePayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainSelectionMode);
        registrar.playToServer(SaveScenarioTrainRoutePayload.TYPE, SaveScenarioTrainRoutePayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioTrainRoute);
        registrar.playToServer(ScenarioTrainDriverTogglePayload.TYPE, ScenarioTrainDriverTogglePayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainDriverToggle);
        registrar.playToServer(ScenarioTrainDriverLoopPayload.TYPE, ScenarioTrainDriverLoopPayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainDriverLoop);

        registrar.playToClient(TrainHornClientPayload.TYPE, TrainHornClientPayload.STREAM_CODEC, JRMNetworking::handleHornClient);
        registrar.playToClient(ScenarioPlatformMarkersCreatePayload.TYPE, ScenarioPlatformMarkersCreatePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkersCreateClient);
        registrar.playToClient(ScenarioPlatformMarkersSyncPayload.TYPE, ScenarioPlatformMarkersSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkersSyncClient);
        registrar.playToClient(ScenarioPlatformMarkerUpdatePayload.TYPE, ScenarioPlatformMarkerUpdatePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkerUpdateClient);
        registrar.playToClient(ScenarioPlatformMarkerDeletePayload.TYPE, ScenarioPlatformMarkerDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioPlatformMarkerDeleteClient);
        registrar.playToClient(ScenarioNetworkSyncPayload.TYPE, ScenarioNetworkSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioNetworkSyncClient);
        registrar.playToClient(ScenarioMapDataPayload.TYPE, ScenarioMapDataPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapDataClient);
        registrar.playToClient(ScenarioMapDynamicPayload.TYPE, ScenarioMapDynamicPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapDynamicClient);
        registrar.playToClient(ScenarioSelectedTrainSyncPayload.TYPE, ScenarioSelectedTrainSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioSelectedTrainSyncClient);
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
        Minecraft client = Minecraft.getInstance();
        if (client.getConnection() == null) {
            return;
        }

        client.getConnection().send(new ServerboundCustomPayloadPacket(payload));
    }

    private static void handleThrottle(TrainThrottlePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.applyThrottle(player, payload.throttleDelta()));
    }

    private static void handleHorn(TrainHornPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> broadcastHorn(player));
    }

    private static void handleReverser(TrainReverserPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.applyReverser(player, payload.reverserDirection()));
    }

    private static void handleDoor(TrainDoorPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.applyDoor(player, payload.doorSide()));
    }

    private static void handleAtsAck(TrainAtsAckPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.acknowledgeAts(player));
    }

    private static void handleInteriorLights(TrainInteriorLightsPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.toggleInteriorLights(player));
    }

    private static void handleTakeLead(TrainTakeLeadPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.takeLead(player));
    }

    private static void handleSpeedLimit(SpeedLimitSignPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.applySpeedLimit(player, payload.blockPos(), payload.speedLimit()));
    }

    private static void handleOpenModelPickerRequest(OpenModelPickerScreenPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.hasPermissions(4)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        });
    }

    private static void handleOpenModelPickerClient(OpenModelPickerScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(new ModelPickerScreen(payload)));
    }

    private static void handleApplyModel(ApplyModelOptionPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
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

    private static void handleHornClient(TrainHornClientPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null) {
                TrainSoundManager.playHorn(context.player().level(), payload.trainId());
            }
        });
    }

    private static void handleScenarioPlatformMarkersRequest(ScenarioPlatformMarkersRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            PacketDistributor.sendToPlayer(player, new ScenarioPlatformMarkersSyncPayload(markerRegistry.markers()));
        });
    }

    private static void handleScenarioPlatformMarkersCreate(ScenarioPlatformMarkersCreatePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            ScenarioPlatformMarkersCreatePayload createPayload = new ScenarioPlatformMarkersCreatePayload(markerRegistry.addAndReturn(payload.marker()));
            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                PacketDistributor.sendToPlayer(target, createPayload);
            }
        });
    }

    private static void handleScenarioPlatformMarkerUpdate(ScenarioPlatformMarkerUpdatePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            if (!markerRegistry.updateMarker(payload.marker())) {
                return;
            }

            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                PacketDistributor.sendToPlayer(target, payload);
            }
        });
    }

    private static void handleScenarioPlatformMarkerDelete(ScenarioPlatformMarkerDeletePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioPlatformMarkerRegistry markerRegistry = ScenarioPlatformMarkerRegistry.get(player.serverLevel());
            if (!markerRegistry.removeMarker(payload.markerId())) {
                return;
            }

            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            for (ServerPlayer target : player.serverLevel().players()) {
                PacketDistributor.sendToPlayer(target, payload);
            }
        });
    }

    private static void handleScenarioNetworkRequest(ScenarioNetworkRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> sendScenarioNetworkSync(player));
    }

    private static void handleScenarioMapRequest(ScenarioMapRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> PacketDistributor.sendToPlayer(player, ScenarioMapSync.build(player.serverLevel(), payload)));
    }

    private static void handleScenarioMapSubscription(ScenarioMapSubscriptionPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioMapPushManager.updateSubscription(player, payload));
    }

    private static void handleSaveScenarioStation(SaveScenarioStationPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertStation(payload.station());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioStationDelete(ScenarioStationDeletePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeStation(payload.stationId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleSaveScenarioRoute(SaveScenarioRoutePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertRoute(payload.route());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioRouteDelete(ScenarioRouteDeletePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeRoute(payload.routeId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioTrainSelectionMode(ScenarioTrainSelectionModePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainSelectionManager.setSelecting(player, payload.active()));
    }

    private static void handleSaveScenarioTrainRoute(SaveScenarioTrainRoutePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleRouteSave(player, payload.consistId(), payload.routeIds()));
    }

    private static void handleScenarioTrainDriverToggle(ScenarioTrainDriverTogglePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleToggle(player, payload.consistId(), payload.enabled()));
    }

    private static void handleScenarioTrainDriverLoop(ScenarioTrainDriverLoopPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleLoop(player, payload.consistId(), payload.loopRoute()));
    }

    private static void handleScenarioPlatformMarkersCreateClient(ScenarioPlatformMarkersCreatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioPlatformMarkerClient.addSyncedMarker(payload.marker()));
    }

    private static void handleScenarioPlatformMarkersSyncClient(ScenarioPlatformMarkersSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioPlatformMarkerClient.applySyncedMarkers(payload.markers()));
    }

    private static void handleScenarioPlatformMarkerUpdateClient(ScenarioPlatformMarkerUpdatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioPlatformMarkerClient.updateSyncedMarker(payload.marker()));
    }

    private static void handleScenarioPlatformMarkerDeleteClient(ScenarioPlatformMarkerDeletePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioPlatformMarkerClient.removeSyncedMarker(payload.markerId()));
    }

    private static void handleScenarioNetworkSyncClient(ScenarioNetworkSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().level == null) {
                return;
            }

            ScenarioNetworkRegistry.get(Minecraft.getInstance().level).setData(payload.stations(), payload.routes());
        });
    }

    private static void handleScenarioMapDataClient(ScenarioMapDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorMapRenderer.applyNetworkData(payload));
    }

    private static void handleScenarioMapDynamicClient(ScenarioMapDynamicPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorMapRenderer.applyDynamicData(payload));
    }

    private static void handleScenarioSelectedTrainSyncClient(ScenarioSelectedTrainSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorClient.applySelectedTrain(payload.consistId(), payload.routeIds(), payload.driverEnabled(), payload.loopRoute()));
    }

    private static void broadcastHorn(ServerPlayer player) {
        Integer hornTrainId = TrainControlHandlers.resolveHornTrainId(player);
        if (hornTrainId == null) {
            return;
        }

        TrainHornClientPayload payload = new TrainHornClientPayload(hornTrainId);
        for (ServerPlayer target : player.serverLevel().players()) {
            PacketDistributor.sendToPlayer(target, payload);
        }
    }

    private static void sendScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        PacketDistributor.sendToPlayer(player, new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes()));
    }

    private static void broadcastScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        ScenarioNetworkSyncPayload payload = new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes());
        for (ServerPlayer target : player.serverLevel().players()) {
            PacketDistributor.sendToPlayer(target, payload);
        }
    }
}
