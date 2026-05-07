package com.dooji.jrm.client.script;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.signal.RailSignalRegistry;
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
    private static final ScriptPathData empty = new ScriptPathData(0.0, 0.0, true, true, List.of(), List.of());

    private final double behindEndDistanceM;
    private final double aheadEndDistanceM;
    private final boolean behindReachedEnd;
    private final boolean aheadReachedEnd;
    private final List<SignalEntry> signals;
    private final List<SpeedLimitEntry> speedLimits;

    private ScriptPathData(double behindEndDistanceM, double aheadEndDistanceM, boolean behindReachedEnd, boolean aheadReachedEnd, List<SignalEntry> signals, List<SpeedLimitEntry> speedLimits) {
        this.behindEndDistanceM = behindEndDistanceM;
        this.aheadEndDistanceM = aheadEndDistanceM;
        this.behindReachedEnd = behindReachedEnd;
        this.aheadReachedEnd = aheadReachedEnd;
        this.signals = signals;
        this.speedLimits = speedLimits;
    }

    static ScriptPathData empty() {
        return empty;
    }

    static ScriptPathData build(TrainEntity train, double behindDistanceM, double aheadDistanceM) {
        RailAnchor frontAnchor = ScriptTrainData.bogieAnchor(train, train.getFrontBogieEntityId());
        if (frontAnchor == null) {
            return empty;
        }

        boolean increasingRawDistance = ScriptTrainData.signalDirectionMatchesAts(train, frontAnchor);
        PathEndDistance aheadEnd = pathEndDistance(train.level(), frontAnchor, increasingRawDistance, aheadDistanceM);
        PathEndDistance behindEnd = pathEndDistance(train.level(), frontAnchor, !increasingRawDistance, behindDistanceM);

        List<SignalEntry> signals = new ArrayList<>();
        for (RailSignalRegistry.SignalDistance signal : RailSignalRegistry.get(train.level()).findUpcomingSignals(train.level(), frontAnchor, !increasingRawDistance, maxHops, behindDistanceM)) {
            signals.add(new SignalEntry(-signal.distanceMeters(), signal.aspect().name().toLowerCase()));
        }

        for (RailSignalRegistry.SignalDistance signal : RailSignalRegistry.get(train.level()).findUpcomingSignals(train.level(), frontAnchor, increasingRawDistance, maxHops, aheadDistanceM)) {
            signals.add(new SignalEntry(signal.distanceMeters(), signal.aspect().name().toLowerCase()));
        }

        signals.sort(Comparator.comparingDouble(SignalEntry::distanceM));

        List<SpeedLimitEntry> speedLimits = new ArrayList<>();
        for (RailSegmentRegistry.SpeedLimitDistance speedLimit : RailSegmentRegistry.get(train.level()).findUpcomingSpeedLimits(train.level(), frontAnchor, !increasingRawDistance, maxHops, behindDistanceM)) {
            speedLimits.add(new SpeedLimitEntry(-speedLimit.distanceMeters(), speedLimit.speedLimit()));
        }

        for (RailSegmentRegistry.SpeedLimitDistance speedLimit : RailSegmentRegistry.get(train.level()).findUpcomingSpeedLimits(train.level(), frontAnchor, increasingRawDistance, maxHops, aheadDistanceM)) {
            speedLimits.add(new SpeedLimitEntry(speedLimit.distanceMeters(), speedLimit.speedLimit()));
        }

        speedLimits.sort(Comparator.comparingDouble(SpeedLimitEntry::distanceM));

        return new ScriptPathData(
                -behindEnd.distanceM(),
                aheadEnd.distanceM(),
                behindEnd.reachedEnd(),
                aheadEnd.reachedEnd(),
                List.copyOf(signals),
                List.copyOf(speedLimits)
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

    private static PathEndDistance pathEndDistance(Level level, RailAnchor railAnchor, boolean increasingRawDistance, double maxDistanceM) {
        if (level == null || railAnchor == null) {
            return new PathEndDistance(0.0, true);
        }

        RailSegment railSegment = railAnchor.railSegment();
        double distanceAlong = railAnchor.distanceAlong();
        boolean direction = increasingRawDistance;
        double traveledDistance = 0.0;
        Set<SegmentVisit> visited = new HashSet<>();

        for (int hop = 0; hop < maxHops && traveledDistance <= maxDistanceM; hop++) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double length = railTrace.length();
            double distanceToEdge = direction ? (length - distanceAlong) : distanceAlong;
            double remainingDistance = maxDistanceM - traveledDistance;
            if (remainingDistance <= epsilon) {
                return new PathEndDistance(maxDistanceM, false);
            }

            if (distanceToEdge > remainingDistance + epsilon) {
                return new PathEndDistance(maxDistanceM, false);
            }

            traveledDistance += Math.abs(distanceToEdge);

            boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(railSegment, direction);
            if (!visited.add(new SegmentVisit(railSegment.startPos(), railSegment.endPos(), forwardNormalized))) {
                return new PathEndDistance(traveledDistance, true);
            }

            BlockPos junctionPos = direction ? railSegment.endPos() : railSegment.startPos();
            Vec3 exitTangent = railTrace.sampleAtDistance(direction ? length : 0.0).tangent();
            if (!direction) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junctionPos, railSegment, exitTangent);
            if (nextSegment == null) {
                return new PathEndDistance(traveledDistance, true);
            }

            RailTrace nextTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            boolean entersAtStart = nextSegment.startPos().distManhattan(junctionPos) <= 1;
            railSegment = nextSegment;
            direction = entersAtStart;
            distanceAlong = direction ? 0.0 : nextTrace.length();
        }

        return new PathEndDistance(maxDistanceM, false);
    }

    private record SignalEntry(double distanceM, String aspect) {}
    private record SpeedLimitEntry(double distanceM, int speedLimitKmh) {}
    private record PathEndDistance(double distanceM, boolean reachedEnd) {}
    private record SegmentVisit(BlockPos startPos, BlockPos endPos, boolean forwardNormalized) {}
}
