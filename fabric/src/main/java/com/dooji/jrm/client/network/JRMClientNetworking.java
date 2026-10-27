package com.dooji.jrm.client.network;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
import com.dooji.jrm.client.gui.ModelPickerScreen;
import com.dooji.jrm.client.hud.ScenarioEditorHud;
import com.dooji.jrm.client.hud.SelectionHintHud;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.client.scenario.ScenarioCompleteClient;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioRejoinClient;
import com.dooji.jrm.client.scenario.render.ScenarioEditorMapRenderer;
import com.dooji.jrm.client.scenario.render.ScenarioTrainConsistScreen;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import com.dooji.jrm.client.render.RailWorldRenderer;
import com.dooji.jrm.client.script.ScriptTrainData;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.network.RailSegmentsSyncPayload;
import com.dooji.jrm.network.ScenarioMapDataPayload;
import com.dooji.jrm.network.ScenarioMapDynamicPayload;
import com.dooji.jrm.network.ScenarioCompletePayload;
import com.dooji.jrm.network.ScenarioEditorHudPayload;
import com.dooji.jrm.network.ScenarioRejoinPayload;
import com.dooji.jrm.network.ScenarioMarkerDeletePayload;
import com.dooji.jrm.network.ScenarioMarkerUpdatePayload;
import com.dooji.jrm.network.ScenarioMarkerCreatePayload;
import com.dooji.jrm.network.ScenarioMarkersSyncPayload;
import com.dooji.jrm.network.ScenarioNetworkSyncPayload;
import com.dooji.jrm.network.SelectionHintPayload;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.network.ScriptTrackSyncPayload;
import com.dooji.jrm.network.ScriptTrainSyncPayload;
import com.dooji.jrm.network.ScenarioSelectedTrainSyncPayload;
import com.dooji.jrm.network.ScenarioTrainSpawnResultPayload;
import com.dooji.jrm.network.TrainSnapshotSyncPayload;
import com.dooji.jrm.network.TrainHornClientPayload;
import com.dooji.jrm.network.TrainWalkingSyncPayload;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public final class JRMClientNetworking {
    private JRMClientNetworking() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OpenModelPickerScreenPayload.TYPE, (payload, context) -> context.client().execute(() -> Minecraft.getInstance().setScreen(new ModelPickerScreen(payload))));
        ClientPlayNetworking.registerGlobalReceiver(TrainHornClientPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (context.player() != null) {
                        TrainSoundManager.playHorn(context.player().level(), payload.trainId());
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(TrainWalkingSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> TrainWalkingManager.updateClientStateFromPacket(payload, context.player())));
        ClientPlayNetworking.registerGlobalReceiver(SelectionHintPayload.TYPE, (payload, context) -> context.client().execute(() -> SelectionHintHud.apply(payload)));
        ClientPlayNetworking.registerGlobalReceiver(CompatibleModulesSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> CompatibleModulesSyncPayload.applyClient(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMarkerCreatePayload.TYPE, (payload, context) -> context.client().execute(() -> {
            ScenarioMarkerClient.addSyncedMarker(payload.marker());
            ScriptSync.addMarker(Minecraft.getInstance().level, payload.marker());
        }));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMarkersSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            ScenarioMarkerClient.applySyncedMarkers(payload.markers());
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyMarkers(Minecraft.getInstance().level, payload.markers());
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMarkerUpdatePayload.TYPE, (payload, context) -> context.client().execute(() -> {
            ScenarioMarkerClient.updateSyncedMarker(payload.marker());
            ScriptSync.updateMarker(Minecraft.getInstance().level, payload.marker());
        }));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMarkerDeletePayload.TYPE, (payload, context) -> context.client().execute(() -> {
            ScenarioMarkerClient.removeSyncedMarker(payload.markerType(), payload.markerId());
            ScriptSync.removeMarker(Minecraft.getInstance().level, payload.markerType(), payload.markerId());
        }));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioNetworkSyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (Minecraft.getInstance().level == null) {
                        return;
                    }

                    ScenarioNetworkRegistry.get(Minecraft.getInstance().level).setData(payload.stations(), payload.routes());
                }));
        ClientPlayNetworking.registerGlobalReceiver(RailSegmentsSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> RailWorldRenderer.applySnapshot(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMapDataPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioEditorMapRenderer.applyNetworkData(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioMapDynamicPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioEditorMapRenderer.applyDynamicData(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioSelectedTrainSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioEditorClient.applySelectedTrain(payload.consistId(), payload.taskEntries(), payload.driverEnabled(), payload.loopRoute(), payload.serviceType(), payload.serviceName(), payload.serviceBackgroundColor(), payload.serviceTextColor())));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioTrainSpawnResultPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioTrainConsistScreen.applySpawnResult(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioEditorHudPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioEditorHud.apply(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioRejoinPayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioRejoinClient.rejoin(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenarioCompletePayload.TYPE, (payload, context) -> context.client().execute(() -> ScenarioCompleteClient.show(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScriptTrainSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyTrain(Minecraft.getInstance().level, payload);
                ScriptTrainData.applyScriptVars(payload.scriptVarsByTrain());
                TrainPartInteractionClient.applyInteractables(payload.interactionsByModelId());
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(TrainSnapshotSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (Minecraft.getInstance().level != null) {
                TrainSnapshotRegistry.get(Minecraft.getInstance().level).setClientTrains(payload.trains());
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(ScriptTrackSyncPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (Minecraft.getInstance().level != null) {
                ScriptSync.applyTrack(Minecraft.getInstance().level, payload);
            }
        }));
    }
}
