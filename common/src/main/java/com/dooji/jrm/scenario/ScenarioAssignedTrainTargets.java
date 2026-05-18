package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ScenarioAssignedTrainTargets {
    private ScenarioAssignedTrainTargets() {
    }

    static List<AssignedTarget> resolve(ServerLevel level, UUID consistId) {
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

        Map<Integer, PlatformMarker> platformsById = new HashMap<>();
        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            platformsById.put(platformMarker.markerId(), platformMarker);
        }

        Map<Integer, SidingMarker> sidingsById = new HashMap<>();
        for (SidingMarker sidingMarker : ScenarioSidingMarkerRegistry.get(level).markers()) {
            sidingsById.put(sidingMarker.markerId(), sidingMarker);
        }

        List<AssignedTarget> assignedTargets = new ArrayList<>();
        for (int taskEntryIndex = 0; taskEntryIndex < taskEntries.size(); taskEntryIndex++) {
            ScenarioTrainRouteRegistry.TaskEntry taskEntry = taskEntries.get(taskEntryIndex);
            if (taskEntry == null) {
                continue;
            }

            switch (taskEntry.type()) {
                case ROUTE -> appendRouteTargets(assignedTargets, routesById, platformsById, taskEntryIndex, taskEntry);
                case GO_TO_DEPOT, RETURN_TO_DEPOT -> appendSidingTarget(assignedTargets, sidingsById, taskEntryIndex, taskEntry.sidingMarkerId());
            }
        }

        return List.copyOf(assignedTargets);
    }

    private static void appendRouteTargets(
            List<AssignedTarget> assignedTargets,
            Map<UUID, ScenarioNetworkRegistry.RouteDefinition> routesById,
            Map<Integer, PlatformMarker> platformsById,
            int taskEntryIndex,
            ScenarioTrainRouteRegistry.TaskEntry taskEntry
    ) {
        UUID routeId = taskEntry.routeId();
        if (routeId == null) {
            return;
        }

        ScenarioNetworkRegistry.RouteDefinition routeDefinition = routesById.get(routeId);
        if (routeDefinition == null) {
            return;
        }

        boolean firstRouteTarget = true;
        for (Integer platformMarkerId : routeDefinition.platformMarkerIds()) {
            PlatformMarker platformMarker = platformsById.get(platformMarkerId);
            if (platformMarker == null) {
                continue;
            }

            assignedTargets.add(AssignedTarget.platform(taskEntryIndex, firstRouteTarget, taskEntry.scheduledMinutes(), routeDefinition.routeId(), routeDefinition.displayName(), platformMarker));
            firstRouteTarget = false;
        }
    }

    private static void appendSidingTarget(List<AssignedTarget> assignedTargets, Map<Integer, SidingMarker> sidingsById, int taskEntryIndex, Integer sidingMarkerId) {
        if (sidingMarkerId == null) {
            return;
        }

        SidingMarker sidingMarker = sidingsById.get(sidingMarkerId);
        if (sidingMarker == null) {
            return;
        }

        assignedTargets.add(AssignedTarget.siding(taskEntryIndex, sidingMarker));
    }

    enum TargetKind {
        PLATFORM,
        SIDING
    }

    record AssignedTarget(
            TargetKind kind,
            int taskEntryIndex,
            boolean scheduledStart,
            int scheduledMinutes,
            UUID routeId,
            String routeDisplayName,
            int markerId,
            String displayName,
            List<PathSection> pathSections,
            SegmentPoint startPoint,
            SegmentPoint endPoint,
            int dwellSeconds,
            double stopOffsetMeters
    ) {
        static AssignedTarget platform(int taskEntryIndex, boolean scheduledStart, int scheduledMinutes, UUID routeId, String routeDisplayName, PlatformMarker platformMarker) {
            return new AssignedTarget(
                    TargetKind.PLATFORM,
                    taskEntryIndex,
                    scheduledStart,
                    scheduledMinutes,
                    routeId,
                    routeDisplayName,
                    platformMarker.markerId(),
                    platformMarker.displayName(),
                    List.copyOf(platformMarker.pathSections()),
                    platformMarker.startPoint(),
                    platformMarker.endPoint(),
                    platformMarker.dwellSeconds(),
                    platformMarker.stopOffsetMeters()
            );
        }

        static AssignedTarget siding(int taskEntryIndex, SidingMarker sidingMarker) {
            return new AssignedTarget(
                    TargetKind.SIDING,
                    taskEntryIndex,
                    false,
                    0,
                    null,
                    null,
                    sidingMarker.markerId(),
                    sidingMarker.displayName(),
                    List.copyOf(sidingMarker.pathSections()),
                    sidingMarker.startPoint(),
                    sidingMarker.endPoint(),
                    0,
                    0.0
            );
        }

        boolean isPlatform() {
            return kind == TargetKind.PLATFORM;
        }

        String locationKey() {
            return switch (kind) {
                case PLATFORM -> "platform:" + markerId;
                case SIDING -> "siding:" + markerId;
            };
        }
    }
}
