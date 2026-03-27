package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioRailPathing {
    private ScenarioRailPathing() {
    }

    public static List<PathSection> buildPathSections(Level level, RailSegment startSegment, double startDistance, RailSegment endSegment, double endDistance) {
        if (startSegment == null || endSegment == null) {
            return List.of();
        }

        if (RailGraph.sameSegment(startSegment, endSegment)) {
            return List.of(new PathSection(startSegment, startDistance, endDistance));
        }

        RailTrace startTrace = RailTrace.build(startSegment, RailTrace.sampleCount(startSegment));
        double startLength = startTrace.length();
        List<PathCandidate> pathCandidates = new ArrayList<>();
        Map<String, Double> bestPathCostByState = new HashMap<>();

        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.startPos(), startSegment, sectionOrEmpty(startSegment, startDistance, 0.0), startDistance));
        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.endPos(), startSegment, sectionOrEmpty(startSegment, startDistance, startLength), startLength - startDistance));

        while (!pathCandidates.isEmpty()) {
            int bestCandidateIndex = 0;
            for (int candidateIndex = 1; candidateIndex < pathCandidates.size(); candidateIndex++) {
                if (pathCandidates.get(candidateIndex).cost() < pathCandidates.get(bestCandidateIndex).cost()) {
                    bestCandidateIndex = candidateIndex;
                }
            }

            PathCandidate pathCandidate = pathCandidates.remove(bestCandidateIndex);
            List<RailSegment> connections = RailGraph.getConnections(level, pathCandidate.nodePos(), pathCandidate.previousSegment());
            for (RailSegment railSegment : connections) {
                RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                double length = railTrace.length();
                boolean entersAtStart = railSegment.startPos().distManhattan(pathCandidate.nodePos()) <= 1;

                if (RailGraph.sameSegment(railSegment, endSegment)) {
                    List<PathSection> sections = new ArrayList<>(pathCandidate.sections());
                    RailTrace endTrace = RailTrace.build(endSegment, RailTrace.sampleCount(endSegment));
                    double endLength = endTrace.length();
                    boolean entersEndAtStart = endSegment.startPos().distManhattan(pathCandidate.nodePos()) <= 1;
                    double sectionStart = entersEndAtStart ? 0.0 : endLength;
                    if (Math.abs(endDistance - sectionStart) > 1.0e-6) {
                        sections.add(new PathSection(endSegment, sectionStart, endDistance));
                    }
                    
                    return sections;
                }

                BlockPos nextNode = entersAtStart ? railSegment.endPos() : railSegment.startPos();
                List<PathSection> sections = new ArrayList<>(pathCandidate.sections());
                sections.add(new PathSection(railSegment, entersAtStart ? 0.0 : length, entersAtStart ? length : 0.0));
                addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(nextNode, railSegment, sections, pathCandidate.cost() + length));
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

        double targetDistance = totalLength * 0.5;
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

    private static List<PathSection> sectionOrEmpty(RailSegment railSegment, double startDistance, double endDistance) {
        if (Math.abs(endDistance - startDistance) <= 1.0e-6) {
            return List.of();
        }

        return List.of(new PathSection(railSegment, startDistance, endDistance));
    }

    private static void addPathCandidate(List<PathCandidate> pathCandidates, Map<String, Double> bestPathCostByState, PathCandidate pathCandidate) {
        String key = pathCandidateKey(pathCandidate.nodePos(), pathCandidate.previousSegment());
        Double bestPathCost = bestPathCostByState.get(key);
        if (bestPathCost != null && bestPathCost <= pathCandidate.cost()) {
            return;
        }

        bestPathCostByState.put(key, pathCandidate.cost());
        pathCandidates.add(pathCandidate);
    }

    private static String pathCandidateKey(BlockPos nodePos, RailSegment railSegment) {
        long start = railSegment.startPos().asLong();
        long end = railSegment.endPos().asLong();
        return nodePos.asLong() + ":" + Math.min(start, end) + ":" + Math.max(start, end);
    }

    private record PathCandidate(BlockPos nodePos, RailSegment previousSegment, List<PathSection> sections, double cost) {}
    public record MarkerPathChoice(RailAnchor startAnchor, SegmentPoint endPoint, List<PathSection> sections, double cost, double stopLength) {}
}
