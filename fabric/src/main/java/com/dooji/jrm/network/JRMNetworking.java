package com.dooji.jrm.network;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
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
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
import com.dooji.jrm.train.script.TrainScriptEvent;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class JRMNetworking {
    private JRMNetworking() {
    }

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playC2S().register(TrainThrottlePayload.TYPE, TrainThrottlePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainHornPayload.TYPE, TrainHornPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainReverserPayload.TYPE, TrainReverserPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainDoorPayload.TYPE, TrainDoorPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainPantographPayload.TYPE, TrainPantographPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SpeedLimitSignPayload.TYPE, SpeedLimitSignPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SpeedSignOverlayPayload.TYPE, SpeedSignOverlayPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(StationSignOverlayPayload.TYPE, StationSignOverlayPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(RailwaySignOverlayPayload.TYPE, RailwaySignOverlayPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainAtsAckPayload.TYPE, TrainAtsAckPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainInteriorLightsPayload.TYPE, TrainInteriorLightsPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainHeadTailLightsPayload.TYPE, TrainHeadTailLightsPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainTakeLeadPayload.TYPE, TrainTakeLeadPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainPartInteractPayload.TYPE, TrainPartInteractPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainWalkingEnterPayload.TYPE, TrainWalkingEnterPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainWalkingInputPayload.TYPE, TrainWalkingInputPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TrainHornClientPayload.TYPE, TrainHornClientPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TrainWalkingSyncPayload.TYPE, TrainWalkingSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(SelectionHintPayload.TYPE, SelectionHintPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(CompatibleModulesSyncPayload.TYPE, CompatibleModulesSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ApplyModelOptionPayload.TYPE, ApplyModelOptionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(RailSegmentsSubscriptionPayload.TYPE, RailSegmentsSubscriptionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMarkersRequestPayload.TYPE, ScenarioMarkersRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMarkerCreatePayload.TYPE, ScenarioMarkerCreatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMarkerUpdatePayload.TYPE, ScenarioMarkerUpdatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMarkerDeletePayload.TYPE, ScenarioMarkerDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioGantryConnectionPayload.TYPE, ScenarioGantryConnectionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioNetworkRequestPayload.TYPE, ScenarioNetworkRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScriptRequestPayload.TYPE, ScriptRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMapRequestPayload.TYPE, ScenarioMapRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioMapSubscriptionPayload.TYPE, ScenarioMapSubscriptionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioStationPayload.TYPE, SaveScenarioStationPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioStationDeletePayload.TYPE, ScenarioStationDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioRoutePayload.TYPE, SaveScenarioRoutePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioRouteDeletePayload.TYPE, ScenarioRouteDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioLinePayload.TYPE, SaveScenarioLinePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioLineDeletePayload.TYPE, ScenarioLineDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioTrainRoutePayload.TYPE, SaveScenarioTrainRoutePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainSpawnPayload.TYPE, ScenarioTrainSpawnPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainDriverTogglePayload.TYPE, ScenarioTrainDriverTogglePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainDriverLoopPayload.TYPE, ScenarioTrainDriverLoopPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainDriverStartPayload.TYPE, ScenarioTrainDriverStartPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioSelectTrainPayload.TYPE, ScenarioSelectTrainPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(RailwayPidsConfigPayload.TYPE, RailwayPidsConfigPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(RailwayPidsOverlayPayload.TYPE, RailwayPidsOverlayPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMarkerCreatePayload.TYPE, ScenarioMarkerCreatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMarkersSyncPayload.TYPE, ScenarioMarkersSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMarkerUpdatePayload.TYPE, ScenarioMarkerUpdatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMarkerDeletePayload.TYPE, ScenarioMarkerDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioNetworkSyncPayload.TYPE, ScenarioNetworkSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScriptTrainSyncPayload.TYPE, ScriptTrainSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TrainSnapshotSyncPayload.TYPE, TrainSnapshotSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScriptTrackSyncPayload.TYPE, ScriptTrackSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMapDataPayload.TYPE, ScenarioMapDataPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioMapDynamicPayload.TYPE, ScenarioMapDynamicPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioSelectedTrainSyncPayload.TYPE, ScenarioSelectedTrainSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioTrainSpawnResultPayload.TYPE, ScenarioTrainSpawnResultPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioEditorHudPayload.TYPE, ScenarioEditorHudPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioRejoinPayload.TYPE, ScenarioRejoinPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioCompletePayload.TYPE, ScenarioCompletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(RailSegmentsSyncPayload.TYPE, RailSegmentsSyncPayload.STREAM_CODEC);
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(TrainThrottlePayload.TYPE, JRMNetworking::handleThrottle);
        ServerPlayNetworking.registerGlobalReceiver(TrainHornPayload.TYPE, JRMNetworking::handleHorn);
        ServerPlayNetworking.registerGlobalReceiver(TrainReverserPayload.TYPE, JRMNetworking::handleReverser);
        ServerPlayNetworking.registerGlobalReceiver(TrainDoorPayload.TYPE, JRMNetworking::handleDoor);
        ServerPlayNetworking.registerGlobalReceiver(TrainAtsAckPayload.TYPE, JRMNetworking::handleAtsAck);
        ServerPlayNetworking.registerGlobalReceiver(TrainInteriorLightsPayload.TYPE, JRMNetworking::handleInteriorLights);
        ServerPlayNetworking.registerGlobalReceiver(TrainHeadTailLightsPayload.TYPE, JRMNetworking::handleHeadTailLights);
        ServerPlayNetworking.registerGlobalReceiver(TrainPantographPayload.TYPE, JRMNetworking::handlePantograph);
        ServerPlayNetworking.registerGlobalReceiver(TrainTakeLeadPayload.TYPE, JRMNetworking::handleTakeLead);
        ServerPlayNetworking.registerGlobalReceiver(TrainPartInteractPayload.TYPE, JRMNetworking::handleTrainPartInteract);
        ServerPlayNetworking.registerGlobalReceiver(TrainWalkingEnterPayload.TYPE, JRMNetworking::handleTrainWalkingEnter);
        ServerPlayNetworking.registerGlobalReceiver(TrainWalkingInputPayload.TYPE, JRMNetworking::handleTrainWalkingInput);
        ServerPlayNetworking.registerGlobalReceiver(SpeedLimitSignPayload.TYPE, JRMNetworking::handleSpeedLimit);
        ServerPlayNetworking.registerGlobalReceiver(SpeedSignOverlayPayload.TYPE, JRMNetworking::handleSpeedSignOverlay);
        ServerPlayNetworking.registerGlobalReceiver(StationSignOverlayPayload.TYPE, JRMNetworking::handleStationSignOverlay);
        ServerPlayNetworking.registerGlobalReceiver(RailwaySignOverlayPayload.TYPE, JRMNetworking::handleRailwaySignOverlay);
        ServerPlayNetworking.registerGlobalReceiver(OpenModelPickerScreenPayload.TYPE, JRMNetworking::handleOpenModelPickerRequest);
        ServerPlayNetworking.registerGlobalReceiver(ApplyModelOptionPayload.TYPE, JRMNetworking::handleApplyModel);
        ServerPlayNetworking.registerGlobalReceiver(RailSegmentsSubscriptionPayload.TYPE, JRMNetworking::handleRailSegmentsSubscription);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMarkersRequestPayload.TYPE, JRMNetworking::handleScenarioMarkersRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMarkerCreatePayload.TYPE, JRMNetworking::handleScenarioMarkerCreate);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMarkerUpdatePayload.TYPE, JRMNetworking::handleScenarioMarkerUpdate);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMarkerDeletePayload.TYPE, JRMNetworking::handleScenarioMarkerDelete);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioGantryConnectionPayload.TYPE, JRMNetworking::handleScenarioGantryConnection);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioNetworkRequestPayload.TYPE, JRMNetworking::handleScenarioNetworkRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScriptRequestPayload.TYPE, JRMNetworking::handleScriptRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMapRequestPayload.TYPE, JRMNetworking::handleScenarioMapRequest);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioMapSubscriptionPayload.TYPE, JRMNetworking::handleScenarioMapSubscription);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioStationPayload.TYPE, JRMNetworking::handleSaveScenarioStation);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioStationDeletePayload.TYPE, JRMNetworking::handleScenarioStationDelete);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioRoutePayload.TYPE, JRMNetworking::handleSaveScenarioRoute);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioRouteDeletePayload.TYPE, JRMNetworking::handleScenarioRouteDelete);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioLinePayload.TYPE, JRMNetworking::handleSaveScenarioLine);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioLineDeletePayload.TYPE, JRMNetworking::handleScenarioLineDelete);
        ServerPlayNetworking.registerGlobalReceiver(SaveScenarioTrainRoutePayload.TYPE, JRMNetworking::handleSaveScenarioTrainRoute);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainSpawnPayload.TYPE, JRMNetworking::handleScenarioTrainSpawn);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainDriverTogglePayload.TYPE, JRMNetworking::handleScenarioTrainDriverToggle);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainDriverLoopPayload.TYPE, JRMNetworking::handleScenarioTrainDriverLoop);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioTrainDriverStartPayload.TYPE, JRMNetworking::handleScenarioTrainDriverStart);
        ServerPlayNetworking.registerGlobalReceiver(ScenarioSelectTrainPayload.TYPE, JRMNetworking::handleScenarioSelectTrain);
        ServerPlayNetworking.registerGlobalReceiver(RailwayPidsConfigPayload.TYPE, JRMNetworking::handleRailwayPidsConfig);
        ServerPlayNetworking.registerGlobalReceiver(RailwayPidsOverlayPayload.TYPE, JRMNetworking::handleRailwayPidsOverlay);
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
        context.server().execute(() -> TrainControlHandlers.applyDoor(player, payload.door(), payload.entireSide()));
    }

    private static void handleAtsAck(TrainAtsAckPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.acknowledgeAts(player));
    }

    private static void handleInteriorLights(TrainInteriorLightsPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.toggleInteriorLights(player));
    }

    private static void handleHeadTailLights(TrainHeadTailLightsPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.toggleHeadTailLights(player));
    }

    private static void handlePantograph(TrainPantographPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.togglePantograph(player));
    }

    private static void handleTakeLead(TrainTakeLeadPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.takeLead(player));
    }

    private static void handleTrainPartInteract(TrainPartInteractPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (entity instanceof TrainEntity train && Math.sqrt(player.distanceToSqr(train)) <= 100.0) {
                ServerTrainScriptRegistry.interact(player, train, payload.part(), new TrainScriptEvent(payload.action(), payload.hitX(), payload.hitY(), payload.hitZ(), payload.delta()));
            }
        });
    }

    private static void handleTrainWalkingEnter(TrainWalkingEnterPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (!(entity instanceof TrainEntity train)
                    || !train.walking().enterPlayer(player, new Vec3(payload.localX(), payload.localY(), payload.localZ()), payload.strafe(), payload.forward())) {
                ServerPlayNetworking.send(player, TrainWalkingSyncPayload.clear(player.getId()));
            }
        });
    }

    private static void handleTrainWalkingInput(TrainWalkingInputPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            Entity entity = player.level().getEntity(payload.trainEntityId());
            if (entity instanceof TrainEntity train) {
                train.walking().queueInput(player, payload.localX(), payload.localZ(), payload.shiftKeyDown());
            }
        });
    }

    private static void handleSpeedLimit(SpeedLimitSignPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> TrainControlHandlers.applySpeedLimit(player, payload.blockPos(), payload.speedLimit()));
    }

    private static void handleSpeedSignOverlay(SpeedSignOverlayPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof AbstractSpeedLimitSignBlockEntity blockEntity) {
                blockEntity.setOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleStationSignOverlay(StationSignOverlayPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isStationSign()) {
                blockEntity.setStationSignOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleRailwaySignOverlay(RailwaySignOverlayPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwaySign()) {
                blockEntity.setRailwaySignOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleRailwayPidsOverlay(RailwayPidsOverlayPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> {
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
                blockEntity.setRailwayPidsOverlayId(payload.overlayId());
            }
        });
    }

    private static void handleOpenModelPickerRequest(OpenModelPickerScreenPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!player.hasPermissions(4)) {
                return;
            }

            boolean validTarget = switch (payload.targetType()) {
                case PIDS -> RailwayPidsBlock.modelPickerTarget(player, payload.blockPos()) != null;
                case TRACKSIDE -> WrenchItem.tracksideModelPickerTarget(player, payload.blockPos()) != null;
                default -> true;
            };
            if (validTarget) {
                ServerPlayNetworking.send(player, payload);
            }
        });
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

    private static void handleRailSegmentsSubscription(RailSegmentsSubscriptionPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> RailSegmentsPushManager.updateSubscription(context.player(), payload));
    }

    private static void handleScenarioMarkersRequest(ScenarioMarkersRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ServerPlayNetworking.send(player, new ScenarioMarkersSyncPayload(allMarkers(player.serverLevel())));
        });
    }

    private static void handleScenarioMarkerCreate(ScenarioMarkerCreatePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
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
                    ServerPlayNetworking.send(target, new ScenarioMarkerUpdatePayload(createdMarker));
                } else {
                    ServerPlayNetworking.send(target, new ScenarioMarkerCreatePayload(createdMarker));
                }
            }
        });
    }

    private static void handleScenarioMarkerUpdate(ScenarioMarkerUpdatePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            List<Integer> removedPlatformDoorMarkerIds = new ArrayList<>();
            if (!updateMarker(player, payload.marker(), removedPlatformDoorMarkerIds)) {
                return;
            }

            for (ServerPlayer target : player.serverLevel().players()) {
                ServerPlayNetworking.send(target, payload);
                for (int removedMarkerId : removedPlatformDoorMarkerIds) {
                    ServerPlayNetworking.send(target, new ScenarioMarkerDeletePayload(MarkerType.PLATFORM_DOOR, removedMarkerId));
                }
            }
        });
    }

    private static void handleScenarioMarkerDelete(ScenarioMarkerDeletePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            List<Integer> removedPlatformDoorMarkerIds = new ArrayList<>();
            if (!removeMarker(player, payload.markerType(), payload.markerId(), removedPlatformDoorMarkerIds)) {
                return;
            }

            for (ServerPlayer target : player.serverLevel().players()) {
                ServerPlayNetworking.send(target, payload);
                for (int removedMarkerId : removedPlatformDoorMarkerIds) {
                    ServerPlayNetworking.send(target, new ScenarioMarkerDeletePayload(MarkerType.PLATFORM_DOOR, removedMarkerId));
                }
            }
        });
    }

    private static void handleScenarioGantryConnection(ScenarioGantryConnectionPayload payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        context.server().execute(() -> ScenarioGantryHandlers.toggleConnection(player, payload.markerId(), payload.selection(), payload.trackIndex(), payload.otherTrackIndex()));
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

    private static void handleScenarioNetworkRequest(ScenarioNetworkRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> sendScenarioNetworkSync(context.player()));
    }

    private static void handleScriptRequest(ScriptRequestPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScriptSync.sendAll(context.player()));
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

    private static void handleSaveScenarioLine(SaveScenarioLinePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            ScenarioNetworkRegistry.get(player.serverLevel()).upsertLine(payload.line());
            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleScenarioLineDelete(ScenarioLineDeletePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!ScenarioNetworkRegistry.get(player.serverLevel()).removeLine(payload.lineId())) {
                return;
            }

            broadcastScenarioNetworkSync(player);
        });
    }

    private static void handleSaveScenarioTrainRoute(SaveScenarioTrainRoutePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleRouteSave(
                context.player(),
                payload.consistId(),
                payload.taskEntries(),
                payload.operationNumber()
        ));
    }

    private static void handleScenarioTrainSpawn(ScenarioTrainSpawnPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleSpawn(context.player(), payload));
    }

    private static void handleScenarioTrainDriverToggle(ScenarioTrainDriverTogglePayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleToggle(context.player(), payload.consistId(), payload.enabled()));
    }

    private static void handleScenarioTrainDriverLoop(ScenarioTrainDriverLoopPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleLoop(context.player(), payload.consistId(), payload.loopRoute()));
    }

    private static void handleScenarioTrainDriverStart(ScenarioTrainDriverStartPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.handleStart(context.player(), payload.consistId()));
    }

    private static void handleScenarioSelectTrain(ScenarioSelectTrainPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> ScenarioTrainDriverHandlers.syncSelectedTrain(context.player(), payload.consistId()));
    }

    private static void handleRailwayPidsConfig(RailwayPidsConfigPayload payload, ServerPlayNetworking.Context context) {
        context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (player.blockPosition().distSqr(payload.blockPos()) > 64.0) {
                return;
            }

            if (player.level().getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
                blockEntity.setRailwayPidsConfig(payload.watchedPlatformIds(), payload.directionHeading());
            }
        });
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
        ClientPlayNetworking.send(payload);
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
        ServerPlayNetworking.send(player, ScenarioNetworkSyncPayload.build(player.serverLevel()));
    }

    private static void broadcastScenarioNetworkSync(ServerPlayer player) {
        ScenarioNetworkSyncPayload payload = ScenarioNetworkSyncPayload.build(player.serverLevel());
        for (ServerPlayer target : player.serverLevel().players()) {
            ServerPlayNetworking.send(target, payload);
        }
    }
}
