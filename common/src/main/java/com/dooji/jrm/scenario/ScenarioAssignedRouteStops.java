package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;

import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ScenarioAssignedRouteStops {
    private ScenarioAssignedRouteStops() {
    }

    static List<AssignedStop> resolve(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return List.of();
        }

        List<UUID> routeIds = ScenarioTrainRouteRegistry.get(level).route(consistId);
        if (routeIds.isEmpty()) {
            return List.of();
        }

        Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById = new HashMap<>();
        for (ScenarioNetworkRegistry.RouteDefinition routeDefinition : ScenarioNetworkRegistry.get(level).routes()) {
            routesById.put(routeDefinition.routeId(), routeDefinition);
        }

        Map<Integer, PlatformMarker> markersById = new HashMap<>();
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            markersById.put(platformMarker.markerId(), platformMarker);
        }

        List<AssignedStop> assignedStops = new ArrayList<>();
        for (UUID routeId : routeIds) {
            ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(routeId);
            if (routeDefinition == null) {
                continue;
            }

            for (Integer platformMarkerId : routeDefinition.platformMarkerIds()) {
                PlatformMarker platformMarker = markersById.get(platformMarkerId);
                if (platformMarker == null) {
                    continue;
                }

                assignedStops.add(new AssignedStop(routeDefinition.routeId(), routeDefinition.displayName(), platformMarker));
            }
        }

        return List.copyOf(assignedStops);
    }

    record AssignedStop(UUID routeId, String routeDisplayName, PlatformMarker platformMarker) {
        int platformMarkerId() {
            return platformMarker.markerId();
        }
    }
}
