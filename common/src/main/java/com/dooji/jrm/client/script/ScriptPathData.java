package com.dooji.jrm.client.script;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry.SegmentKey;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.speed.SpeedLimitMarker;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ScriptPathData {
    private static final double epsilon = 1.0e-4;
    private static final int maxHops = 256;
    private static final ScriptPathData empty = new ScriptPathData(0.0, 0.0, true, true, List.of(), List.of(), List.of());

    private final double behindEndDistanceM;
    private final double aheadEndDistanceM;
    private final boolean behindReachedEnd;
    private final boolean aheadReachedEnd;
    private final List<SignalEntry> signals;
    private final List<SpeedEntry> speedLimits;
    private final List<MarkerEntry> markers;

    private ScriptPathData(
            double behindEndDistanceM,
            double aheadEndDistanceM,
            boolean behindReachedEnd,
            boolean aheadReachedEnd,
            List<SignalEntry> signals,
            List<SpeedEntry> speedLimits,
            List<MarkerEntry> markers
    ) {
        this.behindEndDistanceM = behindEndDistanceM;
        this.aheadEndDistanceM = aheadEndDistanceM;
        this.behindReachedEnd = behindReachedEnd;
        this.aheadReachedEnd = aheadReachedEnd;
        this.signals = signals;
        this.speedLimits = speedLimits;
        this.markers = markers;
    }

    static ScriptPathData empty() {
        return empty;
    }

    static ScriptPathData build(TrainEntity train, double behindDistanceM, double aheadDistanceM) {
        Origin origin = origin(train);
        if (origin == null) {
            return empty;
        }

        Level level = origin.train().level();
        RailAnchor anchor = origin.anchor();
        boolean aheadDirection = origin.aheadDirection();

        List<Visit> visits = new ArrayList<>();
        PathWalk behind = walk(level, anchor, !aheadDirection, behindDistanceM, -1.0);
        PathWalk ahead = walk(level, anchor, aheadDirection, aheadDistanceM, 1.0);
        visits.addAll(behind.visits());
        visits.addAll(ahead.visits());

        List<SignalEntry> signals = new ArrayList<>();
        List<SpeedEntry> speedLimits = new ArrayList<>();
        List<MarkerEntry> markers = markers(level, visits, signals, speedLimits);
        signals.sort(Comparator.comparingDouble(SignalEntry::distanceM));
        speedLimits.sort(Comparator.comparingDouble(SpeedEntry::distanceM));

        return new ScriptPathData(
                -behind.distanceM(),
                ahead.distanceM(),
                behind.reachedEnd(),
                ahead.reachedEnd(),
                List.copyOf(signals),
                List.copyOf(speedLimits),
                List.copyOf(markers)
        );
    }

    public double behindEndDistanceM() {
        return behindEndDistanceM;
    }

    public double aheadEndDistanceM() {
        return aheadEndDistanceM;
    }

    public boolean behindReachedEnd() {
        return behindReachedEnd;
    }

    public boolean aheadReachedEnd() {
        return aheadReachedEnd;
    }

    public int signalCount() {
        return signals.size();
    }

    public double signalDistanceM(int index) {
        if (index < 0 || index >= signals.size()) {
            return 0.0;
        }

        return signals.get(index).distanceM();
    }

    public String signalAspect(int index) {
        if (index < 0 || index >= signals.size()) {
            return "none";
        }

        return signals.get(index).aspect();
    }

    public int speedLimitCount() {
        return speedLimits.size();
    }

    public double speedLimitDistanceM(int index) {
        if (index < 0 || index >= speedLimits.size()) {
            return 0.0;
        }

        return speedLimits.get(index).distanceM();
    }

    public int speedLimitKmh(int index) {
        if (index < 0 || index >= speedLimits.size()) {
            return 0;
        }

        return speedLimits.get(index).speedLimitKmh();
    }

    public int markerCount() {
        return markers.size();
    }

    public double markerDistanceM(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0.0;
        }

        return markers.get(index).distanceM();
    }

    public double markerStartDistanceM(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0.0;
        }

        return markers.get(index).startDistanceM();
    }

    public double markerEndDistanceM(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0.0;
        }

        return markers.get(index).endDistanceM();
    }

    public String markerType(int index) {
        if (index < 0 || index >= markers.size()) {
            return "none";
        }

        return markers.get(index).type();
    }

    public int markerId(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0;
        }

        return markers.get(index).markerId();
    }

    public String markerName(int index) {
        if (index < 0 || index >= markers.size()) {
            return "";
        }

        return markers.get(index).name();
    }

    public String markerSignalAspect(int index) {
        if (index < 0 || index >= markers.size()) {
            return "none";
        }

        return markers.get(index).signalAspect();
    }

    public int markerSpeedLimitKmh(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0;
        }

        return markers.get(index).speedLimitKmh();
    }

    public String markerPlatformNumber(int index) {
        if (index < 0 || index >= markers.size()) {
            return "";
        }

        return markers.get(index).platformNumber();
    }

    public int markerDwellSeconds(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0;
        }

        return markers.get(index).dwellSeconds();
    }

    public int markerPlatformMarkerId(int index) {
        if (index < 0 || index >= markers.size()) {
            return 0;
        }

        return markers.get(index).platformMarkerId();
    }

    public String markerLinkedBlockPos(int index) {
        if (index < 0 || index >= markers.size()) {
            return "";
        }

        return markers.get(index).linkedBlockPos();
    }

    private static Origin origin(TrainEntity train) {
        if (train == null || train.level() == null) {
            return null;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        PathCar selection = pathCar(train, consist);
        TrainEntity referenceTrain = selection.train();
        TrainBogieEntity frontBogie = ScriptTrainData.bogieEntity(referenceTrain, referenceTrain.getFrontBogieEntityId());
        TrainBogieEntity rearBogie = ScriptTrainData.bogieEntity(referenceTrain, referenceTrain.getRearBogieEntityId());
        RailAnchor frontAnchor = ScriptTrainData.bogieAnchor(referenceTrain, referenceTrain.getFrontBogieEntityId());
        RailAnchor rearAnchor = ScriptTrainData.bogieAnchor(referenceTrain, referenceTrain.getRearBogieEntityId());
        boolean frontEnd = selection.outerEnd() == TrainCouplerEnd.FRONT;
        TrainBogieEntity endBogie = frontEnd ? frontBogie : rearBogie;

        RailAnchor anchor = frontEnd ? frontAnchor : rearAnchor;
        if (anchor == null) {
            anchor = frontEnd ? rearAnchor : frontAnchor;
            frontEnd = anchor == frontAnchor;
            endBogie = frontEnd ? frontBogie : rearBogie;
        }

        if (anchor == null) {
            return null;
        }

        boolean direction = aheadDirection(referenceTrain, anchor, frontAnchor, rearAnchor, frontEnd, endBogie);
        return new Origin(referenceTrain, anchor, direction);
    }

    private static PathCar pathCar(TrainEntity train, TrainConsist consist) {
        if (consist == null || consist.cars().isEmpty()) {
            boolean frontEnd = train.control().getDriveSign() >= 0;
            return new PathCar(train, frontEnd ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR);
        }

        List<TrainConsist.CarState> cars = consist.cars();
        TrainConsist.CarState leadCar = cars.get(0);
        TrainEntity leadTrain = leadCar.train();
        if (leadTrain == null) {
            return new PathCar(train, train.control().getDriveSign() >= 0 ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR);
        }

        TrainCouplerEnd drivingOutwardEnd = leadTrain.control().getDriveSign() >= 0 ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
        boolean operatingFromLeadEnd = drivingOutwardEnd == leadCar.consistFrontEnd();
        TrainConsist.CarState operatingCar = operatingFromLeadEnd ? leadCar : cars.get(cars.size() - 1);
        TrainCouplerEnd outerEnd = operatingFromLeadEnd ? operatingCar.consistFrontEnd() : operatingCar.consistRearEnd();
        TrainEntity operatingTrain = operatingCar.train();
        if (operatingTrain == null) {
            operatingTrain = operatingFromLeadEnd ? leadTrain : train;
        }

        return new PathCar(operatingTrain, outerEnd);
    }

    private static boolean aheadDirection(TrainEntity train, RailAnchor anchor, RailAnchor frontAnchor, RailAnchor rearAnchor, boolean frontEnd, TrainBogieEntity endBogie) {
        boolean trainMoving = train != null && (Math.abs(train.getSpeed()) > epsilon || train.getDeltaMovement().lengthSqr() > epsilon * epsilon);
        if (trainMoving && endBogie != null) {
            double motionDirection = endBogie.getRailTravelDirection();
            if (Math.abs(motionDirection) > epsilon) {
                return motionDirection >= 0.0;
            }
        }

        RailAnchor oppositeAnchor = frontEnd ? rearAnchor : frontAnchor;
        if (oppositeAnchor != null && RailGraph.sameSegment(anchor.railSegment(), oppositeAnchor.railSegment())) {
            double anchorDistanceAlong = anchor.distanceAlong();
            double oppositeDistanceAlong = alignedDistance(anchor.railSegment(), oppositeAnchor.railSegment(), oppositeAnchor.distanceAlong());
            return anchorDistanceAlong >= oppositeDistanceAlong;
        }

        TrainBogieEntity frontBogie = ScriptTrainData.bogieEntity(train, train.getFrontBogieEntityId());
        TrainBogieEntity rearBogie = ScriptTrainData.bogieEntity(train, train.getRearBogieEntityId());
        Vec3 selectedPos = null;
        Vec3 oppositePos = null;
        if (frontBogie != null && rearBogie != null) {
            selectedPos = frontEnd ? frontBogie.position() : rearBogie.position();
            oppositePos = frontEnd ? rearBogie.position() : frontBogie.position();
        }

        Vec3 outward = selectedPos != null && oppositePos != null ? selectedPos.subtract(oppositePos) : train.getRailDirection().scale(frontEnd ? 1.0 : -1.0);
        RailTrace railTrace = RailTrace.build(anchor.railSegment(), RailTrace.sampleCount(anchor.railSegment()));
        Vec3 tangent = railTrace.sampleAtDistance(anchor.distanceAlong()).tangent();
        if (outward.lengthSqr() <= 1.0e-9) {
            return tangent.z >= 0.0;
        }

        return tangent.dot(outward) >= 0.0;
    }

    private static double alignedDistance(RailSegment referenceSegment, RailSegment candidateSegment, double candidateDistanceAlong) {
        if (referenceSegment.startPos().equals(candidateSegment.startPos()) && referenceSegment.endPos().equals(candidateSegment.endPos())) {
            return candidateDistanceAlong;
        }

        RailTrace railTrace = RailTrace.build(referenceSegment, RailTrace.sampleCount(referenceSegment));
        return railTrace.length() - candidateDistanceAlong;
    }

    private static PathWalk walk(Level level, RailAnchor railAnchor, boolean increasingRawDistance, double maxDistanceM, double distanceSign) {
        if (level == null || railAnchor == null) {
            return new PathWalk(List.of(), 0.0, true);
        }
        if (maxDistanceM <= 0.0) {
            return new PathWalk(List.of(), 0.0, false);
        }

        List<Visit> visits = new ArrayList<>();
        RailSegment railSegment = railAnchor.railSegment();
        double distanceAlong = railAnchor.distanceAlong();
        boolean direction = increasingRawDistance;
        double traveledDistance = 0.0;
        Set<SegmentVisit> visited = new HashSet<>();

        for (int hop = 0; hop < maxHops && traveledDistance <= maxDistanceM + epsilon; hop++) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double length = railTrace.length();
            double remainingDistance = maxDistanceM - traveledDistance;
            double distanceToEdge = direction ? (length - distanceAlong) : distanceAlong;
            double segmentDistance = Math.min(Math.max(remainingDistance, 0.0), Math.max(distanceToEdge, 0.0));

            boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(railSegment, direction);
            double normalizedStart = RailSegmentRegistry.normalizeDistance(railSegment, distanceAlong);
            double normalizedEnd = forwardNormalized ? normalizedStart + segmentDistance : normalizedStart - segmentDistance;
            double signedStartDistance = distanceSign * traveledDistance;
            double signedEndDistance = distanceSign * (traveledDistance + segmentDistance);
            visits.add(new Visit(SegmentKey.from(railSegment), normalizedStart, normalizedEnd, signedStartDistance, signedEndDistance, forwardNormalized));

            if (segmentDistance + epsilon < distanceToEdge) {
                return new PathWalk(List.copyOf(visits), maxDistanceM, false);
            }

            traveledDistance += segmentDistance;
            if (traveledDistance > maxDistanceM + epsilon) {
                return new PathWalk(List.copyOf(visits), maxDistanceM, false);
            }

            if (!visited.add(new SegmentVisit(railSegment.startPos(), railSegment.endPos(), forwardNormalized))) {
                return new PathWalk(List.copyOf(visits), traveledDistance, true);
            }

            BlockPos junctionPos = direction ? railSegment.endPos() : railSegment.startPos();
            Vec3 exitTangent = railTrace.sampleAtDistance(direction ? length : 0.0).tangent();
            if (!direction) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junctionPos, railSegment, exitTangent, null);
            if (nextSegment == null) {
                return new PathWalk(List.copyOf(visits), traveledDistance, true);
            }

            RailTrace nextTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            boolean entersAtStart = nextSegment.startPos().distManhattan(junctionPos) <= 1;
            railSegment = nextSegment;
            direction = entersAtStart;
            distanceAlong = direction ? 0.0 : nextTrace.length();
        }

        return new PathWalk(List.copyOf(visits), maxDistanceM, false);
    }

    private static List<MarkerEntry> markers(Level level, List<Visit> visits, List<SignalEntry> signals, List<SpeedEntry> speedLimits) {
        List<MarkerEntry> markers = new ArrayList<>();
        addSignals(level, visits, markers, signals);
        addSpeedLimits(level, visits, markers, speedLimits);
        addBeacons(level, visits, markers);
        addPlatforms(visits, markers, ScenarioPlatformMarkerRegistry.get(level).markers());
        addSidings(visits, markers, ScenarioSidingMarkerRegistry.get(level).markers());
        addLinks(visits, markers, ScenarioLinkMarkerRegistry.get(level).markers());
        markers.sort(Comparator
                .comparingDouble(MarkerEntry::distanceM)
                .thenComparing(MarkerEntry::type)
                .thenComparingInt(MarkerEntry::markerId)
                .thenComparing(MarkerEntry::name));
        return markers;
    }

    private static void addSignals(Level level, List<Visit> visits, List<MarkerEntry> markers, List<SignalEntry> signals) {
        RailSignalRegistry signalRegistry = RailSignalRegistry.get(level);
        for (RailSignalRegistry.SignalMarkerState markerState : signalRegistry.markerStates()) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            Double distanceM = pointDistance(visits, segmentKey, markerState.distance(), null);
            if (distanceM == null) {
                continue;
            }

            String aspect = signalRegistry.getAspect(level, markerState.signPos()).name().toLowerCase();
            signals.add(new SignalEntry(distanceM, aspect));
            markers.add(new MarkerEntry("signal", distanceM, distanceM, distanceM, 0, "signal", aspect, 0, "", 0, 0, ""));
        }
    }

    private static void addSpeedLimits(Level level, List<Visit> visits, List<MarkerEntry> markers, List<SpeedEntry> speedLimits) {
        for (RailSegmentRegistry.SpeedLimitMarkerState markerState : RailSegmentRegistry.get(level).markerStates()) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            Boolean forwardNormalized = switch (markerState.direction()) {
                case SpeedLimitMarker.directionForward -> Boolean.TRUE;
                case SpeedLimitMarker.directionBackward -> Boolean.FALSE;
                default -> null;
            };

            Double distanceM = pointDistance(visits, segmentKey, markerState.distance(), forwardNormalized);
            if (distanceM == null) {
                continue;
            }

            String name = markerState.speedLimit() + " km/h";
            speedLimits.add(new SpeedEntry(distanceM, markerState.speedLimit()));
            markers.add(new MarkerEntry("speed_limit", distanceM, distanceM, distanceM, 0, name, "none", markerState.speedLimit(), "", 0, 0, ""));
        }
    }

    private static void addBeacons(Level level, List<Visit> visits, List<MarkerEntry> markers) {
        for (RailBeaconRegistry.BeaconMarkerState markerState : RailBeaconRegistry.get(level).markerStates()) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            Double distanceM = pointDistance(visits, segmentKey, markerState.distance(), null);
            if (distanceM == null) {
                continue;
            }

            markers.add(new MarkerEntry("ats", distanceM, distanceM, distanceM, 0, "ats", "none", 0, "", 0, 0, blockPosText(markerState.blockPos())));
        }
    }

    private static void addPlatforms(List<Visit> visits, List<MarkerEntry> markers, List<ScenarioPlatformMarkerRegistry.PlatformMarker> platformMarkers) {
        for (ScenarioPlatformMarkerRegistry.PlatformMarker marker : platformMarkers) {
            SectionRange distanceRange = sectionDistanceRange(visits, marker.pathSections());
            if (distanceRange == null) {
                continue;
            }

            String platformNumber = marker.platformNumber() == null ? "" : marker.platformNumber();
            markers.add(new MarkerEntry("platform", distanceRange.distanceM(), distanceRange.startDistanceM(), distanceRange.endDistanceM(), marker.markerId(), marker.displayName(), "none", 0, platformNumber, marker.dwellSeconds(), marker.markerId(), ""));
        }
    }

    private static void addSidings(List<Visit> visits, List<MarkerEntry> markers, List<ScenarioSidingMarkerRegistry.SidingMarker> sidingMarkers) {
        for (ScenarioSidingMarkerRegistry.SidingMarker marker : sidingMarkers) {
            SectionRange distanceRange = sectionDistanceRange(visits, marker.pathSections());
            if (distanceRange == null) {
                continue;
            }

            markers.add(new MarkerEntry("siding", distanceRange.distanceM(), distanceRange.startDistanceM(), distanceRange.endDistanceM(), marker.markerId(), marker.displayName(), "none", 0, "", 0, 0, ""));
        }
    }

    private static void addLinks(List<Visit> visits, List<MarkerEntry> markers, List<ScenarioLinkMarkerRegistry.LinkMarker> linkMarkers) {
        for (ScenarioLinkMarkerRegistry.LinkMarker marker : linkMarkers) {
            SegmentKey segmentKey = SegmentKey.from(marker.point().railSegment());
            double distanceAlong = RailSegmentRegistry.normalizeDistance(marker.point().railSegment(), marker.point().distanceAlong());
            Double distanceM = pointDistance(visits, segmentKey, distanceAlong, null);
            if (distanceM == null) {
                continue;
            }

            markers.add(new MarkerEntry("link", distanceM, distanceM, distanceM, marker.markerId(), marker.displayName(), "none", 0, "", 0, 0, blockPosText(marker.linkedBlockPos())));
        }
    }

    private static SectionRange sectionDistanceRange(List<Visit> visits, List<PathSection> pathSections) {
        Double nearestDistance = null;
        Double startDistance = null;
        Double endDistance = null;
        for (PathSection pathSection : pathSections) {
            SegmentKey segmentKey = SegmentKey.from(pathSection.railSegment());
            double normalizedStart = RailSegmentRegistry.normalizeDistance(pathSection.railSegment(), pathSection.startDistanceAlong());
            double normalizedEnd = RailSegmentRegistry.normalizeDistance(pathSection.railSegment(), pathSection.endDistanceAlong());
            double min = Math.min(normalizedStart, normalizedEnd);
            double max = Math.max(normalizedStart, normalizedEnd);
            SectionRange distanceRange = rangeDistance(visits, segmentKey, min, max);
            if (distanceRange == null) {
                continue;
            }

            if (nearestDistance == null || Math.abs(distanceRange.distanceM()) < Math.abs(nearestDistance)) {
                nearestDistance = distanceRange.distanceM();
            }

            if (startDistance == null || Math.abs(distanceRange.startDistanceM()) < Math.abs(startDistance)) {
                startDistance = distanceRange.startDistanceM();
            }

            if (endDistance == null || Math.abs(distanceRange.endDistanceM()) > Math.abs(endDistance)) {
                endDistance = distanceRange.endDistanceM();
            }
        }

        if (nearestDistance == null || startDistance == null || endDistance == null) {
            return null;
        }

        return new SectionRange(nearestDistance, startDistance, endDistance);
    }

    private static Double pointDistance(List<Visit> visits, SegmentKey segmentKey, double normalizedDistance, Boolean forwardNormalized) {
        Double bestDistance = null;
        for (Visit visit : visits) {
            if (!visit.segmentKey().equals(segmentKey)) {
                continue;
            }

            if (forwardNormalized != null && visit.forwardNormalized() != forwardNormalized) {
                continue;
            }

            if (!visit.contains(normalizedDistance)) {
                continue;
            }

            double distanceM = visit.distanceAt(normalizedDistance);
            if (bestDistance == null || Math.abs(distanceM) < Math.abs(bestDistance)) {
                bestDistance = distanceM;
            }
        }

        return bestDistance;
    }

    private static SectionRange rangeDistance(List<Visit> visits, SegmentKey segmentKey, double minNormalizedDistance, double maxNormalizedDistance) {
        SectionRange bestRange = null;
        for (Visit visit : visits) {
            if (!visit.segmentKey().equals(segmentKey)) {
                continue;
            }

            OverlapPoints overlapPoints = visit.overlapPoints(minNormalizedDistance, maxNormalizedDistance);
            if (overlapPoints == null) {
                continue;
            }

            double startDistance = visit.distanceAt(overlapPoints.start());
            double endDistance = visit.distanceAt(overlapPoints.end());
            double distanceM = Math.abs(startDistance) <= Math.abs(endDistance) ? startDistance : endDistance;
            SectionRange range = new SectionRange(distanceM, startDistance, endDistance);
            if (bestRange == null || Math.abs(range.distanceM()) < Math.abs(bestRange.distanceM())) {
                bestRange = range;
            }
        }

        return bestRange;
    }

    private static String blockPosText(BlockPos blockPos) {
        if (blockPos == null) {
            return "";
        }

        return blockPos.getX() + "," + blockPos.getY() + "," + blockPos.getZ();
    }

    private record SignalEntry(double distanceM, String aspect) {}
    private record SpeedEntry(double distanceM, int speedLimitKmh) {}
    private record MarkerEntry(
            String type,
            double distanceM,
            double startDistanceM,
            double endDistanceM,
            int markerId,
            String name,
            String signalAspect,
            int speedLimitKmh,
            String platformNumber,
            int dwellSeconds,
            int platformMarkerId,
            String linkedBlockPos
    ) {}
    private record SectionRange(double distanceM, double startDistanceM, double endDistanceM) {}
    private record OverlapPoints(double start, double end) {}
    private record Origin(TrainEntity train, RailAnchor anchor, boolean aheadDirection) {}
    private record PathWalk(List<Visit> visits, double distanceM, boolean reachedEnd) {}
    private record Visit(SegmentKey segmentKey, double normalizedStart, double normalizedEnd, double signedStartDistanceM, double signedEndDistanceM, boolean forwardNormalized) {
        private boolean contains(double normalizedDistance) {
            double min = Math.min(normalizedStart, normalizedEnd) - epsilon;
            double max = Math.max(normalizedStart, normalizedEnd) + epsilon;
            return normalizedDistance >= min && normalizedDistance <= max;
        }

        private double distanceAt(double normalizedDistance) {
            double progress = Math.abs(normalizedDistance - normalizedStart);
            double sign = Math.signum(signedEndDistanceM - signedStartDistanceM);
            return signedStartDistanceM + progress * sign;
        }

        private OverlapPoints overlapPoints(double minNormalizedDistance, double maxNormalizedDistance) {
            double visitMin = Math.min(normalizedStart, normalizedEnd);
            double visitMax = Math.max(normalizedStart, normalizedEnd);
            if (maxNormalizedDistance < visitMin - epsilon || minNormalizedDistance > visitMax + epsilon) {
                return null;
            }

            if (forwardNormalized) {
                return new OverlapPoints(Math.max(normalizedStart, minNormalizedDistance), Math.min(normalizedEnd, maxNormalizedDistance));
            }

            return new OverlapPoints(Math.min(normalizedStart, maxNormalizedDistance), Math.max(normalizedEnd, minNormalizedDistance));
        }
    }
    private record SegmentVisit(BlockPos startPos, BlockPos endPos, boolean forwardNormalized) {}

    private record PathCar(TrainEntity train, TrainCouplerEnd outerEnd) {}
}
