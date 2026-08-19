package com.dooji.jrm.network;

import com.dooji.jrm.api.CompatibleModulesSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSoundMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScriptSync {
    private ScriptSync() {
    }

    public static void sendAll(ServerPlayer player) {
        Services.PLATFORM.sendToPlayer(player, CompatibleModulesSyncPayload.buildServer());
        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        Services.PLATFORM.sendToPlayer(player, new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes()));
        Services.PLATFORM.sendToPlayer(player, new ScenarioMarkersSyncPayload(allMarkers(player.serverLevel())));
        Services.PLATFORM.sendToPlayer(player, ScriptTrainSyncPayload.build(player.serverLevel()));
        Services.PLATFORM.sendToPlayer(player, ScriptTrackSyncPayload.build(player.serverLevel()));
        TrainSnapshotSync.send(player);
    }

    public static void broadcastTrain(ServerLevel level) {
        ScriptTrainSyncPayload payload = ScriptTrainSyncPayload.build(level);
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    public static void broadcastTrack(ServerLevel level) {
        ScriptTrackSyncPayload payload = ScriptTrackSyncPayload.build(level);
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    public static void applyMarkers(Level level, List<ScenarioMarkerData> markers) {
        List<ScenarioPlatformMarkerRegistry.PlatformMarker> platformMarkers = new ArrayList<>();
        List<ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker> platformDoorMarkers = new ArrayList<>();
        List<ScenarioSidingMarkerRegistry.SidingMarker> sidingMarkers = new ArrayList<>();
        List<ScenarioLinkMarkerRegistry.LinkMarker> linkMarkers = new ArrayList<>();
        List<ScenarioSoundMarkerRegistry.SoundMarker> soundMarkers = new ArrayList<>();
        List<ScenarioGantryMarkerRegistry.GantryMarker> gantryMarkers = new ArrayList<>();
        for (ScenarioMarkerData marker : markers) {
            switch (marker.markerType()) {
                case PLATFORM -> platformMarkers.add(marker.platformMarker());
                case PLATFORM_DOOR -> platformDoorMarkers.add(marker.platformDoorMarker());
                case SIDING -> sidingMarkers.add(marker.sidingMarker());
                case LINK -> linkMarkers.add(marker.linkMarker());
                case SOUND -> soundMarkers.add(marker.soundMarker());
                case GANTRY -> gantryMarkers.add(marker.gantryMarker());
            }
        }

        ScenarioPlatformMarkerRegistry.get(level).setMarkers(platformMarkers);
        ScenarioPlatformDoorMarkerRegistry.get(level).setMarkers(platformDoorMarkers);
        ScenarioSidingMarkerRegistry.get(level).setMarkers(sidingMarkers);
        ScenarioLinkMarkerRegistry.get(level).setMarkers(linkMarkers);
        ScenarioSoundMarkerRegistry.get(level).setMarkers(soundMarkers);
        ScenarioGantryMarkerRegistry.get(level).setMarkers(gantryMarkers);
    }

    public static void addMarker(Level level, ScenarioMarkerData marker) {
        if (level == null) {
            return;
        }

        switch (marker.markerType()) {
            case PLATFORM -> ScenarioPlatformMarkerRegistry.get(level).addMarker(marker.platformMarker());
            case PLATFORM_DOOR -> ScenarioPlatformDoorMarkerRegistry.get(level).addAndReturn(marker.platformDoorMarker());
            case SIDING -> ScenarioSidingMarkerRegistry.get(level).addAndReturn(marker.sidingMarker());
            case LINK -> ScenarioLinkMarkerRegistry.get(level).addAndReturn(level, marker.linkMarker());
            case SOUND -> ScenarioSoundMarkerRegistry.get(level).addAndReturn(marker.soundMarker());
            case GANTRY -> ScenarioGantryMarkerRegistry.get(level).addAndReturn(marker.gantryMarker());
        }
    }

    public static void updateMarker(Level level, ScenarioMarkerData marker) {
        if (level == null) {
            return;
        }

        switch (marker.markerType()) {
            case PLATFORM -> ScenarioPlatformMarkerRegistry.get(level).updateMarker(marker.platformMarker());
            case PLATFORM_DOOR -> ScenarioPlatformDoorMarkerRegistry.get(level).updateMarker(marker.platformDoorMarker());
            case SIDING -> ScenarioSidingMarkerRegistry.get(level).updateMarker(marker.sidingMarker());
            case LINK -> ScenarioLinkMarkerRegistry.get(level).updateMarker(marker.linkMarker());
            case SOUND -> ScenarioSoundMarkerRegistry.get(level).updateMarker(marker.soundMarker());
            case GANTRY -> ScenarioGantryMarkerRegistry.get(level).updateMarker(marker.gantryMarker());
        }
    }

    public static void removeMarker(Level level, MarkerType markerType, int markerId) {
        if (level == null) {
            return;
        }

        switch (markerType) {
            case PLATFORM -> ScenarioPlatformMarkerRegistry.get(level).removeMarker(markerId);
            case PLATFORM_DOOR -> ScenarioPlatformDoorMarkerRegistry.get(level).removeMarker(markerId);
            case SIDING -> ScenarioSidingMarkerRegistry.get(level).removeMarker(markerId);
            case LINK -> ScenarioLinkMarkerRegistry.get(level).removeMarker(markerId);
            case SOUND -> ScenarioSoundMarkerRegistry.get(level).removeMarker(markerId);
            case GANTRY -> ScenarioGantryMarkerRegistry.get(level).removeMarker(markerId);
        }
    }

    public static void applyTrain(Level level, ScriptTrainSyncPayload payload) {
        Map<UUID, List<ScenarioTrainRouteRegistry.TaskEntry>> tasksByConsist = new HashMap<>();
        for (ScriptTrainSyncPayload.RouteState routeState : payload.routesByConsist()) {
            tasksByConsist.put(routeState.consistId(), routeState.taskEntries());
        }
        ScenarioTrainRouteRegistry.get(level).setTasks(tasksByConsist);

        Map<UUID, ScenarioTrainDriverRegistry.DriverState> driverStatesByConsist = new HashMap<>();
        for (ScriptTrainSyncPayload.DriverState driverState : payload.driverStatesByConsist()) {
            driverStatesByConsist.put(driverState.consistId(), driverState.toRegistryState());
        }

        ScenarioTrainDriverRegistry.get(level).setStates(driverStatesByConsist);
    }

    public static void applyTrack(Level level, ScriptTrackSyncPayload payload) {
        RailSignalRegistry.get(level).setMarkerStates(payload.signalMarkers());
        RailSegmentRegistry.get(level).setMarkerStates(payload.speedLimitMarkers());
        RailBeaconRegistry.get(level).setMarkerStates(payload.beaconMarkers());
        RailNetworkRegistry.get(level).setJunctionStates(payload.junctionStates());
    }

    private static List<ScenarioMarkerData> allMarkers(ServerLevel level) {
        List<ScenarioMarkerData> markers = new ArrayList<>();
        for (ScenarioPlatformMarkerRegistry.PlatformMarker marker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.platform(marker));
        }

        for (ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker marker : ScenarioPlatformDoorMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.platformDoor(marker));
        }

        for (ScenarioSidingMarkerRegistry.SidingMarker marker : ScenarioSidingMarkerRegistry.get(level).markers()) {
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
}
