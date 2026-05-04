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

        List<ScenarioTrainRouteRegistry.TaskEntry> taskEntries = ScenarioTrainRouteRegistry.get(level).taskEntries(consistId);
        if (taskEntries.isEmpty()) {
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
        for (int taskEntryIndex = 0; taskEntryIndex < taskEntries.size(); taskEntryIndex++) {
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = taskEntries.get(taskEntryIndex);
            if (taskEntry == null || taskEntry.type() != ScenarioTrainRouteRegistry.TaskType.ROUTE || taskEntry.routeId() == null) {
                continue;
            }

            UUID routeId = taskEntry.routeId();
            ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(routeId);
            if (routeDefinition == null) {
                continue;
            }

            boolean scheduledStart = true;
            for (Integer platformMarkerId : routeDefinition.platformMarkerIds()) {
                PlatformMarker platformMarker = markersById.get(platformMarkerId);
                if (platformMarker == null) {
                    continue;
                }

                assignedStops.add(new AssignedStop(routeDefinition.routeId(), routeDefinition.displayName(), platformMarker, taskEntryIndex, scheduledStart, taskEntry.scheduledMinutes()));
                scheduledStart = false;
            }
        }

        return List.copyOf(assignedStops);
    }

    record AssignedStop(UUID routeId, String routeDisplayName, PlatformMarker platformMarker, int taskEntryIndex, boolean scheduledStart, int scheduledMinutes) {
        int platformMarkerId() {
            return platformMarker.markerId();
        }
    }
}
