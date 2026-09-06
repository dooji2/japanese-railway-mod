package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

final class ActiveRoute {
    final UUID leadTrainId;
    final boolean useRearAnchor;
    final List<RouteSection> sections;
    final List<StopPlan> stops;
    final double totalLength;
    int scheduledTaskEntryIndex;
    long scheduledTaskStartTimeMillis;
    long plannedElapsedBeforeTargetTicks;
    long scheduledTargetArrivalTimeMillis;
    long cycleAnchorTimeMillis;
    int cycleAnchorScheduledMinutes;
    boolean relativeCycleScheduling;
    int globalTargetIndex;
    Vec3 searchCenter;
    int nextStopIndex;
    int currentSectionIndex;
    long dwellUntilTick;
    long doorsOpenTick;
    long doorsCloseTick;
    long departAfterCloseTick;
    double lastProgress;
    double commitProgress;
    double authorityLimitProgress;
    int lastTargetNotch;
    long nextControlTick;
    int tunnelCoveredTicks;
    int tunnelClearTicks;
    boolean finalStopRecoveryActive;
    boolean requiredPlatformDoorsOpened;

    ActiveRoute(PlannedRoute plannedRoute) {
        leadTrainId = plannedRoute.leadTrain.getUUID();
        useRearAnchor = plannedRoute.useRearAnchor;
        sections = plannedRoute.sections;
        stops = plannedRoute.stops;
        totalLength = plannedRoute.totalLength;
        scheduledTaskEntryIndex = -1;
        scheduledTaskStartTimeMillis = -1L;
        plannedElapsedBeforeTargetTicks = 0L;
        scheduledTargetArrivalTimeMillis = -1L;
        cycleAnchorTimeMillis = -1L;
        cycleAnchorScheduledMinutes = 0;
        relativeCycleScheduling = false;
        searchCenter = plannedRoute.searchCenter;
        nextStopIndex = 0;
        currentSectionIndex = 0;
        dwellUntilTick = 0L;
        doorsOpenTick = 0L;
        doorsCloseTick = 0L;
        departAfterCloseTick = 0L;
        lastProgress = 0.0;
        commitProgress = Math.min(totalLength, ScenarioTrainAiRuntime.routeCommitProgressM);
        authorityLimitProgress = totalLength;
        lastTargetNotch = 0;
        nextControlTick = 0L;
        tunnelCoveredTicks = 0;
        tunnelClearTicks = 0;
        finalStopRecoveryActive = false;
        requiredPlatformDoorsOpened = false;
    }

    RailAnchor currentAnchor(TrainEntity train) {
        return useRearAnchor ? ScenarioTrainAiRuntime.bogieAnchor(train.level(), train.getRearBogieEntityId()) : ScenarioTrainAiRuntime.bogieAnchor(train.level(), train.getFrontBogieEntityId());
    }

    boolean committed() {
        return nextStopIndex > 0 || dwellUntilTick > 0L || lastProgress >= commitProgress;
    }
}

final class PlannedRoute {
    final TrainEntity leadTrain;
    final boolean useRearAnchor;
    final List<RouteSection> sections;
    final List<StopPlan> stops;
    final List<JunctionPlan> junctions;
    final double totalLength;
    final Vec3 searchCenter;

    PlannedRoute(TrainEntity leadTrain, boolean useRearAnchor, List<RouteSection> sections, List<StopPlan> stops, List<JunctionPlan> junctions, double totalLength, Vec3 searchCenter) {
        this.leadTrain = leadTrain;
        this.useRearAnchor = useRearAnchor;
        this.sections = sections;
        this.stops = stops;
        this.junctions = junctions;
        this.totalLength = totalLength;
        this.searchCenter = searchCenter;
    }
}

final class StopPlan {
    final ScenarioAssignedTrainTargets.TargetKind targetKind;
    final int markerId;
    final double progress;
    final double markerStartProgress;
    final double markerEndProgress;

    StopPlan(ScenarioAssignedTrainTargets.TargetKind targetKind, int markerId, double progress, double markerStartProgress, double markerEndProgress) {
        this.targetKind = targetKind;
        this.markerId = markerId;
        this.progress = progress;
        this.markerStartProgress = Math.min(markerStartProgress, markerEndProgress);
        this.markerEndProgress = Math.max(markerStartProgress, markerEndProgress);
    }

    boolean isPlatform() {
        return targetKind == ScenarioAssignedTrainTargets.TargetKind.PLATFORM;
    }

    boolean overlapsConsist(double leadEndProgress, double consistLength) {
        double consistStartProgress = leadEndProgress - Math.max(0.0, consistLength);
        return leadEndProgress + 1.0e-6 >= markerStartProgress && consistStartProgress <= markerEndProgress + 1.0e-6;
    }

    String locationKey() {
        return switch (targetKind) {
            case PLATFORM -> "platform:" + markerId;
            case SIDING -> "siding:" + markerId;
        };
    }
}

final class RouteSection {
    final RailSegment railSegment;
    final double startDistanceAlong;
    final double endDistanceAlong;
    final double routeStart;

    RouteSection(RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double routeStart) {
        this.railSegment = railSegment;
        this.startDistanceAlong = startDistanceAlong;
        this.endDistanceAlong = endDistanceAlong;
        this.routeStart = routeStart;
    }
}

final class JunctionPlan {
    final BlockPos nodePos;
    final double progress;
    final boolean divergingSelected;

    JunctionPlan(BlockPos nodePos, double progress, boolean divergingSelected) {
        this.nodePos = nodePos;
        this.progress = progress;
        this.divergingSelected = divergingSelected;
    }

    boolean matches(JunctionPlan junctionPlan) {
        return nodePos.equals(junctionPlan.nodePos)
                && Math.abs(progress - junctionPlan.progress) <= 1.0e-6
                && divergingSelected == junctionPlan.divergingSelected;
    }
}

final class ProgressResolution {
    final double progress;
    final int sectionIndex;

    ProgressResolution(double progress, int sectionIndex) {
        this.progress = progress;
        this.sectionIndex = sectionIndex;
    }
}
