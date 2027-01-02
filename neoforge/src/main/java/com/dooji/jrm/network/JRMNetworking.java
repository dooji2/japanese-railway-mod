package com.dooji.jrm.network;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
import com.dooji.jrm.client.gui.ModelPickerScreen;
import com.dooji.jrm.client.hud.ScenarioEditorHud;
import com.dooji.jrm.client.hud.SelectionHintHud;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.scenario.ScenarioCompleteClient;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioRejoinClient;
import com.dooji.jrm.client.scenario.render.ScenarioEditorMapRenderer;
import com.dooji.jrm.client.scenario.render.ScenarioTrainConsistScreen;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.client.render.RailWorldRenderer;
import com.dooji.jrm.client.script.ScriptTrainData;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.item.WrenchItem;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.RailwayPidsBlock;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSoundMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
import com.dooji.jrm.train.script.TrainScriptEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

public final class JRMNetworking {
    private JRMNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToServer(TrainThrottlePayload.TYPE, TrainThrottlePayload.STREAM_CODEC, JRMNetworking::handleThrottle);
        registrar.playToServer(TrainHornPayload.TYPE, TrainHornPayload.STREAM_CODEC, JRMNetworking::handleHorn);
        registrar.playToServer(TrainReverserPayload.TYPE, TrainReverserPayload.STREAM_CODEC, JRMNetworking::handleReverser);
        registrar.playToServer(TrainDoorPayload.TYPE, TrainDoorPayload.STREAM_CODEC, JRMNetworking::handleDoor);
        registrar.playToServer(TrainAtsAckPayload.TYPE, TrainAtsAckPayload.STREAM_CODEC, JRMNetworking::handleAtsAck);
        registrar.playToServer(TrainInteriorLightsPayload.TYPE, TrainInteriorLightsPayload.STREAM_CODEC, JRMNetworking::handleInteriorLights);
        registrar.playToServer(TrainHeadTailLightsPayload.TYPE, TrainHeadTailLightsPayload.STREAM_CODEC, JRMNetworking::handleHeadTailLights);
        registrar.playToServer(TrainPantographPayload.TYPE, TrainPantographPayload.STREAM_CODEC, JRMNetworking::handlePantograph);
        registrar.playToServer(TrainTakeLeadPayload.TYPE, TrainTakeLeadPayload.STREAM_CODEC, JRMNetworking::handleTakeLead);
        registrar.playToServer(TrainPartInteractPayload.TYPE, TrainPartInteractPayload.STREAM_CODEC, JRMNetworking::handleTrainPartInteract);
        registrar.playToServer(TrainWalkingEnterPayload.TYPE, TrainWalkingEnterPayload.STREAM_CODEC, JRMNetworking::handleTrainWalkingEnter);
        registrar.playToServer(TrainWalkingInputPayload.TYPE, TrainWalkingInputPayload.STREAM_CODEC, JRMNetworking::handleTrainWalkingInput);
        registrar.playToServer(SpeedLimitSignPayload.TYPE, SpeedLimitSignPayload.STREAM_CODEC, JRMNetworking::handleSpeedLimit);
        registrar.playToServer(SpeedSignOverlayPayload.TYPE, SpeedSignOverlayPayload.STREAM_CODEC, JRMNetworking::handleSpeedSignOverlay);
        registrar.playToServer(StationSignOverlayPayload.TYPE, StationSignOverlayPayload.STREAM_CODEC, JRMNetworking::handleStationSignOverlay);
        registrar.playToServer(RailwaySignOverlayPayload.TYPE, RailwaySignOverlayPayload.STREAM_CODEC, JRMNetworking::handleRailwaySignOverlay);
        registrar.playBidirectional(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC, new DirectionalPayloadHandler<>(JRMNetworking::handleOpenModelPickerClient, JRMNetworking::handleOpenModelPickerRequest));
        registrar.playToServer(ApplyModelOptionPayload.TYPE, ApplyModelOptionPayload.STREAM_CODEC, JRMNetworking::handleApplyModel);
        registrar.playToServer(RailSegmentsSubscriptionPayload.TYPE, RailSegmentsSubscriptionPayload.STREAM_CODEC, JRMNetworking::handleRailSegmentsSubscription);
        registrar.playToServer(ScenarioMarkersRequestPayload.TYPE, ScenarioMarkersRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioMarkersRequest);
        registrar.playBidirectional(ScenarioMarkerCreatePayload.TYPE, ScenarioMarkerCreatePayload.STREAM_CODEC, new DirectionalPayloadHandler<>(JRMNetworking::handleScenarioMarkerCreateClient, JRMNetworking::handleScenarioMarkerCreate));
        registrar.playBidirectional(ScenarioMarkerUpdatePayload.TYPE, ScenarioMarkerUpdatePayload.STREAM_CODEC, new DirectionalPayloadHandler<>(JRMNetworking::handleScenarioMarkerUpdateClient, JRMNetworking::handleScenarioMarkerUpdate));
        registrar.playBidirectional(ScenarioMarkerDeletePayload.TYPE, ScenarioMarkerDeletePayload.STREAM_CODEC, new DirectionalPayloadHandler<>(JRMNetworking::handleScenarioMarkerDeleteClient, JRMNetworking::handleScenarioMarkerDelete));
        registrar.playToServer(ScenarioGantryConnectionPayload.TYPE, ScenarioGantryConnectionPayload.STREAM_CODEC, JRMNetworking::handleScenarioGantryConnection);
        registrar.playToServer(ScenarioNetworkRequestPayload.TYPE, ScenarioNetworkRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioNetworkRequest);
        registrar.playToServer(ScriptRequestPayload.TYPE, ScriptRequestPayload.STREAM_CODEC, JRMNetworking::handleScriptRequest);
        registrar.playToServer(ScenarioMapRequestPayload.TYPE, ScenarioMapRequestPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapRequest);
        registrar.playToServer(ScenarioMapSubscriptionPayload.TYPE, ScenarioMapSubscriptionPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapSubscription);
        registrar.playToServer(SaveScenarioStationPayload.TYPE, SaveScenarioStationPayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioStation);
        registrar.playToServer(ScenarioStationDeletePayload.TYPE, ScenarioStationDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioStationDelete);
        registrar.playToServer(SaveScenarioRoutePayload.TYPE, SaveScenarioRoutePayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioRoute);
        registrar.playToServer(ScenarioRouteDeletePayload.TYPE, ScenarioRouteDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioRouteDelete);
        registrar.playToServer(SaveScenarioLinePayload.TYPE, SaveScenarioLinePayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioLine);
        registrar.playToServer(ScenarioLineDeletePayload.TYPE, ScenarioLineDeletePayload.STREAM_CODEC, JRMNetworking::handleScenarioLineDelete);
        registrar.playToServer(SaveScenarioTrainRoutePayload.TYPE, SaveScenarioTrainRoutePayload.STREAM_CODEC, JRMNetworking::handleSaveScenarioTrainRoute);
        registrar.playToServer(ScenarioTrainSpawnPayload.TYPE, ScenarioTrainSpawnPayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainSpawn);
        registrar.playToServer(ScenarioTrainDriverTogglePayload.TYPE, ScenarioTrainDriverTogglePayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainDriverToggle);
        registrar.playToServer(ScenarioTrainDriverLoopPayload.TYPE, ScenarioTrainDriverLoopPayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainDriverLoop);
        registrar.playToServer(ScenarioTrainDriverStartPayload.TYPE, ScenarioTrainDriverStartPayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainDriverStart);
        registrar.playToServer(ScenarioSelectTrainPayload.TYPE, ScenarioSelectTrainPayload.STREAM_CODEC, JRMNetworking::handleScenarioSelectTrain);
        registrar.playToServer(RailwayPidsConfigPayload.TYPE, RailwayPidsConfigPayload.STREAM_CODEC, JRMNetworking::handleRailwayPidsConfig);
        registrar.playToServer(RailwayPidsOverlayPayload.TYPE, RailwayPidsOverlayPayload.STREAM_CODEC, JRMNetworking::handleRailwayPidsOverlay);

        registrar.playToClient(TrainHornClientPayload.TYPE, TrainHornClientPayload.STREAM_CODEC, JRMNetworking::handleHornClient);
        registrar.playToClient(TrainWalkingSyncPayload.TYPE, TrainWalkingSyncPayload.STREAM_CODEC, JRMNetworking::handleTrainWalkingSyncClient);
        registrar.playToClient(SelectionHintPayload.TYPE, SelectionHintPayload.STREAM_CODEC, JRMNetworking::handleSelectionHintClient);
        registrar.playToClient(CompatibleModulesSyncPayload.TYPE, CompatibleModulesSyncPayload.STREAM_CODEC, JRMNetworking::handleCompatibleModulesSyncClient);
        registrar.playToClient(ScenarioMarkersSyncPayload.TYPE, ScenarioMarkersSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioMarkersSyncClient);
        registrar.playToClient(ScenarioNetworkSyncPayload.TYPE, ScenarioNetworkSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioNetworkSyncClient);
        registrar.playToClient(ScriptTrainSyncPayload.TYPE, ScriptTrainSyncPayload.STREAM_CODEC, JRMNetworking::handleScriptTrainSyncClient);
        registrar.playToClient(TrainSnapshotSyncPayload.TYPE, TrainSnapshotSyncPayload.STREAM_CODEC, JRMNetworking::handleTrainSnapshotSyncClient);
        registrar.playToClient(ScriptTrackSyncPayload.TYPE, ScriptTrackSyncPayload.STREAM_CODEC, JRMNetworking::handleScriptTrackSyncClient);
        registrar.playToClient(RailSegmentsSyncPayload.TYPE, RailSegmentsSyncPayload.STREAM_CODEC, JRMNetworking::handleRailSegmentsSyncClient);
        registrar.playToClient(ScenarioMapDataPayload.TYPE, ScenarioMapDataPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapDataClient);
        registrar.playToClient(ScenarioMapDynamicPayload.TYPE, ScenarioMapDynamicPayload.STREAM_CODEC, JRMNetworking::handleScenarioMapDynamicClient);
        registrar.playToClient(ScenarioSelectedTrainSyncPayload.TYPE, ScenarioSelectedTrainSyncPayload.STREAM_CODEC, JRMNetworking::handleScenarioSelectedTrainSyncClient);
        registrar.playToClient(ScenarioTrainSpawnResultPayload.TYPE, ScenarioTrainSpawnResultPayload.STREAM_CODEC, JRMNetworking::handleScenarioTrainSpawnResultClient);
        registrar.playToClient(ScenarioEditorHudPayload.TYPE, ScenarioEditorHudPayload.STREAM_CODEC, JRMNetworking::handleScenarioEditorHudClient);
        registrar.playToClient(ScenarioRejoinPayload.TYPE, ScenarioRejoinPayload.STREAM_CODEC, JRMNetworking::handleScenarioRejoinClient);
        registrar.playToClient(ScenarioCompletePayload.TYPE, ScenarioCompletePayload.STREAM_CODEC, JRMNetworking::handleScenarioCompleteClient);
    }

    public static void sendThrottleDelta(int throttleDelta) {
        sendToServer(new TrainThrottlePayload(throttleDelta));
    }

    public static void sendHorn() {
        sendToServer(new TrainHornPayload());
    }

    public static void sendReverser(int reverserDirection) {
        sendToServer(new TrainReverserPayload(reverserDirection));
    }

    public static void sendDoor(String door) {
        sendToServer(new TrainDoorPayload(door, true));
    }

    public static void sendAtsAck() {
        sendToServer(new TrainAtsAckPayload());
    }

    public static void sendInteriorLightsToggle() {
        sendToServer(new TrainInteriorLightsPayload());
    }

    public static void sendHeadTailLightsToggle() {
        sendToServer(new TrainHeadTailLightsPayload());
    }

    public static void sendPantographToggle() {
        sendToServer(new TrainPantographPayload());
    }

    public static void sendTakeLead() {
        sendToServer(new TrainTakeLeadPayload());
    }

    public static void sendTrainPartInteract(int trainEntityId, String part, String action, double hitX, double hitY, double hitZ, double delta) {
        sendToServer(new TrainPartInteractPayload(trainEntityId, part, action, hitX, hitY, hitZ, delta));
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
        context.enqueueWork(() -> TrainControlHandlers.applyDoor(player, payload.door(), payload.entireSide()));
    }

    private static void handleAtsAck(TrainAtsAckPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.acknowledgeAts(player));
    }

    private static void handleInteriorLights(TrainInteriorLightsPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.toggleInteriorLights(player));
    }

    private static void handleHeadTailLights(TrainHeadTailLightsPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.toggleHeadTailLights(player));
    }

    private static void handlePantograph(TrainPantographPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.togglePantograph(player));
    }

    private static void handleTakeLead(TrainTakeLeadPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.takeLead(player));
    }

    private static void handleTrainPartInteract(TrainPartInteractPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (entity instanceof TrainEntity train && Math.sqrt(player.distanceToSqr(train)) <= 100.0) {
                ServerTrainScriptRegistry.interact(player, train, payload.part(), new TrainScriptEvent(payload.action(), payload.hitX(), payload.hitY(), payload.hitZ(), payload.delta()));
            }
        });
    }

    private static void handleTrainWalkingEnter(TrainWalkingEnterPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (!(entity instanceof TrainEntity train)
                    || !train.walking().enterPlayer(player, new Vec3(payload.localX(), payload.localY(), payload.localZ()), payload.strafe(), payload.forward())) {
                PacketDistributor.sendToPlayer(player, TrainWalkingSyncPayload.clear(player.getId()));
            }
        });
    }

    private static void handleTrainWalkingInput(TrainWalkingInputPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (entity instanceof TrainEntity train) {
                train.walking().queueInput(player, payload.localX(), payload.localZ(), payload.shiftKeyDown());
            }
        });
    }

    private static void handleSpeedLimit(SpeedLimitSignPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> TrainControlHandlers.applySpeedLimit(player, payload.blockPos(), payload.speedLimit()));
    }

    private static void handleSpeedSignOverlay(SpeedSignOverlayPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof AbstractSpeedLimitSignBlockEntity blockEntity) {
                blockEntity.setOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleStationSignOverlay(StationSignOverlayPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isStationSign()) {
                blockEntity.setStationSignOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleRailwaySignOverlay(RailwaySignOverlayPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwaySign()) {
                blockEntity.setRailwaySignOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleRailwayPidsOverlay(RailwayPidsOverlayPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
                blockEntity.setRailwayPidsOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleOpenModelPickerRequest(OpenModelPickerScreenPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (!player.hasPermissions(4)) {
                return;
            }

            boolean validTarget = switch (payload.targetType()) {
                case PIDS -> RailwayPidsBlock.modelPickerTarget(player, payload.blockPos()) != null;
                case TRACKSIDE -> WrenchItem.tracksideModelPickerTarget(player, payload.blockPos()) != null;
                default -> true;
            };
            if (validTarget) {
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
                        startNode.setLinkModel(railSegment.endPos(), payload.modelId(), payload.railHeight(), payload.gauge(), payload.electrified(), payload.cant());
                        endNode.setLinkModel(railSegment.startPos(), payload.modelId(), payload.railHeight(), payload.gauge(), payload.electrified(), -payload.cant());
                    }
                }

                case PIDS -> {
                    ObjModelBlockEntity blockEntity = RailwayPidsBlock.modelPickerTarget(player, payload.blockPos());
                    if (blockEntity != null) {
                        blockEntity.setRailwayPidsModelId(payload.modelId());
                    }
                }

                case TRACKSIDE -> WrenchItem.applyTracksideModel(player, payload.blockPos(), payload.modelId());

                case TRAIN_ENTITY -> {
                    Entity entity = player.level().getEntity(payload.trainEntityId());
                    if (!(entity instanceof TrainEntity train)) {
                        return;
                    }

                    TrainDefinition previousDefinition = train.getDefinition();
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

                    train.setTrainType(payload.modelId(), previousDefinition);
                    train.setCouplerOffsets(payload.couplerFrontOffset(), payload.couplerRearOffset());
                }
            }
        });
    }

    private static void handleRailSegmentsSubscription(RailSegmentsSubscriptionPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> RailSegmentsPushManager.updateSubscription(player, payload));
    }

    private static void handleHornClient(TrainHornClientPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() != null) {
                TrainSoundManager.playHorn(context.player().level(), payload.trainId());
            }
        });
    }

    private static void handleTrainWalkingSyncClient(TrainWalkingSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> TrainWalkingManager.updateClientStateFromPacket(payload, context.player()));
    }

    private static void handleSelectionHintClient(SelectionHintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> SelectionHintHud.apply(payload));
    }

    private static void handleCompatibleModulesSyncClient(CompatibleModulesSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> CompatibleModulesSyncPayload.applyClient(payload));
    }

    private static void handleScenarioMarkersRequest(ScenarioMarkersRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            PacketDistributor.sendToPlayer(player, new ScenarioMarkersSyncPayload(allMarkers(player.serverLevel())));
        });
    }

    private static void handleScenarioMarkerCreate(ScenarioMarkerCreatePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            boolean multipleLinkMarkers = payload.marker().markerType() == MarkerType.LINK
                    && ScenarioLinkMarkerRegistry.allowsMultipleMarkers(player.serverLevel(), payload.marker().linkedBlockPos());
            ScenarioLinkMarkerRegistry.LinkMarker existingLinkMarker = payload.marker().markerType() == MarkerType.LINK && payload.marker().linkedBlockPos() != null && !multipleLinkMarkers
                    ? ScenarioLinkMarkerRegistry.get(player.serverLevel()).findByLinkedBlockPos(payload.marker().linkedBlockPos())
                    : null;
            PlatformDoorMarker existingPlatformDoorMarker = payload.marker().markerType() == MarkerType.PLATFORM_DOOR && payload.marker().platformMarkerId() > 0 && !payload.marker().stopAreaSide().isBlank()
                    ? ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).marker(payload.marker().platformMarkerId(), "RIGHT".equalsIgnoreCase(payload.marker().stopAreaSide()) ? ScenarioPlatformMarkerRegistry.StopAreaSide.RIGHT : ScenarioPlatformMarkerRegistry.StopAreaSide.LEFT)
                    : null;
            ScenarioMarkerData createdMarker = addMarker(player, payload.marker());
            if (createdMarker == null) {
                return;
            }

            for (ServerPlayer target : player.serverLevel().players()) {
                if (existingLinkMarker != null || existingPlatformDoorMarker != null) {
                    PacketDistributor.sendToPlayer(target, new ScenarioMarkerUpdatePayload(createdMarker));
                } else {
                    PacketDistributor.sendToPlayer(target, new ScenarioMarkerCreatePayload(createdMarker));
                }
            }
        });
    }

    private static void handleScenarioMarkerUpdate(ScenarioMarkerUpdatePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            List<Integer> removedPlatformDoorMarkerIds = new ArrayList<>();
            if (!updateMarker(player, payload.marker(), removedPlatformDoorMarkerIds)) {
                return;
            }

            for (ServerPlayer target : player.serverLevel().players()) {
                PacketDistributor.sendToPlayer(target, payload);
                for (int removedMarkerId : removedPlatformDoorMarkerIds) {
                    PacketDistributor.sendToPlayer(target, new ScenarioMarkerDeletePayload(MarkerType.PLATFORM_DOOR, removedMarkerId));
                }
            }
        });
    }

    private static void handleScenarioMarkerDelete(ScenarioMarkerDeletePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            List<Integer> removedPlatformDoorMarkerIds = new ArrayList<>();
            if (!removeMarker(player, payload.markerType(), payload.markerId(), removedPlatformDoorMarkerIds)) {
                return;
            }

            for (ServerPlayer target : player.serverLevel().players()) {
                PacketDistributor.sendToPlayer(target, payload);
                for (int removedMarkerId : removedPlatformDoorMarkerIds) {
                    PacketDistributor.sendToPlayer(target, new ScenarioMarkerDeletePayload(MarkerType.PLATFORM_DOOR, removedMarkerId));
                }
            }
        });
    }

    private static void handleScenarioGantryConnection(ScenarioGantryConnectionPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioGantryHandlers.toggleConnection(player, payload.markerId(), payload.selection(), payload.trackIndex(), payload.otherTrackIndex()));
    }

    private static List<ScenarioMarkerData> allMarkers(ServerLevel level) {
        List<ScenarioMarkerData> markers = new ArrayList<>();
        for (PlatformMarker marker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.platform(marker));
        }

        for (PlatformDoorMarker marker : ScenarioPlatformDoorMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.platformDoor(marker));
        }

        for (SidingMarker marker : ScenarioSidingMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.siding(marker));
        }

        for (ScenarioLinkMarkerRegistry.LinkMarker marker : ScenarioLinkMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.link(marker));
        }

        for (ScenarioSoundMarkerRegistry.SoundMarker marker : ScenarioSoundMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.sound(marker));
        }

        ScenarioGantryHandlers.addMarkers(level, markers);

        return markers;
    }

    private static ScenarioMarkerData addMarker(ServerPlayer player, ScenarioMarkerData marker) {
        if (marker.markerType() == MarkerType.PLATFORM) {
            ScenarioMapPushManager.markStaticDirty(player.serverLevel());
            return ScenarioMarkerData.platform(ScenarioPlatformMarkerRegistry.get(player.serverLevel()).addAndReturn(marker.platformMarker()));
        }

        if (marker.markerType() == MarkerType.PLATFORM_DOOR) {
            return ScenarioMarkerData.platformDoor(ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).addAndReturn(marker.platformDoorMarker()));
        }

        if (marker.markerType() == MarkerType.LINK) {
            ScenarioMarkerData linkMarker = ScenarioMarkerData.link(ScenarioLinkMarkerRegistry.get(player.serverLevel()).addAndReturn(player.serverLevel(), marker.linkMarker()));
            ScenarioLinkMarkerRegistry.refreshLinkedBlock(player.serverLevel(), linkMarker.linkedBlockPos());
            return linkMarker;
        }

        if (marker.markerType() == MarkerType.SOUND) {
            ScenarioSoundMarkerRegistry.SoundMarker soundMarker = marker.soundMarker();
            if (!ScenarioSoundMarkerRegistry.isValidMarker(player.serverLevel(), soundMarker)) {
                return null;
            }

            return ScenarioMarkerData.sound(ScenarioSoundMarkerRegistry.get(player.serverLevel()).addAndReturn(soundMarker));
        }

        if (marker.markerType() == MarkerType.GANTRY) {
            return ScenarioGantryHandlers.addMarker(player, marker);
        }

        return ScenarioMarkerData.siding(ScenarioSidingMarkerRegistry.get(player.serverLevel()).addAndReturn(marker.sidingMarker()));
    }

    private static boolean updateMarker(ServerPlayer player, ScenarioMarkerData marker, List<Integer> removedPlatformDoorMarkerIds) {
        if (marker.markerType() == MarkerType.PLATFORM) {
            boolean updated = ScenarioPlatformMarkerRegistry.get(player.serverLevel()).updateMarker(marker.platformMarker());
            if (updated) {
                ScenarioMapPushManager.markStaticDirty(player.serverLevel());
                for (PlatformDoorMarker removedMarker : ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).removeInvalidMarkers(player.serverLevel())) {
                    removedPlatformDoorMarkerIds.add(removedMarker.markerId());
                }
            }

            return updated;
        }

        if (marker.markerType() == MarkerType.PLATFORM_DOOR) {
            return ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).updateMarker(marker.platformDoorMarker());
        }

        if (marker.markerType() == MarkerType.LINK) {
            boolean updated = ScenarioLinkMarkerRegistry.get(player.serverLevel()).updateMarker(marker.linkMarker());
            if (updated) {
                ScenarioLinkMarkerRegistry.refreshLinkedBlock(player.serverLevel(), marker.linkedBlockPos());
            }

            return updated;
        }

        if (marker.markerType() == MarkerType.SOUND) {
            ScenarioSoundMarkerRegistry.SoundMarker soundMarker = marker.soundMarker();
            return ScenarioSoundMarkerRegistry.isValidMarker(player.serverLevel(), soundMarker)
                    && ScenarioSoundMarkerRegistry.get(player.serverLevel()).updateMarker(soundMarker);
        }

        if (marker.markerType() == MarkerType.GANTRY) {
            return false;
        }

        return ScenarioSidingMarkerRegistry.get(player.serverLevel()).updateMarker(marker.sidingMarker());
    }

    private static boolean removeMarker(ServerPlayer player, MarkerType markerType, int markerId, List<Integer> removedPlatformDoorMarkerIds) {
        if (markerType == MarkerType.PLATFORM) {
            boolean removed = ScenarioPlatformMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
            if (removed) {
                ScenarioMapPushManager.markStaticDirty(player.serverLevel());
                for (PlatformDoorMarker removedMarker : ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).removeByPlatformMarkerId(markerId)) {
                    removedPlatformDoorMarkerIds.add(removedMarker.markerId());
                }
            }

            return removed;
        }

        if (markerType == MarkerType.PLATFORM_DOOR) {
            return ScenarioPlatformDoorMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
        }

        if (markerType == MarkerType.LINK) {
            ScenarioLinkMarkerRegistry.LinkMarker marker = ScenarioLinkMarkerRegistry.get(player.serverLevel()).marker(markerId);
            boolean removed = ScenarioLinkMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
            if (removed && marker != null) {
                ScenarioLinkMarkerRegistry.refreshLinkedBlock(player.serverLevel(), marker.linkedBlockPos());
            }

            return removed;
        }

        if (markerType == MarkerType.SOUND) {
            return ScenarioSoundMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
        }

        if (markerType == MarkerType.GANTRY) {
            return ScenarioGantryMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
        }

        return ScenarioSidingMarkerRegistry.get(player.serverLevel()).removeMarker(markerId);
    }

    private static void handleScenarioNetworkRequest(ScenarioNetworkRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> sendScenarioNetworkSync(player));
    }

    private static void handleScriptRequest(ScriptRequestPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScriptSync.sendAll(player));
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

    private static void handleSaveScenarioLine(SaveScenarioLinePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertLine(payload.line());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioLineDelete(ScenarioLineDeletePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeLine(payload.lineId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleSaveScenarioTrainRoute(SaveScenarioTrainRoutePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleRouteSave(
                player,
                payload.consistId(),
                payload.taskEntries(),
                payload.operationNumber()
        ));
    }

    private static void handleScenarioTrainSpawn(ScenarioTrainSpawnPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleSpawn(player, payload));
    }

    private static void handleScenarioTrainDriverToggle(ScenarioTrainDriverTogglePayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleToggle(player, payload.consistId(), payload.enabled()));
    }

    private static void handleScenarioTrainDriverLoop(ScenarioTrainDriverLoopPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleLoop(player, payload.consistId(), payload.loopRoute()));
    }

    private static void handleScenarioTrainDriverStart(ScenarioTrainDriverStartPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.handleStart(player, payload.consistId()));
    }

    private static void handleScenarioSelectTrain(ScenarioSelectTrainPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> ScenarioTrainDriverHandlers.syncSelectedTrain(player, payload.consistId()));
    }

    private static void handleRailwayPidsConfig(RailwayPidsConfigPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        context.enqueueWork(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
                blockEntity.setRailwayPidsConfig(payload.watchedPlatformIds(), payload.directionHeading());
            }
        });
    }

    private static void handleScenarioMarkerCreateClient(ScenarioMarkerCreatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ScenarioMarkerClient.addSyncedMarker(payload.marker());
            ScriptSync.addMarker(Minecraft.getInstance().level, payload.marker());
        });
    }

    private static void handleScenarioMarkersSyncClient(ScenarioMarkersSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ScenarioMarkerClient.applySyncedMarkers(payload.markers());
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyMarkers(Minecraft.getInstance().level, payload.markers());
            }
        });
    }

    private static void handleScenarioMarkerUpdateClient(ScenarioMarkerUpdatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ScenarioMarkerClient.updateSyncedMarker(payload.marker());
            ScriptSync.updateMarker(Minecraft.getInstance().level, payload.marker());
        });
    }

    private static void handleScenarioMarkerDeleteClient(ScenarioMarkerDeletePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ScenarioMarkerClient.removeSyncedMarker(payload.markerType(), payload.markerId());
            ScriptSync.removeMarker(Minecraft.getInstance().level, payload.markerType(), payload.markerId());
        });
    }

    private static void handleScenarioNetworkSyncClient(ScenarioNetworkSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().level == null) {
                return;
            }

            ScenarioNetworkRegistry.get(Minecraft.getInstance().level).setData(payload.stations(), payload.routes(), payload.lines());
        });
    }

    private static void handleRailSegmentsSyncClient(RailSegmentsSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RailWorldRenderer.applySnapshot(payload));
    }

    private static void handleScenarioMapDataClient(ScenarioMapDataPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorMapRenderer.applyNetworkData(payload));
    }

    private static void handleScenarioMapDynamicClient(ScenarioMapDynamicPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorMapRenderer.applyDynamicData(payload));
    }

    private static void handleScenarioSelectedTrainSyncClient(ScenarioSelectedTrainSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorClient.applySelectedTrain(payload.consistId(), payload.taskEntries(), payload.driverEnabled(), payload.loopRoute(), payload.operationNumber()));
    }

    private static void handleScenarioTrainSpawnResultClient(ScenarioTrainSpawnResultPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioTrainConsistScreen.applySpawnResult(payload));
    }

    private static void handleScenarioEditorHudClient(ScenarioEditorHudPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioEditorHud.apply(payload));
    }

    private static void handleScenarioRejoinClient(ScenarioRejoinPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioRejoinClient.rejoin(payload));
    }

    private static void handleScenarioCompleteClient(ScenarioCompletePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ScenarioCompleteClient.show(payload));
    }

    private static void handleScriptTrainSyncClient(ScriptTrainSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyTrain(Minecraft.getInstance().level, payload);
                ScriptTrainData.applyScriptVars(payload.scriptVarsByTrain());
                TrainPartInteractionClient.applyInteractables(payload.interactionsByModelId());
            }
        });
    }

    private static void handleTrainSnapshotSyncClient(TrainSnapshotSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().level != null) {
                TrainSnapshotRegistry.get(Minecraft.getInstance().level).setClientTrains(payload.trains());
            }
        });
    }

    private static void handleScriptTrackSyncClient(ScriptTrackSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyTrack(Minecraft.getInstance().level, payload);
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
            PacketDistributor.sendToPlayer(target, payload);
        }
    }

    private static void sendScenarioNetworkSync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, ScenarioNetworkSyncPayload.build(player.serverLevel()));
    }

    private static void broadcastScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkSyncPayload payload = ScenarioNetworkSyncPayload.build(player.serverLevel());
        for (ServerPlayer target : player.serverLevel().players()) {
            PacketDistributor.sendToPlayer(target, payload);
        }
    }
}
