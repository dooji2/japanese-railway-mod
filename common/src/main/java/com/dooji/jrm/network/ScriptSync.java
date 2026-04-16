package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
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
        if (player == null) {
            return;
        }

        ScenarioNetworkRegistry networkRegistry = ScenarioNetworkRegistry.get(player.serverLevel());
        Services.PLATFORM.sendToPlayer(player, new ScenarioNetworkSyncPayload(networkRegistry.stations(), networkRegistry.routes()));
        Services.PLATFORM.sendToPlayer(player, new ScenarioMarkersSyncPayload(allMarkers(player.serverLevel())));
        Services.PLATFORM.sendToPlayer(player, ScriptTrainSyncPayload.build(player.serverLevel()));
        Services.PLATFORM.sendToPlayer(player, ScriptTrackSyncPayload.build(player.serverLevel()));
    }

    public static void broadcastTrain(ServerLevel level) {
        if (level == null) {
            return;
        }

        ScriptTrainSyncPayload payload = ScriptTrainSyncPayload.build(level);
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    public static void broadcastTrack(ServerLevel level) {
        if (level == null) {
            return;
        }

        ScriptTrackSyncPayload payload = ScriptTrackSyncPayload.build(level);
        for (ServerPlayer player : level.players()) {
            Services.PLATFORM.sendToPlayer(player, payload);
        }
    }

    public static void applyMarkers(Level level, List<ScenarioMarkerData> markers) {
        if (level == null) {
            return;
        }

        List<ScenarioPlatformMarkerRegistry.PlatformMarker> platformMarkers = new ArrayList<>();
        List<ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker> platformDoorMarkers = new ArrayList<>();
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() == MarkerType.PLATFORM) {
                platformMarkers.add(marker.platformMarker());
            } else if (marker.markerType() == MarkerType.PLATFORM_DOOR) {
                platformDoorMarkers.add(marker.platformDoorMarker());
            }
        }

        ScenarioPlatformMarkerRegistry.get(level).setMarkers(platformMarkers);
        ScenarioPlatformDoorMarkerRegistry.get(level).setMarkers(platformDoorMarkers);
    }

    public static void addMarker(Level level, ScenarioMarkerData marker) {
        if (level == null) {
            return;
        }

        if (marker.markerType() == MarkerType.PLATFORM) {
            ScenarioPlatformMarkerRegistry.get(level).addMarker(marker.platformMarker());
            return;
        }

        if (marker.markerType() == MarkerType.PLATFORM_DOOR) {
            ScenarioPlatformDoorMarkerRegistry.get(level).addAndReturn(marker.platformDoorMarker());
        }
    }

    public static void updateMarker(Level level, ScenarioMarkerData marker) {
        if (level == null) {
            return;
        }

        if (marker.markerType() == MarkerType.PLATFORM) {
            ScenarioPlatformMarkerRegistry.get(level).updateMarker(marker.platformMarker());
            return;
        }

        if (marker.markerType() == MarkerType.PLATFORM_DOOR) {
            ScenarioPlatformDoorMarkerRegistry.get(level).updateMarker(marker.platformDoorMarker());
        }
    }

    public static void removeMarker(Level level, MarkerType markerType, int markerId) {
        if (level == null) {
            return;
        }

        if (markerType == MarkerType.PLATFORM) {
            ScenarioPlatformMarkerRegistry.get(level).removeMarker(markerId);
            return;
        }

        if (markerType == MarkerType.PLATFORM_DOOR) {
            ScenarioPlatformDoorMarkerRegistry.get(level).removeMarker(markerId);
        }
    }

    public static void applyTrain(Level level, ScriptTrainSyncPayload payload) {
        if (level == null) {
            return;
        }

        Map<UUID, List<UUID>> routesByConsist = new HashMap<>();
        for (ScriptTrainSyncPayload.RouteState routeState : payload.routesByConsist()) {
            routesByConsist.put(routeState.consistId(), routeState.routeIds());
        }
        ScenarioTrainRouteRegistry.get(level).setRoutes(routesByConsist);

        Map<UUID, ScenarioTrainDriverRegistry.DriverState> driverStatesByConsist = new HashMap<>();
        for (ScriptTrainSyncPayload.DriverState driverState : payload.driverStatesByConsist()) {
            driverStatesByConsist.put(driverState.consistId(), driverState.toRegistryState());
        }

        ScenarioTrainDriverRegistry.get(level).setStates(driverStatesByConsist);
    }

    public static void applyTrack(Level level, ScriptTrackSyncPayload payload) {
        if (level == null) {
            return;
        }

        RailSignalRegistry.get(level).setMarkerStates(payload.signalMarkers());
        RailSegmentRegistry.get(level).setMarkerStates(payload.speedLimitMarkers());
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

        return markers;
    }
}
