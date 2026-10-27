package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;

public final class ScenarioRailPathing {
    private static final Map<ServerLevel, TrainPathCache> trainPathsByLevel = Collections.synchronizedMap(new WeakHashMap<>());

    private ScenarioRailPathing() {
    }

    public static List<PathSection> buildPathSections(Level level, RailSegment startSegment, double startDistance, RailSegment endSegment, double endDistance) {
        return buildPathSections(level, startSegment, startDistance, endSegment, endDistance, false);
    }

    static List<PathSection> buildTrainPathSections(Level level, RailSegment startSegment, double startDistance, RailSegment endSegment, double endDistance) {
        if (!(level instanceof ServerLevel serverLevel) || startSegment == null || endSegment == null) {
            return buildPathSections(level, startSegment, startDistance, endSegment, endDistance, true);
        }

        RailNetworkRegistry network = RailNetworkRegistry.get(level);
        TrainPathCache cache = trainPathsByLevel.computeIfAbsent(serverLevel, ignored -> new TrainPathCache());
        long railRevision = network.revision();
        if (cache.railRevision != railRevision) {
            cache.paths.clear();
            cache.railRevision = railRevision;
        }

        TrainPathQuery query = new TrainPathQuery(startSegment, startDistance, endSegment, endDistance);
        List<PathSection> sections = cache.paths.get(query);
        if (sections != null) {
            return sections;
        }

        sections = buildPathSections(level, startSegment, startDistance, endSegment, endDistance, true);
        if (!sections.isEmpty() && sections.stream().allMatch(section -> {
            RailSegment rail = section.railSegment();
            return rail.equals(network.createSegment(rail.startPos(), rail.endPos()));
        })) {
            if (cache.paths.size() >= 2048) {
                cache.paths.clear();
            }

            sections = List.copyOf(sections);
            cache.paths.put(query, sections);
        }

        return sections;
    }

    private static List<PathSection> buildPathSections(Level level, RailSegment startSegment, double startDistance, RailSegment endSegment, double endDistance, boolean trainRoute) {
        if (startSegment == null || endSegment == null) {
            return List.of();
        }

        if (RailGraph.sameSegment(startSegment, endSegment)) {
            return List.of(new PathSection(startSegment, startDistance, endDistance));
        }

        RailTrace startTrace = RailTrace.cached(startSegment);
        double startLength = startTrace.length();
        PriorityQueue<PathCandidate> pathCandidates = new PriorityQueue<>(Comparator.comparingDouble(PathCandidate::cost).thenComparingLong(PathCandidate::order));
        Map<PathCandidateKey, Double> bestPathCostByState = new HashMap<>();
        long order = 0;

        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.startPos(), startSegment, null, sectionOrNull(startSegment, startDistance, 0.0), startDistance, order++));
        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.endPos(), startSegment, null, sectionOrNull(startSegment, startDistance, startLength), startLength - startDistance, order++));

        while (!pathCandidates.isEmpty()) {
            PathCandidate pathCandidate = pathCandidates.remove();
            List<RailSegment> connections = trainRoute
                    ? RailGraph.getTrainConnections(level, pathCandidate.nodePos(), pathCandidate.previousSegment())
                    : RailGraph.getConnections(level, pathCandidate.nodePos(), pathCandidate.previousSegment());
            for (RailSegment railSegment : connections) {
                RailTrace railTrace = RailTrace.cached(railSegment);
                double length = railTrace.length();
                boolean entersAtStart = railSegment.startPos().distManhattan(pathCandidate.nodePos()) <= 1;

                if (RailGraph.sameSegment(railSegment, endSegment)) {
                    List<PathSection> sections = new ArrayList<>();
                    for (PathCandidate candidate = pathCandidate; candidate != null; candidate = candidate.parent()) {
                        if (candidate.section() != null) {
                            sections.add(candidate.section());
                        }
                    }

                    Collections.reverse(sections);
                    RailTrace endTrace = RailTrace.cached(endSegment);
                    double endLength = endTrace.length();
                    boolean entersEndAtStart = endSegment.startPos().distManhattan(pathCandidate.nodePos()) <= 1;
                    double sectionStart = entersEndAtStart ? 0.0 : endLength;
                    if (Math.abs(endDistance - sectionStart) > 1.0e-6) {
                        sections.add(new PathSection(endSegment, sectionStart, endDistance));
                    }
                    
                    return sections;
                }

                BlockPos nextNode = entersAtStart ? railSegment.endPos() : railSegment.startPos();
                PathSection section = new PathSection(railSegment, entersAtStart ? 0.0 : length, entersAtStart ? length : 0.0);
                addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(nextNode, railSegment, pathCandidate, section, pathCandidate.cost() + length, order++));
            }
        }

        return List.of();
    }

    public static MarkerPathChoice chooseMarkerPath(Level level, RailSegment startSegment, double startDistance, PlatformMarker platformMarker) {
        List<PathSection> sectionsToStart = buildPathSections(level, startSegment, startDistance, platformMarker.startPoint().railSegment(), platformMarker.startPoint().distanceAlong());
        if (sectionsToStart.isEmpty() && !RailGraph.sameSegment(startSegment, platformMarker.startPoint().railSegment())) {
            sectionsToStart = null;
        }

        List<PathSection> sectionsToEnd = buildPathSections(level, startSegment, startDistance, platformMarker.endPoint().railSegment(), platformMarker.endPoint().distanceAlong());
        if (sectionsToEnd.isEmpty() && !RailGraph.sameSegment(startSegment, platformMarker.endPoint().railSegment())) {
            sectionsToEnd = null;
        }

        MarkerPathChoice startChoice = null;
        if (sectionsToStart != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToStart);
            sections.addAll(platformMarker.pathSections());
            startChoice = new MarkerPathChoice(
                    new RailAnchor(startSegment.startPos(), startSegment.endPos(), startSegment.startFacing(), startSegment.endFacing(), startDistance),
                    platformMarker.endPoint(), List.copyOf(sections), sectionsLength(sections), sectionsLength(platformMarker.pathSections()));
        }

        MarkerPathChoice endChoice = null;
        if (sectionsToEnd != null) {
            List<PathSection> sections = new ArrayList<>(sectionsToEnd);
            for (int sectionIndex = platformMarker.pathSections().size() - 1; sectionIndex >= 0; sectionIndex--) {
                PathSection pathSection = platformMarker.pathSections().get(sectionIndex);
                sections.add(new PathSection(pathSection.railSegment(), pathSection.endDistanceAlong(), pathSection.startDistanceAlong()));
            }

            endChoice = new MarkerPathChoice(
                    new RailAnchor(startSegment.startPos(), startSegment.endPos(), startSegment.startFacing(), startSegment.endFacing(), startDistance),
                    platformMarker.startPoint(), List.copyOf(sections), sectionsLength(sections), sectionsLength(platformMarker.pathSections()));
        }

        if (startChoice == null) {
            return endChoice;
        }

        if (endChoice == null) {
            return startChoice;
        }

        return startChoice.cost() <= endChoice.cost() ? startChoice : endChoice;
    }

    public static double sectionsLength(List<PathSection> pathSections) {
        double totalLength = 0.0;
        for (PathSection pathSection : pathSections) {
            totalLength += Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
        }

        return totalLength;
    }

    public static SegmentPoint midpoint(List<PathSection> pathSections) {
        if (pathSections == null || pathSections.isEmpty()) {
            return null;
        }

        double totalLength = sectionsLength(pathSections);
        if (totalLength < 1.0e-6) {
            PathSection firstSection = pathSections.get(0);
            return new SegmentPoint(firstSection.railSegment(), firstSection.startDistanceAlong());
        }

        return pointAtDistance(pathSections, totalLength * 0.5);
    }

    public static SegmentPoint pointAtDistance(List<PathSection> pathSections, double targetDistance) {
        double currentDistance = 0.0;
        for (PathSection pathSection : pathSections) {
            double sectionLength = Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            if (currentDistance + sectionLength < targetDistance) {
                currentDistance += sectionLength;
                continue;
            }

            double remainingDistance = targetDistance - currentDistance;
            double direction = Math.signum(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            double distanceAlong = pathSection.startDistanceAlong() + direction * remainingDistance;
            return new SegmentPoint(pathSection.railSegment(), distanceAlong);
        }

        PathSection lastSection = pathSections.get(pathSections.size() - 1);
        return new SegmentPoint(lastSection.railSegment(), lastSection.endDistanceAlong());
    }

    private static PathSection sectionOrNull(RailSegment railSegment, double startDistance, double endDistance) {
        if (Math.abs(endDistance - startDistance) <= 1.0e-6) {
            return null;
        }

        return new PathSection(railSegment, startDistance, endDistance);
    }

    private static void addPathCandidate(PriorityQueue<PathCandidate> pathCandidates, Map<PathCandidateKey, Double> bestPathCostByState, PathCandidate pathCandidate) {
        RailSegment railSegment = pathCandidate.previousSegment();
        long start = railSegment.startPos().asLong();
        long end = railSegment.endPos().asLong();
        PathCandidateKey key = new PathCandidateKey(pathCandidate.nodePos().asLong(), Math.min(start, end), Math.max(start, end));
        Double bestPathCost = bestPathCostByState.get(key);
        if (bestPathCost != null && bestPathCost <= pathCandidate.cost()) {
            return;
        }

        bestPathCostByState.put(key, pathCandidate.cost());
        pathCandidates.add(pathCandidate);
    }

    private static final class TrainPathCache {
        long railRevision;
        final Map<TrainPathQuery, List<PathSection>> paths = new HashMap<>();
    }

    private record TrainPathQuery(RailSegment start, double startDistance, RailSegment end, double endDistance) {}
    private record PathCandidateKey(long node, long start, long end) {}
    private record PathCandidate(BlockPos nodePos, RailSegment previousSegment, PathCandidate parent, PathSection section, double cost, long order) {}
    public record MarkerPathChoice(RailAnchor startAnchor, SegmentPoint endPoint, List<PathSection> sections, double cost, double stopLength) {}
}
