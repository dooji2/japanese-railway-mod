package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ScenarioTrainInterlocking {
    private static final Map<ResourceKey<Level>, Map<UUID, MovementAuthority>> authoritiesByDimension = new HashMap<>();

    private ScenarioTrainInterlocking() {
    }

    static void clear() {
        authoritiesByDimension.clear();
    }

    static boolean tryGrantAuthority(ServerLevel level, AuthorityPlan authorityPlan) {
        if (level == null || authorityPlan == null || authorityPlan.consistId() == null) {
            return false;
        }

        cleanup(level);
        if (!canGrantAuthority(level, authorityPlan, authorityPlan.consistId())) {
            return false;
        }

        MovementAuthority nextAuthority = new MovementAuthority(authorityPlan);
        MovementAuthority previousAuthority = authorities(level).put(authorityPlan.consistId(), nextAuthority);
        clearAuthority(level, previousAuthority);
        lockAuthority(level, nextAuthority);
        return true;
    }

    static boolean canGrantAuthority(ServerLevel level, AuthorityPlan authorityPlan, UUID ignoredConsistId) {
        if (level == null || authorityPlan == null) {
            return false;
        }

        return canGrantAuthority(level, authorityPlan, ignoredConsistId, List.of());
    }

    static boolean canGrantAuthority(ServerLevel level, AuthorityPlan authorityPlan, UUID ignoredConsistId, List<AuthorityPlan> otherPlannedAuthorities) {
        if (level == null || authorityPlan == null) {
            return false;
        }

        cleanup(level);
        if (!canGrant(level, authorityPlan, ignoredConsistId)) {
            return false;
        }

        if (otherPlannedAuthorities == null || otherPlannedAuthorities.isEmpty()) {
            return true;
        }

        for (AuthorityPlan otherPlannedAuthority : otherPlannedAuthorities) {
            if (otherPlannedAuthority == null || otherPlannedAuthority.consistId().equals(authorityPlan.consistId())) {
                continue;
            }

            if (conflicts(authorityPlan, otherPlannedAuthority)) {
                return false;
            }
        }

        return true;
    }

    static void updateAuthorityProgress(ServerLevel level, UUID consistId, UUID leadTrainId, double lastProgress, double commitProgress, double releaseProgress) {
        if (level == null || consistId == null || leadTrainId == null) {
            return;
        }

        MovementAuthority authority = authorities(level).get(consistId);
        if (authority == null || !leadTrainId.equals(authority.leadTrainId)) {
            return;
        }

        if (lastProgress >= commitProgress) {
            authority.committed = true;
        }

        if (releaseProgress > 0.0) {
            releaseSections(level, authority, releaseProgress);
        }
    }

    static boolean isCommitted(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return false;
        }

        MovementAuthority authority = authorities(level).get(consistId);
        return authority != null && authority.committed;
    }

    static boolean hasAuthority(Level level, UUID consistId) {
        return level != null && consistId != null && authorities(level).containsKey(consistId);
    }

    static void releaseAuthority(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return;
        }

        MovementAuthority authority = authorities(level).remove(consistId);
        clearAuthority(serverLevel, authority);
    }

    static void cleanup(ServerLevel level) {
        if (level == null) {
            return;
        }

        List<UUID> removedConsistIds = new ArrayList<>();
        for (Map.Entry<UUID, MovementAuthority> entry : authorities(level).entrySet()) {
            MovementAuthority authority = entry.getValue();
            if (authority == null) {
                removedConsistIds.add(entry.getKey());
                continue;
            }

            Entity entity = level.getEntity(authority.leadTrainId);
            if (!(entity instanceof TrainEntity train) || !ScenarioTrainDriverRegistry.get(level).state(entry.getKey()).running()) {
                clearAuthority(level, authority);
                removedConsistIds.add(entry.getKey());
                continue;
            }

            if (!entry.getKey().equals(TrainConsistManager.getConsistId(train))) {
                clearAuthority(level, authority);
                removedConsistIds.add(entry.getKey());
            }
        }

        for (UUID removedConsistId : removedConsistIds) {
            authorities(level).remove(removedConsistId);
        }
    }

    public static boolean hasReservedPath(Level level, List<Long> segmentKeys) {
        if (level == null || segmentKeys == null || segmentKeys.isEmpty()) {
            return false;
        }

        for (MovementAuthority authority : authorities(level).values()) {
            if (authority != null && authority.reservedSegmentKeys.containsAll(segmentKeys)) {
                return true;
            }
        }

        return false;
    }

    static List<AuthorityPlan> buildAuthorityPlans(ServerLevel level, UUID consistId, PlannedRoute plannedRoute) {
        if (level == null || consistId == null || plannedRoute == null || plannedRoute.stops.isEmpty()) {
            return List.of();
        }

        StopPlan stopPlan = plannedRoute.stops.get(0);
        double stopProgress = stopPlan.progress;
        double firstUsefulProgress = Math.max(0.5, ScenarioTrainAiRuntime.leadEndOffset(plannedRoute.leadTrain, plannedRoute.useRearAnchor) + 0.5);
        List<AuthorityTarget> authorityTargets = authorityTargets(level, plannedRoute.sections, stopPlan.locationKey(), firstUsefulProgress, stopProgress);
        if (authorityTargets.isEmpty()) {
            return List.of();
        }

        Map<BlockPos, Double> controlPointProgressByNode = controlPointProgressByNode(level, plannedRoute.sections, plannedRoute.junctions);
        List<Map.Entry<BlockPos, Double>> controlPoints = new ArrayList<>(controlPointProgressByNode.entrySet());
        controlPoints.sort((first, second) -> {
            int progressComparison = Double.compare(first.getValue(), second.getValue());
            return progressComparison != 0 ? progressComparison : Long.compare(first.getKey().asLong(), second.getKey().asLong());
        });
        List<Double> boundaries = authorityBoundaries(stopProgress, authorityTargets, controlPoints);

        List<AuthorityPlan> authorityPlans = new ArrayList<>();
        for (int targetIndex = authorityTargets.size() - 1; targetIndex >= 0; targetIndex--) {
            AuthorityTarget authorityTarget = authorityTargets.get(targetIndex);
            List<ReservedSection> reservedSections = new ArrayList<>();
            for (RouteSection routeSection : plannedRoute.sections) {
                if (routeSection.routeStart > authorityTarget.progress + 1.0e-6) {
                    break;
                }

                double sectionLength = Math.abs(routeSection.endDistanceAlong - routeSection.startDistanceAlong);
                long segmentKey = RailSegmentIndex.pairKey(routeSection.railSegment.startPos(), routeSection.railSegment.endPos());
                reservedSections.add(new ReservedSection(segmentKey, routeSection.routeStart + sectionLength));
            }

            Map<BlockPos, Double> reservedControlPointProgressByNode = new HashMap<>();
            for (Map.Entry<BlockPos, Double> controlPoint : controlPoints) {
                if (controlPoint.getValue() > authorityTarget.progress + 1.0e-6) {
                    break;
                }

                reservedControlPointProgressByNode.merge(controlPoint.getKey(), controlPoint.getValue(), Math::min);
            }

            Map<String, Double> conflictAreaReleaseProgressByKey = new HashMap<>();
            addConflictAreaReservations(plannedRoute.sections, boundaries, authorityTarget.progress, conflictAreaReleaseProgressByKey);

            List<JunctionLock> junctionLocks = new ArrayList<>();
            for (JunctionPlan junctionPlan : plannedRoute.junctions) {
                if (junctionPlan.progress > authorityTarget.progress + 1.0e-6) {
                    break;
                }

                junctionLocks.add(new JunctionLock(junctionPlan.nodePos, junctionPlan.divergingSelected, junctionPlan.progress));
                reservedControlPointProgressByNode.merge(junctionPlan.nodePos, junctionPlan.progress, Math::min);
            }

            authorityPlans.add(new AuthorityPlan(
                    consistId,
                    plannedRoute.leadTrain.getUUID(),
                    authorityTarget.destinationKey,
                    authorityTarget.progress,
                    List.copyOf(reservedSections),
                    List.copyOf(junctionLocks),
                    Map.copyOf(reservedControlPointProgressByNode),
                    Map.copyOf(conflictAreaReleaseProgressByKey)
            ));
        }

        return List.copyOf(authorityPlans);
    }

    private static boolean canGrant(ServerLevel level, AuthorityPlan authorityPlan, UUID ignoredConsistId) {
        if (authorityPlan.destinationKey() == null || authorityPlan.destinationKey().isBlank()) {
            return false;
        }

        for (Map.Entry<UUID, MovementAuthority> entry : authorities(level).entrySet()) {
            if (entry.getKey().equals(ignoredConsistId)) {
                continue;
            }

            if (conflicts(entry.getValue(), authorityPlan)) {
                return false;
            }
        }

        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof TrainBogieEntity bogie)) {
                continue;
            }

            RailAnchor anchor = bogie.getAnchor();
            if (anchor == null || bogie.getTrainId() == null) {
                continue;
            }

            long segmentKey = RailSegmentIndex.pairKey(anchor.startPos(), anchor.endPos());
            for (ReservedSection section : authorityPlan.reservedSections()) {
                if (section.segmentKey() != segmentKey) {
                    continue;
                }

                Entity parent = level.getEntity(bogie.getTrainId());
                if (!(parent instanceof TrainEntity train) || !authorityPlan.consistId().equals(TrainConsistManager.getConsistId(train))) {
                    return false;
                }

                break;
            }
        }

        return !TrainSnapshotRegistry.get(level).anyUnloaded(level, train -> {
            if (authorityPlan.consistId().equals(train.consistId()) || train.railKey() == null || train.railKey().isEmpty()) {
                return false;
            }

            long segmentKey;
            try {
                segmentKey = Long.parseUnsignedLong(train.railKey());
            } catch (NumberFormatException ignored) {
                return false;
            }

            for (ReservedSection section : authorityPlan.reservedSections()) {
                if (section.segmentKey() == segmentKey) {
                    return true;
                }
            }

            return false;
        });
    }

    private static boolean conflicts(AuthorityPlan firstAuthorityPlan, AuthorityPlan secondAuthorityPlan) {
        if (firstAuthorityPlan == null || secondAuthorityPlan == null) {
            return false;
        }

        return firstAuthorityPlan.destinationKey().equals(secondAuthorityPlan.destinationKey())
                || sharesReservedSection(firstAuthorityPlan.reservedSections(), secondAuthorityPlan.reservedSections())
                || shares(firstAuthorityPlan.controlPoints().keySet(), secondAuthorityPlan.controlPoints().keySet())
                || shares(firstAuthorityPlan.conflictAreas().keySet(), secondAuthorityPlan.conflictAreas().keySet());
    }

    private static boolean conflicts(MovementAuthority authority, AuthorityPlan authorityPlan) {
        if (authority == null || authorityPlan == null) {
            return false;
        }

        if (authority.destinationKey.equals(authorityPlan.destinationKey())) {
            return true;
        }

        for (ReservedSection reservedSection : authorityPlan.reservedSections()) {
            if (authority.reservedSegmentKeys.contains(reservedSection.segmentKey())) {
                return true;
            }
        }

        if (shares(authority.controlPoints.keySet(), authorityPlan.controlPoints().keySet())) {
            return true;
        }

        return shares(authority.conflictAreas.keySet(), authorityPlan.conflictAreas().keySet());
    }

    private static boolean sharesReservedSection(List<ReservedSection> firstSections, List<ReservedSection> secondSections) {
        for (ReservedSection firstSection : firstSections) {
            for (ReservedSection secondSection : secondSections) {
                if (firstSection.segmentKey() == secondSection.segmentKey()) {
                    return true;
                }
            }
        }

        return false;
    }

    private static <T> boolean shares(Set<T> first, Set<T> second) {
        for (T value : second) {
            if (first.contains(value)) {
                return true;
            }
        }

        return false;
    }

    private static void lockAuthority(ServerLevel level, MovementAuthority authority) {
        if (level == null || authority == null || authority.junctionLocks.isEmpty()) {
            return;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        for (JunctionLock junctionLock : authority.junctionLocks) {
            railNetworkRegistry.setJunctionOverride(level, junctionLock.nodePos(), junctionLock.divergingSelected());
        }
    }

    private static void clearAuthority(ServerLevel level, MovementAuthority authority) {
        if (level == null || authority == null || authority.junctionLocks.isEmpty()) {
            return;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        for (JunctionLock junctionLock : authority.junctionLocks) {
            if (authority.releasedJunctions.add(junctionLock.nodePos())) {
                railNetworkRegistry.clearJunctionOverride(level, junctionLock.nodePos());
            }
        }
    }

    private static void releaseSections(ServerLevel level, MovementAuthority authority, double releaseProgress) {
        if (level == null || authority == null) {
            return;
        }

        if (!authority.junctionLocks.isEmpty()) {
            RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
            for (int junctionIndex = authority.junctionLocks.size() - 1; junctionIndex >= 0; junctionIndex--) {
                JunctionLock junctionLock = authority.junctionLocks.get(junctionIndex);
                if (junctionLock.progress() > releaseProgress) {
                    continue;
                }

                if (authority.releasedJunctions.add(junctionLock.nodePos())) {
                    railNetworkRegistry.clearJunctionOverride(level, junctionLock.nodePos());
                }

                authority.controlPoints.remove(junctionLock.nodePos());
            }
        }

        authority.controlPoints.entrySet().removeIf(entry -> entry.getValue() <= releaseProgress);
        authority.conflictAreas.entrySet().removeIf(entry -> entry.getValue() <= releaseProgress);

        for (ReservedSection reservedSection : authority.reservedSections) {
            if (reservedSection.releaseProgress() <= releaseProgress) {
                authority.reservedSegmentKeys.remove(reservedSection.segmentKey());
            }
        }
    }

    private static Map<UUID, MovementAuthority> authorities(Level level) {
        return authoritiesByDimension.computeIfAbsent(level.dimension(), key -> new HashMap<>());
    }

    private static List<AuthorityTarget> authorityTargets(ServerLevel level, List<RouteSection> routeSections, String finalDestinationKey, double firstUsefulProgress, double scheduledStopProgress) {
        List<AuthorityTarget> authorityTargets = new ArrayList<>();
        Set<String> seenLocationKeys = new HashSet<>();

        for (PlatformMarker platformMarker : ScenarioPlatformMarkerRegistry.get(level).markers()) {
            addAuthorityTarget(authorityTargets, seenLocationKeys, finalDestinationKey, platformMarker.markerId(), true, ScenarioRailPathing.midpoint(platformMarker.pathSections()), routeSections, firstUsefulProgress, scheduledStopProgress);
        }

        for (ScenarioSidingMarkerRegistry.SidingMarker sidingMarker : ScenarioSidingMarkerRegistry.get(level).markers()) {
            addAuthorityTarget(authorityTargets, seenLocationKeys, finalDestinationKey, sidingMarker.markerId(), false, ScenarioRailPathing.midpoint(sidingMarker.pathSections()), routeSections, firstUsefulProgress, scheduledStopProgress);
        }

        if (seenLocationKeys.add(finalDestinationKey) || authorityTargets.isEmpty()) {
            authorityTargets.add(new AuthorityTarget(finalDestinationKey, scheduledStopProgress));
        }

        authorityTargets.sort((first, second) -> Double.compare(first.progress, second.progress));
        return authorityTargets;
    }

    private static void addAuthorityTarget(List<AuthorityTarget> authorityTargets, Set<String> seenLocationKeys, String finalDestinationKey, int markerId, boolean platform, SegmentPoint midpoint, List<RouteSection> routeSections, double firstUsefulProgress, double scheduledStopProgress) {
        double progress = midpoint == null ? -1.0 : routeProgressForPoint(routeSections, midpoint);
        if (progress <= firstUsefulProgress || progress >= scheduledStopProgress - 0.5) {
            return;
        }

        String destinationKey = platform ? platformLocationKey(markerId) : sidingLocationKey(markerId);
        if (!destinationKey.equals(finalDestinationKey) && seenLocationKeys.add(destinationKey)) {
            authorityTargets.add(new AuthorityTarget(destinationKey, progress));
        }
    }

    private static Map<BlockPos, Double> controlPointProgressByNode(ServerLevel level, List<RouteSection> routeSections, List<JunctionPlan> junctionPlans) {
        Map<BlockPos, Double> controlPointProgressByNode = new HashMap<>();
        for (RouteSection routeSection : routeSections) {
            double sectionLength = Math.abs(routeSection.endDistanceAlong - routeSection.startDistanceAlong);
            double routeEnd = routeSection.routeStart + sectionLength;
            boolean traversesTowardSegmentEnd = routeSection.endDistanceAlong >= routeSection.startDistanceAlong;
            addControlPointNode(level, controlPointProgressByNode, routeSection.railSegment.startPos(), traversesTowardSegmentEnd ? routeSection.routeStart : routeEnd);
            addControlPointNode(level, controlPointProgressByNode, routeSection.railSegment.endPos(), traversesTowardSegmentEnd ? routeEnd : routeSection.routeStart);
        }

        for (JunctionPlan junctionPlan : junctionPlans) {
            controlPointProgressByNode.merge(junctionPlan.nodePos, junctionPlan.progress, Math::min);
        }

        return controlPointProgressByNode;
    }

    private static void addControlPointNode(ServerLevel level, Map<BlockPos, Double> controlPointProgressByNode, BlockPos nodePos, double progress) {
        if (level == null || nodePos == null) {
            return;
        }

        if (RailGraph.getConnections(level, nodePos, null).size() > 2) {
            controlPointProgressByNode.merge(nodePos, progress, Math::min);
        }
    }

    private static List<Double> authorityBoundaries(double stopProgress, List<AuthorityTarget> authorityTargets, List<Map.Entry<BlockPos, Double>> controlPoints) {
        List<Double> boundaries = new ArrayList<>();
        boundaries.add(0.0);
        boundaries.add(stopProgress);
        for (AuthorityTarget authorityTarget : authorityTargets) {
            if (authorityTarget.progress > 1.0e-6 && authorityTarget.progress < stopProgress - 1.0e-6) {
                boundaries.add(authorityTarget.progress);
            }
        }

        for (Map.Entry<BlockPos, Double> controlPoint : controlPoints) {
            double progress = controlPoint.getValue();
            if (progress > 1.0e-6 && progress < stopProgress - 1.0e-6) {
                boundaries.add(progress);
            }
        }

        boundaries.sort(Double::compare);
        List<Double> normalizedBoundaries = new ArrayList<>(boundaries.size());
        double previousBoundary = Double.NaN;
        for (double boundary : boundaries) {
            if (!normalizedBoundaries.isEmpty() && Math.abs(boundary - previousBoundary) <= 1.0e-3) {
                continue;
            }

            normalizedBoundaries.add(boundary);
            previousBoundary = boundary;
        }

        return List.copyOf(normalizedBoundaries);
    }

    private static void addConflictAreaReservations(List<RouteSection> routeSections, List<Double> boundaries, double authorityProgress, Map<String, Double> conflictAreaReleaseProgressByKey) {
        for (int boundaryIndex = 0; boundaryIndex + 1 < boundaries.size(); boundaryIndex++) {
            double startProgress = boundaries.get(boundaryIndex);
            if (startProgress >= authorityProgress + 1.0e-6) {
                break;
            }

            double endProgress = Math.min(boundaries.get(boundaryIndex + 1), authorityProgress);
            String conflictAreaKey = conflictAreaKey(routeSections, startProgress, endProgress);
            if (conflictAreaKey != null) {
                conflictAreaReleaseProgressByKey.merge(conflictAreaKey, endProgress, Math::max);
            }
        }
    }

    private static double routeProgressForPoint(List<RouteSection> routeSections, SegmentPoint segmentPoint) {
        if (routeSections == null || routeSections.isEmpty() || segmentPoint == null || segmentPoint.railSegment() == null) {
            return -1.0;
        }

        for (RouteSection routeSection : routeSections) {
            if (!RailGraph.sameSegment(routeSection.railSegment, segmentPoint.railSegment())) {
                continue;
            }

            Double distanceAlong = ScenarioMarkerPaths.resolveDistanceAlong(routeSection.railSegment, segmentPoint);
            if (distanceAlong == null) {
                RailTrace railTrace = RailTrace.build(routeSection.railSegment, RailTrace.sampleCount(routeSection.railSegment));
                distanceAlong = railTrace.length() - segmentPoint.distanceAlong();
            }

            if (!Double.isFinite(distanceAlong)) {
                continue;
            }

            double minDistance = Math.min(routeSection.startDistanceAlong, routeSection.endDistanceAlong) - 1.0e-6;
            double maxDistance = Math.max(routeSection.startDistanceAlong, routeSection.endDistanceAlong) + 1.0e-6;
            if (distanceAlong < minDistance || distanceAlong > maxDistance) {
                continue;
            }

            return routeSection.routeStart + Math.abs(distanceAlong - routeSection.startDistanceAlong);
        }

        return -1.0;
    }

    private static String platformLocationKey(int markerId) {
        return "platform:" + markerId;
    }

    private static String sidingLocationKey(int markerId) {
        return "siding:" + markerId;
    }

    private static String conflictAreaKey(List<RouteSection> routeSections, double startProgress, double endProgress) {
        List<Long> segmentKeys = new ArrayList<>();
        Set<Long> seenSegmentKeys = new HashSet<>();
        for (RouteSection routeSection : routeSections) {
            double sectionLength = Math.abs(routeSection.endDistanceAlong - routeSection.startDistanceAlong);
            double sectionEnd = routeSection.routeStart + sectionLength;
            if (sectionEnd <= startProgress + 1.0e-6 || routeSection.routeStart >= endProgress - 1.0e-6) {
                continue;
            }

            long segmentKey = RailSegmentIndex.pairKey(routeSection.railSegment.startPos(), routeSection.railSegment.endPos());
            if (seenSegmentKeys.add(segmentKey)) {
                segmentKeys.add(segmentKey);
            }
        }

        if (segmentKeys.isEmpty()) {
            return null;
        }

        segmentKeys.sort(Long::compare);
        StringBuilder conflictAreaKey = new StringBuilder();
        for (int segmentIndex = 0; segmentIndex < segmentKeys.size(); segmentIndex++) {
            if (segmentIndex > 0) {
                conflictAreaKey.append('_');
            }

            conflictAreaKey.append(segmentKeys.get(segmentIndex));
        }

        return conflictAreaKey.toString();
    }

    private static final class AuthorityTarget {
        private final String destinationKey;
        private final double progress;

        private AuthorityTarget(String destinationKey, double progress) {
            this.destinationKey = destinationKey;
            this.progress = progress;
        }
    }

    record AuthorityPlan(UUID consistId, UUID leadTrainId, String destinationKey, double limitProgress, List<ReservedSection> reservedSections, List<JunctionLock> junctionLocks, Map<BlockPos, Double> controlPoints, Map<String, Double> conflictAreas) {}
    private record ReservedSection(long segmentKey, double releaseProgress) {}
    private record JunctionLock(BlockPos nodePos, boolean divergingSelected, double progress) {}

    private static final class MovementAuthority {
        private final UUID leadTrainId;
        private final String destinationKey;
        private final List<ReservedSection> reservedSections;
        private final Set<Long> reservedSegmentKeys;
        private final List<JunctionLock> junctionLocks;
        private final Map<BlockPos, Double> controlPoints;
        private final Map<String, Double> conflictAreas;
        private final Set<BlockPos> releasedJunctions;
        private boolean committed;

        private MovementAuthority(AuthorityPlan authorityPlan) {
            leadTrainId = authorityPlan.leadTrainId();
            destinationKey = authorityPlan.destinationKey();
            reservedSections = List.copyOf(authorityPlan.reservedSections());
            Set<Long> segmentKeys = new HashSet<>();
            for (ReservedSection reservedSection : reservedSections) {
                segmentKeys.add(reservedSection.segmentKey());
            }
            reservedSegmentKeys = segmentKeys;
            junctionLocks = List.copyOf(authorityPlan.junctionLocks());
            controlPoints = new HashMap<>(authorityPlan.controlPoints());
            conflictAreas = new HashMap<>(authorityPlan.conflictAreas());
            releasedJunctions = new HashSet<>();
            committed = false;
        }
    }
}
