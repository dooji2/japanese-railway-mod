package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioAssignedTrainTargets.AssignedTarget;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class ScenarioTrainAiPlanning {
    private ScenarioTrainAiPlanning() {
    }

    static boolean activateRoute(ServerLevel level, UUID consistId, ScenarioTrainDriverRegistry.DriverRuntime driverRuntime, int globalTargetIndex, PlannedRoute plannedRoute, ScenarioTrainInterlocking.AuthorityPlan authorityPlan, ScenarioTrainScheduling.ScheduleContext scheduleContext, boolean automaticDriving) {
        if (level == null || consistId == null || plannedRoute == null || authorityPlan == null) {
            return false;
        }

        if (TrainConsistManager.hasConsist(plannedRoute.leadTrain)) {
            TrainConsistManager.setLead(plannedRoute.leadTrain);
        }

        int desiredReverser = plannedRoute.useRearAnchor ? -1 : 1;
        int desiredDriveSign = routeDepartureDriveSign(plannedRoute);
        if (desiredDriveSign != 0) {
            int routeReverser = desiredDriveSign * plannedRoute.leadTrain.control().getForwardSign();
            desiredReverser = routeReverser >= 0 ? 1 : -1;
        }

        if (automaticDriving) {
            if (!ScenarioTrainAiController.prepareConsistForStart(plannedRoute.leadTrain, desiredReverser)) {
                ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, globalTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, null);
                return false;
            }
        }

        if (!ScenarioTrainInterlocking.tryGrantAuthority(level, authorityPlan)) {
            ScenarioTrainAiRuntime.savePendingRuntime(level, consistId, plannedRoute.useRearAnchor, plannedRoute.searchCenter, globalTargetIndex, plannedRoute.leadTrain.getUUID(), scheduleContext, null);
            return false;
        }

        driverRuntime = ScenarioTrainDriverRegistry.get(level).state(consistId).runtime();
        ActiveRoute activeRoute = new ActiveRoute(plannedRoute);
        activeRoute.scheduledTaskEntryIndex = scheduleContext != null ? scheduleContext.scheduledTaskEntryIndex() : -1;
        activeRoute.scheduledTaskStartTimeMillis = scheduleContext != null ? scheduleContext.scheduledTaskStartTimeMillis() : -1L;
        activeRoute.plannedElapsedBeforeTargetTicks = scheduleContext != null ? scheduleContext.plannedElapsedBeforeTargetTicks() : 0L;
        activeRoute.cycleAnchorTimeMillis = scheduleContext != null ? scheduleContext.cycleAnchorTimeMillis() : -1L;
        activeRoute.cycleAnchorScheduledMinutes = scheduleContext != null ? scheduleContext.cycleAnchorScheduledMinutes() : 0;
        activeRoute.relativeCycleScheduling = scheduleContext != null && scheduleContext.relativeCycleScheduling();
        activeRoute.globalTargetIndex = globalTargetIndex;
        activeRoute.authorityLimitProgress = authorityPlan.limitProgress();
        activeRoute.scheduledTargetArrivalTimeMillis = driverRuntime != null ? driverRuntime.scheduledTargetArrivalTimeMillis() : -1L;
        restoreRuntime(level, activeRoute, driverRuntime, automaticDriving);
        if (automaticDriving) {
            ScenarioTrainAiRuntime.applyImmediateNotch(plannedRoute.leadTrain, 0);
        }
        ScenarioTrainAiRuntime.routes(level).put(consistId, activeRoute);
        ScenarioTrainAiRuntime.saveRuntime(level, consistId, activeRoute, level.getGameTime());
        return true;
    }

    static PlannedRoute findBestRoute(ServerLevel level, Vec3 searchCenter, UUID consistId, Boolean preferredRearAnchor, AssignedTarget target) {
        PlannedRoute bestRoute = null;
        double bestRouteScore = Double.POSITIVE_INFINITY;
        PlannedRoute preferredRoute = null;
        double preferredRouteScore = Double.POSITIVE_INFINITY;
        AABB searchBounds = new AABB(
                searchCenter.x - ScenarioTrainAiRuntime.trainSearchRadius,
                searchCenter.y - ScenarioTrainAiRuntime.trainSearchRadius,
                searchCenter.z - ScenarioTrainAiRuntime.trainSearchRadius,
                searchCenter.x + ScenarioTrainAiRuntime.trainSearchRadius,
                searchCenter.y + ScenarioTrainAiRuntime.trainSearchRadius,
                searchCenter.z + ScenarioTrainAiRuntime.trainSearchRadius
        );

        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, searchBounds)) {
            if (!consistId.equals(TrainConsistManager.getConsistId(train))) {
                continue;
            }

            TrainConsist consist = TrainConsistManager.getConsist(train);
            boolean allowFrontAnchor = consist == null || consist.isCouplerAvailable(train, TrainCouplerEnd.FRONT);
            boolean allowRearAnchor = consist == null || consist.isCouplerAvailable(train, TrainCouplerEnd.REAR);

            RailAnchor frontAnchor = allowFrontAnchor ? ScenarioTrainAiRuntime.bogieAnchor(level, train.getFrontBogieEntityId()) : null;
            if (frontAnchor != null) {
                PlannedRoute plannedRoute = buildRoute(train, false, frontAnchor, target, level);
                double routeScore = routeScore(plannedRoute);
                if (plannedRoute != null && preferredRearAnchor != null && !preferredRearAnchor.booleanValue() && routeScore < preferredRouteScore) {
                    preferredRoute = plannedRoute;
                    preferredRouteScore = routeScore;
                }

                if (plannedRoute != null && routeScore < bestRouteScore) {
                    bestRoute = plannedRoute;
                    bestRouteScore = routeScore;
                }
            }

            RailAnchor rearAnchor = allowRearAnchor ? ScenarioTrainAiRuntime.bogieAnchor(level, train.getRearBogieEntityId()) : null;
            if (rearAnchor != null) {
                PlannedRoute plannedRoute = buildRoute(train, true, rearAnchor, target, level);
                double routeScore = routeScore(plannedRoute);
                if (plannedRoute != null && preferredRearAnchor != null && preferredRearAnchor.booleanValue() && routeScore < preferredRouteScore) {
                    preferredRoute = plannedRoute;
                    preferredRouteScore = routeScore;
                }

                if (plannedRoute != null && routeScore < bestRouteScore) {
                    bestRoute = plannedRoute;
                    bestRouteScore = routeScore;
                }
            }
        }

        return preferredRoute != null ? preferredRoute : bestRoute;
    }

    private static double routeScore(PlannedRoute plannedRoute) {
        if (plannedRoute == null) {
            return Double.POSITIVE_INFINITY;
        }

        double routeScore = plannedRoute.totalLength;
        int desiredDriveSign = routeDepartureDriveSign(plannedRoute);
        int forwardSign = plannedRoute.leadTrain.control().getForwardSign();
        int cabForwardDriveSign = plannedRoute.useRearAnchor ? -forwardSign : forwardSign;
        if (desiredDriveSign != 0 && desiredDriveSign != cabForwardDriveSign) {
            routeScore += 1000000.0;
        }

        return routeScore;
    }

    private static void restoreRuntime(ServerLevel level, ActiveRoute activeRoute, ScenarioTrainDriverRegistry.DriverRuntime driverRuntime, boolean automaticDriving) {
        if (level == null || activeRoute == null || driverRuntime == null || driverRuntime.globalTargetIndex() != activeRoute.globalTargetIndex) {
            return;
        }

        activeRoute.plannedElapsedBeforeTargetTicks = driverRuntime.plannedElapsedBeforeTargetTicks();
        if (driverRuntime.dwelling()) {
            activeRoute.nextStopIndex = 1;
            activeRoute.dwellUntilTick = level.getGameTime();
            activeRoute.doorsOpenTick = level.getGameTime();
            activeRoute.doorsCloseTick = automaticDriving || driverRuntime.requiredPlatformDoorsOpened() ? level.getGameTime() + driverRuntime.dwellTicksRemaining() : 0L;
            activeRoute.departAfterCloseTick = 0L;
            activeRoute.requiredPlatformDoorsOpened = driverRuntime.requiredPlatformDoorsOpened();
        } else {
            activeRoute.dwellUntilTick = 0L;
            activeRoute.doorsOpenTick = 0L;
            activeRoute.doorsCloseTick = 0L;
            activeRoute.departAfterCloseTick = 0L;
            activeRoute.requiredPlatformDoorsOpened = false;
        }

        activeRoute.searchCenter = driverRuntime.searchCenter();
    }

    private static int routeDepartureDriveSign(PlannedRoute plannedRoute) {
        if (plannedRoute == null || plannedRoute.leadTrain == null) {
            return 0;
        }

        TrainCouplerEnd operatingEnd = plannedRoute.useRearAnchor ? TrainCouplerEnd.REAR : TrainCouplerEnd.FRONT;
        if (plannedRoute.sections == null || plannedRoute.sections.isEmpty()) {
            return 0;
        }

        double lookaheadProgress = Math.min(plannedRoute.totalLength, Math.max(0.5, ScenarioTrainAiRuntime.leadEndOffset(plannedRoute.leadTrain, plannedRoute.useRearAnchor) + 1.0));
        Vec3 lookaheadPoint = routePositionAtProgress(plannedRoute.sections, lookaheadProgress);
        if (lookaheadPoint == null) {
            return 0;
        }

        return plannedRoute.leadTrain.rail().driveSignTowardPoint(operatingEnd, lookaheadPoint);
    }

    private static Vec3 routePositionAtProgress(List<RouteSection> sections, double routeProgress) {
        if (sections == null || sections.isEmpty()) {
            return null;
        }

        for (int sectionIndex = 0; sectionIndex < sections.size(); sectionIndex++) {
            RouteSection section = sections.get(sectionIndex);
            double sectionLength = Math.abs(section.endDistanceAlong - section.startDistanceAlong);
            double sectionEnd = section.routeStart + sectionLength;
            if (routeProgress > sectionEnd && sectionIndex < sections.size() - 1) {
                continue;
            }

            double localProgress = Math.max(0.0, Math.min(sectionLength, routeProgress - section.routeStart));
            double sampleDistance = section.startDistanceAlong + Math.copySign(localProgress, section.endDistanceAlong - section.startDistanceAlong);
            RailTrace railTrace = RailTrace.build(section.railSegment, RailTrace.sampleCount(section.railSegment));
            double clampedDistance = Math.max(0.0, Math.min(railTrace.length(), sampleDistance));
            return railTrace.sampleAtDistance(clampedDistance).position();
        }

        return null;
    }

    private static PlannedRoute buildRoute(TrainEntity leadTrain, boolean useRearAnchor, RailAnchor startAnchor, AssignedTarget target, ServerLevel level) {
        List<RouteSection> sections = new ArrayList<>();
        List<StopPlan> stops = new ArrayList<>();
        MarkerPathChoice markerPathChoice = chooseMarkerPath(level, startAnchor.railSegment(), startAnchor.distanceAlong(), target);
        if (markerPathChoice == null) {
            return null;
        }

        double stopDistanceAlongMarker = stopDistanceAlongMarker(markerPathChoice, leadTrain, useRearAnchor, target.stopOffsetMeters());
        double stopProgress = markerPathChoice.approachLength() + stopDistanceAlongMarker;
        double totalLength = 0.0;

        for (PathSection pathSection : markerPathChoice.sections()) {
            double nextLength = totalLength + Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            sections.add(new RouteSection(pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), totalLength));
            totalLength = nextLength;
        }

        stops.add(new StopPlan(target.kind(), target.markerId(), stopProgress, markerPathChoice.approachLength(), markerPathChoice.approachLength() + markerPathChoice.markerLength()));

        List<RouteSection> routeSections = List.copyOf(sections);
        List<JunctionPlan> junctionPlans = buildJunctionPlans(level, routeSections);
        return new PlannedRoute(leadTrain, useRearAnchor, routeSections, List.copyOf(stops), junctionPlans, totalLength, ScenarioTrainAiRuntime.anchorPosition(startAnchor));
    }

    private static MarkerPathChoice chooseMarkerPath(Level level, RailSegment startSegment, double startDistance, AssignedTarget target) {
        List<MarkerPathChoice> pathChoices = buildMarkerPathChoices(level, startSegment, startDistance, target);
        if (pathChoices.isEmpty()) {
            return null;
        }

        MarkerPathChoice bestChoice = pathChoices.get(0);
        double bestScore = bestChoice.totalLength();
        for (int choiceIndex = 1; choiceIndex < pathChoices.size(); choiceIndex++) {
            MarkerPathChoice pathChoice = pathChoices.get(choiceIndex);
            double score = pathChoice.totalLength();
            if (score < bestScore) {
                bestScore = score;
                bestChoice = pathChoice;
            }
        }

        return bestChoice;
    }

    private static List<MarkerPathChoice> buildMarkerPathChoices(Level level, RailSegment startSegment, double startDistance, AssignedTarget target) {
        List<MarkerPathChoice> inMarkerChoices = buildInMarkerPathChoices(startSegment, startDistance, target);
        if (!inMarkerChoices.isEmpty()) {
            return inMarkerChoices;
        }

        List<PathSection> sectionsToStart = ScenarioRailPathing.buildPathSections(level, startSegment, startDistance, target.startPoint().railSegment(), target.startPoint().distanceAlong());
        if (sectionsToStart.isEmpty() && !RailGraph.sameSegment(startSegment, target.startPoint().railSegment())) {
            sectionsToStart = null;
        }

        List<PathSection> sectionsToEnd = ScenarioRailPathing.buildPathSections(level, startSegment, startDistance, target.endPoint().railSegment(), target.endPoint().distanceAlong());
        if (sectionsToEnd.isEmpty() && !RailGraph.sameSegment(startSegment, target.endPoint().railSegment())) {
            sectionsToEnd = null;
        }

        double markerLength = ScenarioRailPathing.sectionsLength(target.pathSections());
        List<MarkerPathChoice> pathChoices = new ArrayList<>(2);
        if (sectionsToStart != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToStart);
            sections.addAll(target.pathSections());
            pathChoices.add(new MarkerPathChoice(target.endPoint(), List.copyOf(sections), ScenarioRailPathing.sectionsLength(sectionsToStart), markerLength, ScenarioRailPathing.sectionsLength(sections), true));
        }

        if (sectionsToEnd != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToEnd);
            for (int sectionIndex = target.pathSections().size() - 1; sectionIndex >= 0; sectionIndex--) {
                PathSection pathSection = target.pathSections().get(sectionIndex);
                sections.add(new PathSection(pathSection.railSegment(), pathSection.endDistanceAlong(), pathSection.startDistanceAlong()));
            }

            pathChoices.add(new MarkerPathChoice(target.startPoint(), List.copyOf(sections), ScenarioRailPathing.sectionsLength(sectionsToEnd), markerLength, ScenarioRailPathing.sectionsLength(sections), false));
        }

        return pathChoices;
    }

    private static List<MarkerPathChoice> buildInMarkerPathChoices(RailSegment startSegment, double startDistance, AssignedTarget target) {
        List<PathSection> markerSections = target.pathSections();
        if (markerSections.isEmpty()) {
            return List.of();
        }

        int containingSectionIndex = -1;
        for (int sectionIndex = 0; sectionIndex < markerSections.size(); sectionIndex++) {
            PathSection section = markerSections.get(sectionIndex);
            if (!RailGraph.sameSegment(startSegment, section.railSegment())) {
                continue;
            }

            double minDistance = Math.min(section.startDistanceAlong(), section.endDistanceAlong()) - 1.0e-6;
            double maxDistance = Math.max(section.startDistanceAlong(), section.endDistanceAlong()) + 1.0e-6;
            if (startDistance >= minDistance && startDistance <= maxDistance) {
                containingSectionIndex = sectionIndex;
                break;
            }
        }

        if (containingSectionIndex < 0) {
            return List.of();
        }

        List<MarkerPathChoice> pathChoices = new ArrayList<>(2);

        List<PathSection> forwardSections = new ArrayList<>();
        PathSection containingSection = markerSections.get(containingSectionIndex);
        if (Math.abs(startDistance - containingSection.endDistanceAlong()) > 1.0e-6) {
            forwardSections.add(new PathSection(containingSection.railSegment(), startDistance, containingSection.endDistanceAlong()));
        }

        for (int sectionIndex = containingSectionIndex + 1; sectionIndex < markerSections.size(); sectionIndex++) {
            forwardSections.add(markerSections.get(sectionIndex));
        }

        double forwardLength = ScenarioRailPathing.sectionsLength(forwardSections);
        if (forwardLength > 1.0e-6) {
            pathChoices.add(new MarkerPathChoice(target.endPoint(), List.copyOf(forwardSections), 0.0, forwardLength, forwardLength, true));
        }

        List<PathSection> backwardSections = new ArrayList<>();
        if (Math.abs(startDistance - containingSection.startDistanceAlong()) > 1.0e-6) {
            backwardSections.add(new PathSection(containingSection.railSegment(), startDistance, containingSection.startDistanceAlong()));
        }

        for (int sectionIndex = containingSectionIndex - 1; sectionIndex >= 0; sectionIndex--) {
            PathSection pathSection = markerSections.get(sectionIndex);
            backwardSections.add(new PathSection(pathSection.railSegment(), pathSection.endDistanceAlong(), pathSection.startDistanceAlong()));
        }

        double backwardLength = ScenarioRailPathing.sectionsLength(backwardSections);
        if (backwardLength > 1.0e-6) {
            pathChoices.add(new MarkerPathChoice(target.startPoint(), List.copyOf(backwardSections), 0.0, backwardLength, backwardLength, false));
        }

        return pathChoices;
    }

    private static double stopDistanceAlongMarker(MarkerPathChoice markerPathChoice, TrainEntity leadTrain, boolean useRearAnchor, double stopOffsetMeters) {
        double leadOffset = ScenarioTrainAiRuntime.leadEndOffset(leadTrain, useRearAnchor);
        return Math.max(0.0, markerPathChoice.markerLength() - leadOffset - Math.max(0.0, stopOffsetMeters));
    }

    private static List<JunctionPlan> buildJunctionPlans(Level level, List<RouteSection> sections) {
        if (sections.size() < 2) {
            return List.of();
        }

        List<JunctionPlan> junctions = new ArrayList<>();
        for (int sectionIndex = 0; sectionIndex + 1 < sections.size(); sectionIndex++) {
            RouteSection currentSection = sections.get(sectionIndex);
            RouteSection nextSection = sections.get(sectionIndex + 1);
            if (RailGraph.sameSegment(currentSection.railSegment, nextSection.railSegment)) {
                continue;
            }

            boolean movingTowardSegmentEnd = currentSection.endDistanceAlong >= currentSection.startDistanceAlong;
            BlockPos junctionPos = movingTowardSegmentEnd ? currentSection.railSegment.endPos() : currentSection.railSegment.startPos();
            if (junctionPos == null) {
                continue;
            }

            RailTrace railTrace = RailTrace.build(currentSection.railSegment, RailTrace.sampleCount(currentSection.railSegment));
            double currentLength = railTrace.length();
            Vec3 exitTangent = railTrace.sampleAtDistance(movingTowardSegmentEnd ? currentLength : 0.0).tangent();
            if (!movingTowardSegmentEnd) {
                exitTangent = exitTangent.scale(-1.0);
            }

            BlockPos junctionAnchor = RailGraph.junctionAnchor(level, junctionPos, exitTangent);
            Boolean divergingSelected = RailGraph.junctionSelectionForTransition(level, junctionPos, exitTangent, currentSection.railSegment, nextSection.railSegment);
            if (divergingSelected == null) {
                continue;
            }

            JunctionPlan junctionPlan = new JunctionPlan(junctionAnchor, nextSection.routeStart, divergingSelected.booleanValue());
            if (!junctions.isEmpty() && junctions.get(junctions.size() - 1).matches(junctionPlan)) {
                continue;
            }

            junctions.add(junctionPlan);
        }

        return List.copyOf(junctions);
    }

    record MarkerPathChoice(SegmentPoint endPoint, List<PathSection> sections, double approachLength, double markerLength, double totalLength, boolean traversesForward) {}
}
