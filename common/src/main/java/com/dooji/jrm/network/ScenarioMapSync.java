package com.dooji.jrm.network;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailNetworkRegistry.JunctionState;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class ScenarioMapSync {
    private static final double overlayOverlapDistance = 0.35;

    private ScenarioMapSync() {
    }

    public static ScenarioMapDataPayload build(Level level, ScenarioMapRequestPayload request) {
        RailNetworkRegistry rails = RailNetworkRegistry.get(level);
        List<RailSegment> segments = rails.getSegments(request.minX(), request.maxX(), request.minY(), request.maxY(), request.minZ(), request.maxZ());
        return build(request, segments, ScenarioPlatformMarkerRegistry.get(level).markers(), ScenarioSidingMarkerRegistry.get(level).markers(),
                pos -> rails.getSegments(pos.getX() - 1, pos.getX() + 1, pos.getY() - 1, pos.getY() + 1, pos.getZ() - 1, pos.getZ() + 1));
    }

    public static ScenarioMapDataPayload build(ScenarioMapRequestPayload request, List<RailSegment> segments, List<PlatformMarker> platformMarkers, List<SidingMarker> sidingMarkers, Function<BlockPos, List<RailSegment>> nearbySegments) {
        int minX = request.minX();
        int maxX = request.maxX();
        int minY = request.minY();
        int maxY = request.maxY();
        int minZ = request.minZ();
        int maxZ = request.maxZ();

        List<ScenarioMapDataPayload.Line> lines = new ArrayList<>();
        Map<RailSegment, List<SegmentRange>> platformMarkerRangesBySegment = platformMarkerRangesBySegment(platformMarkers);
        Map<RailSegment, List<SegmentRange>> sidingMarkerRangesBySegment = sidingMarkerRangesBySegment(sidingMarkers);
        for (RailSegment railSegment : segments) {
            List<SegmentRange> excludedRanges = new ArrayList<>(segmentRanges(platformMarkerRangesBySegment, railSegment));
            excludedRanges.addAll(segmentRanges(sidingMarkerRangesBySegment, railSegment));
            addRailSegmentLines(minX, maxX, minZ, maxZ, lines, railSegment, excludedRanges, 0xFFE8E8E8);
        }

        addPlatformMarkerLines(minX, maxX, minZ, maxZ, lines, platformMarkers);
        addSidingMarkerLines(minX, maxX, minZ, maxZ, lines, sidingMarkers);

        List<ScenarioMapDataPayload.Marker> markers = new ArrayList<>();
        addDeadEndMarkers(segments, nearbySegments, markers);
        List<ScenarioMapDataPayload.Label> labels = new ArrayList<>();
        addPlatformMarkerLabels(minX, maxX, minZ, maxZ, labels, platformMarkers);
        addSidingMarkerLabels(minX, maxX, minZ, maxZ, labels, sidingMarkers);
        return new ScenarioMapDataPayload(minX, maxX, minY, maxY, minZ, maxZ, lines, markers, labels);
    }

    public static ScenarioMapDynamicPayload buildDynamic(Level level, ScenarioMapRequestPayload request) {
        int minX = request.minX();
        int maxX = request.maxX();
        int minY = request.minY();
        int maxY = request.maxY();
        int minZ = request.minZ();
        int maxZ = request.maxZ();

        List<RailSegment> selectedJunctionSegments = selectedJunctionSegments(level, minX, maxX, minY, maxY, minZ, maxZ);
        List<ScenarioMapDataPayload.Line> lines = new ArrayList<>();
        addSelectedJunctionLines(minX, maxX, minZ, maxZ, lines, selectedJunctionSegments);

        RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
        List<ScenarioMapDataPayload.Marker> markers = new ArrayList<>();
        for (BlockPos signalPos : railSignalRegistry.getSignalPositionsInArea(minX, maxX, minY, maxY, minZ, maxZ)) {
            markers.add(new ScenarioMapDataPayload.Marker(signalPos.getX() + 0.5, signalPos.getZ() + 0.5, signalMarkerKind(railSignalRegistry.getAspect(level, signalPos)), 0.0, 0.0));
        }

        return new ScenarioMapDynamicPayload(minX, maxX, minY, maxY, minZ, maxZ, lines, markers, trainMarkers(level, minX, maxX, minY, maxY, minZ, maxZ));
    }

    private static List<ScenarioMapDataPayload.TrainMarker> trainMarkers(Level level, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        AABB area = new AABB(minX, minY, minZ, maxX + 1.0, maxY + 1.0, maxZ + 1.0);
        List<ScenarioMapDataPayload.TrainMarker> trains = new ArrayList<>();
        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, area)) {
            Vec3 railDirection = train.getRailDirection();
            double dirX = railDirection.x;
            double dirZ = railDirection.z;
            if (Math.abs(dirX) < 1.0e-6 && Math.abs(dirZ) < 1.0e-6) {
                dirX = 1.0;
                dirZ = 0.0;
            }

            UUID consistId = TrainConsistManager.getConsistId(train);
            if (consistId == null) {
                consistId = train.getUUID();
            }
            boolean locomotive = false;
            for (TrainSeatDefinition seat : train.getDefinition().seats()) {
                if (seat.isDriver()) {
                    locomotive = true;
                    break;
                }
            }

            trains.add(new ScenarioMapDataPayload.TrainMarker(train.getUUID(), consistId, train.getX(), train.getZ(), dirX, dirZ, train.getDefinition().bodyLength(), locomotive));
        }

        return trains;
    }

    private static void addDeadEndMarkers(List<RailSegment> segments, Function<BlockPos, List<RailSegment>> nearbySegments, List<ScenarioMapDataPayload.Marker> markers) {
        for (RailSegment railSegment : segments) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            Vec3 startInward = railTrace.sampleAtDistance(0.0).tangent();
            if (!hasContinuation(nearbySegments.apply(railSegment.startPos()), railSegment.startPos(), railSegment)) {
                Vec3 position = RailGeometry.sampleAtProgress(railSegment, railTrace.progressAtDistance(0.0));
                markers.add(new ScenarioMapDataPayload.Marker(position.x, position.z, ScenarioMapDataPayload.markerDeadEnd, startInward.x, startInward.z));
            }

            double endDistance = railTrace.length();
            Vec3 endOutward = railTrace.sampleAtDistance(endDistance).tangent();
            if (!hasContinuation(nearbySegments.apply(railSegment.endPos()), railSegment.endPos(), railSegment)) {
                Vec3 position = RailGeometry.sampleAtProgress(railSegment, railTrace.progressAtDistance(endDistance));
                Vec3 endInward = endOutward.scale(-1.0);
                markers.add(new ScenarioMapDataPayload.Marker(position.x, position.z, ScenarioMapDataPayload.markerDeadEnd, endInward.x, endInward.z));
            }
        }
    }

    private static boolean hasContinuation(List<RailSegment> segments, BlockPos nodePos, RailSegment railSegment) {
        for (RailSegment nearbySegment : segments) {
            if (RailGraph.sameSegment(nearbySegment, railSegment)) {
                continue;
            }

            if (nearbySegment.startPos().distManhattan(nodePos) <= 1 || nearbySegment.endPos().distManhattan(nodePos) <= 1) {
                return true;
            }
        }

        return false;
    }

    private static List<RailSegment> selectedJunctionSegments(Level level, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        List<RailSegment> selectedSegments = new ArrayList<>();
        for (JunctionState junctionState : RailNetworkRegistry.get(level).allJunctions()) {
            RailSegment selected = RailGraph.selectedJunctionConnection(level, junctionState.nodePos());
            if (selected == null) {
                continue;
            }

            int segmentMinX = Math.min(selected.startPos().getX(), selected.endPos().getX());
            int segmentMaxX = Math.max(selected.startPos().getX(), selected.endPos().getX());
            int segmentMinY = Math.min(selected.startPos().getY(), selected.endPos().getY());
            int segmentMaxY = Math.max(selected.startPos().getY(), selected.endPos().getY());
            int segmentMinZ = Math.min(selected.startPos().getZ(), selected.endPos().getZ());
            int segmentMaxZ = Math.max(selected.startPos().getZ(), selected.endPos().getZ());
            if (segmentMaxX < minX || segmentMinX > maxX || segmentMaxY < minY || segmentMinY > maxY || segmentMaxZ < minZ || segmentMinZ > maxZ) {
                continue;
            }

            selectedSegments.add(selected);
        }

        return selectedSegments;
    }

    private static void addSelectedJunctionLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, List<RailSegment> selectedJunctionSegments) {
        for (RailSegment selectedJunctionSegment : selectedJunctionSegments) {
            RailTrace railTrace = RailTrace.build(selectedJunctionSegment, RailTrace.sampleCount(selectedJunctionSegment));
            addSegmentRangeLines(minX, maxX, minZ, maxZ, lines, selectedJunctionSegment, railTrace, 0.0, railTrace.length(), 0xFF4DC3FF, true);
        }
    }

    private static Map<RailSegment, List<SegmentRange>> platformMarkerRangesBySegment(List<PlatformMarker> platformMarkers) {
        Map<RailSegment, List<SegmentRange>> rangesBySegment = new HashMap<>();
        for (PlatformMarker platformMarker : platformMarkers) {
            for (PathSection pathSection : platformMarker.pathSections()) {
                rangesBySegment.computeIfAbsent(pathSection.railSegment(), ignored -> new ArrayList<>()).add(new SegmentRange(
                        Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()),
                        Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong())
                ));
            }
        }

        return rangesBySegment;
    }

    private static Map<RailSegment, List<SegmentRange>> sidingMarkerRangesBySegment(List<SidingMarker> sidingMarkers) {
        Map<RailSegment, List<SegmentRange>> rangesBySegment = new HashMap<>();
        for (SidingMarker sidingMarker : sidingMarkers) {
            for (PathSection pathSection : sidingMarker.pathSections()) {
                rangesBySegment.computeIfAbsent(pathSection.railSegment(), ignored -> new ArrayList<>()).add(new SegmentRange(
                        Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()),
                        Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong())
                ));
            }
        }

        return rangesBySegment;
    }

    private static List<SegmentRange> segmentRanges(Map<RailSegment, List<SegmentRange>> rangesBySegment, RailSegment railSegment) {
        List<SegmentRange> resolvedRanges = new ArrayList<>();
        List<SegmentRange> directRanges = rangesBySegment.get(railSegment);
        if (directRanges != null) {
            resolvedRanges.addAll(directRanges);
        }

        RailTrace railTrace = null;
        for (Map.Entry<RailSegment, List<SegmentRange>> entry : rangesBySegment.entrySet()) {
            RailSegment sourceSegment = entry.getKey();
            if (sourceSegment.equals(railSegment) || !RailGraph.sameSegment(sourceSegment, railSegment)) {
                continue;
            }

            if (sourceSegment.startPos().equals(railSegment.startPos()) && sourceSegment.endPos().equals(railSegment.endPos())) {
                resolvedRanges.addAll(entry.getValue());
                continue;
            }

            if (railTrace == null) {
                railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            }

            double segmentLength = railTrace.length();
            for (SegmentRange range : entry.getValue()) {
                resolvedRanges.add(new SegmentRange(segmentLength - range.endDistance(), segmentLength - range.startDistance()));
            }
        }

        return resolvedRanges;
    }

    private static void addRailSegmentLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, RailSegment railSegment, List<SegmentRange> excludedRanges, int color) {
        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        double segmentLength = railTrace.length();
        if (segmentLength <= 1.0e-6) {
            return;
        }

        List<SegmentRange> visibleRanges = remainingRanges(segmentLength, excludedRanges);
        for (SegmentRange visibleRange : visibleRanges) {
            addSegmentRangeLines(minX, maxX, minZ, maxZ, lines, railSegment, railTrace, visibleRange.startDistance(), visibleRange.endDistance(), color);
        }
    }

    private static List<SegmentRange> remainingRanges(double segmentLength, List<SegmentRange> excludedRanges) {
        if (excludedRanges.isEmpty()) {
            return List.of(new SegmentRange(0.0, segmentLength));
        }

        List<SegmentRange> sortedRanges = new ArrayList<>(excludedRanges);
        sortedRanges.sort((firstRange, secondRange) -> Double.compare(firstRange.startDistance(), secondRange.startDistance()));

        List<SegmentRange> remainingRanges = new ArrayList<>();
        double currentDistance = 0.0;
        for (SegmentRange excludedRange : sortedRanges) {
            double excludedStart = Math.max(0.0, Math.min(segmentLength, excludedRange.startDistance()));
            double excludedEnd = Math.max(0.0, Math.min(segmentLength, excludedRange.endDistance()));
            if (excludedEnd <= excludedStart) {
                continue;
            }

            if (excludedStart > currentDistance) {
                remainingRanges.add(new SegmentRange(currentDistance, excludedStart));
            }

            currentDistance = Math.max(currentDistance, excludedEnd);
        }

        if (currentDistance < segmentLength) {
            remainingRanges.add(new SegmentRange(currentDistance, segmentLength));
        }

        return remainingRanges;
    }

    private static void addPlatformMarkerLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, List<PlatformMarker> platformMarkers) {
        for (PlatformMarker platformMarker : platformMarkers) {
            for (PathSection pathSection : platformMarker.pathSections()) {
                RailSegment railSegment = pathSection.railSegment();
                RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                addSegmentRangeLines(minX, maxX, minZ, maxZ, lines, railSegment, railTrace, pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), 0xFFFF5C5C, true);
            }
        }
    }

    private static void addSidingMarkerLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, List<SidingMarker> sidingMarkers) {
        for (SidingMarker sidingMarker : sidingMarkers) {
            for (PathSection pathSection : sidingMarker.pathSections()) {
                RailSegment railSegment = pathSection.railSegment();
                RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                addSegmentRangeLines(minX, maxX, minZ, maxZ, lines, railSegment, railTrace, pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), 0xFFFFC83D, true);
            }
        }
    }

    private static void addPlatformMarkerLabels(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Label> labels, List<PlatformMarker> platformMarkers) {
        for (PlatformMarker platformMarker : platformMarkers) {
            String text = platformMarker.displayName().trim();
            if (text.isEmpty()) {
                continue;
            }

            addPathLabel(minX, maxX, minZ, maxZ, labels, text, platformMarker.pathSections(), 0xFFFFD6D6);
        }
    }

    private static void addSidingMarkerLabels(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Label> labels, List<SidingMarker> sidingMarkers) {
        for (SidingMarker sidingMarker : sidingMarkers) {
            String text = sidingMarker.displayName().trim();
            if (text.isEmpty()) {
                continue;
            }

            addPathLabel(minX, maxX, minZ, maxZ, labels, text, sidingMarker.pathSections(), 0xFFFFF2C4);
        }
    }

    private static void addPathLabel(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Label> labels, String text, List<PathSection> pathSections, int color) {
        if (pathSections == null || pathSections.isEmpty()) {
            return;
        }

        double totalLength = 0.0;
        for (PathSection pathSection : pathSections) {
            totalLength += Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
        }

        if (totalLength <= 0.5) {
            return;
        }

        double midpoint = totalLength * 0.5;
        double traversed = 0.0;
        for (PathSection pathSection : pathSections) {
            double sectionLength = Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            if (traversed + sectionLength < midpoint) {
                traversed += sectionLength;
                continue;
            }

            RailSegment railSegment = pathSection.railSegment();
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double alpha = sectionLength <= 1.0e-6 ? 0.0 : (midpoint - traversed) / sectionLength;
            double distanceAlong = pathSection.startDistanceAlong() + (pathSection.endDistanceAlong() - pathSection.startDistanceAlong()) * alpha;
            RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong);
            Vec3 position = sample.position();
            if (position.x >= minX && position.x <= maxX && position.z >= minZ && position.z <= maxZ) {
                Vec3 tangent = sample.tangent();
                labels.add(new ScenarioMapDataPayload.Label(position.x, position.z, tangent.x, tangent.z, text, color));
            }

            return;
        }
    }

    private static void addSegmentRangeLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, RailSegment railSegment, RailTrace railTrace, double startDistance, double endDistance, int color) {
        addSegmentRangeLines(minX, maxX, minZ, maxZ, lines, railSegment, railTrace, startDistance, endDistance, color, false);
    }

    private static void addSegmentRangeLines(int minX, int maxX, int minZ, int maxZ, List<ScenarioMapDataPayload.Line> lines, RailSegment railSegment, RailTrace railTrace, double startDistance, double endDistance, int color, boolean extendOverlay) {
        double segmentLength = railTrace.length();
        double resolvedStartDistance = Math.max(0.0, Math.min(segmentLength, startDistance));
        double resolvedEndDistance = Math.max(0.0, Math.min(segmentLength, endDistance));
        if (extendOverlay) {
            double direction = Math.signum(resolvedEndDistance - resolvedStartDistance);
            if (direction != 0.0) {
                resolvedStartDistance = Math.max(0.0, Math.min(segmentLength, resolvedStartDistance - direction * overlayOverlapDistance));
                resolvedEndDistance = Math.max(0.0, Math.min(segmentLength, resolvedEndDistance + direction * overlayOverlapDistance));
            }
        }

        int steps = Math.max(1, (int) Math.ceil(Math.abs(resolvedEndDistance - resolvedStartDistance) / 2.0));
        Vec3 previous = RailGeometry.sampleAtProgress(railSegment, railTrace.progressAtDistance(resolvedStartDistance));
        for (int step = 1; step <= steps; step++) {
            double distance = resolvedStartDistance + (resolvedEndDistance - resolvedStartDistance) * step / steps;
            Vec3 current = RailGeometry.sampleAtProgress(railSegment, railTrace.progressAtDistance(distance));
            if (segmentVisible(previous, current, minX, maxX, minZ, maxZ)) {
                lines.add(new ScenarioMapDataPayload.Line(previous.x, previous.z, current.x, current.z, color));
            }

            previous = current;
        }
    }

    private static boolean segmentVisible(Vec3 first, Vec3 second, int minX, int maxX, int minZ, int maxZ) {
        double segmentMinX = Math.min(first.x, second.x);
        double segmentMaxX = Math.max(first.x, second.x);
        double segmentMinZ = Math.min(first.z, second.z);
        double segmentMaxZ = Math.max(first.z, second.z);
        return segmentMaxX >= minX && segmentMinX <= maxX && segmentMaxZ >= minZ && segmentMinZ <= maxZ;
    }

    private static int signalMarkerKind(SignalAspect signalAspect) {
        return switch (signalAspect) {
            case GREEN -> ScenarioMapDataPayload.markerSignalGreen;
            case YELLOW -> ScenarioMapDataPayload.markerSignalYellow;
            case RED -> ScenarioMapDataPayload.markerSignalRed;
        };
    }

    private record SegmentRange(double startDistance, double endDistance) {}
}
