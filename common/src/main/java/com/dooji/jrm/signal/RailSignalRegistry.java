package com.dooji.jrm.signal;

import com.dooji.jrm.api.Train;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailSegmentRegistry.SegmentKey;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioTrainInterlocking;
import com.dooji.jrm.speed.SpeedLimitMarker;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RailSignalRegistry extends SavedData {
    private static final String dataName = "jrm_signals";
    private static final Map<ResourceKey<Level>, RailSignalRegistry> clientRegistryByDimension = new HashMap<>();
    private static final double epsilon = 1.0e-4;
    private static final double connectionToleranceSqr = 1.0e-4;
    private static final int maxHops = 256;

    private final Map<SegmentKey, List<SignalMarker>> markersBySegment = new HashMap<>();
    private final Map<BlockPos, SegmentKey> segmentKeyBySignPos = new HashMap<>();
    private final Map<BlockPos, SignalMarker> markerBySignPos = new HashMap<>();
    private final Map<RailSegment, AABB> boundsBySegment = new HashMap<>();
    private final Map<BlockPos, SignalPathCache> pathCacheBySignPos = new HashMap<>();

    public static RailSignalRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(RailSignalRegistry::new, RailSignalRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new RailSignalRegistry());
    }

    public void updateSignal(Level level, BlockPos signPos, float yawDegrees) {
        if (level == null || level.isClientSide) {
            return;
        }

        ScenarioLinkMarkerRegistry.LinkMarker linkMarker = ScenarioLinkMarkerRegistry.get(level).findByLinkedBlockPos(signPos);
        if (linkMarker == null) {
            removeSignal(signPos);
            ScenarioMapPushManager.markDirty(level);
            return;
        }

        RailSegment railSegment = linkMarker.point().railSegment();
        double distanceAlong = linkMarker.point().distanceAlong();

        int signDirection = RailSegmentRegistry.computeSignDirection(railSegment, distanceAlong, yawDegrees);
        boolean forwardNormalized = signDirection == SpeedLimitMarker.directionForward;
        double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, distanceAlong);
        SignalMarker marker = new SignalMarker(normalizedDistance, forwardNormalized, signPos);
        if (SegmentKey.from(railSegment).equals(segmentKeyBySignPos.get(signPos)) && marker.equals(markerBySignPos.get(signPos))) {
            return;
        }

        if (!removeSignal(signPos)) {
            pathCacheBySignPos.clear();
        }

        addMarker(railSegment, marker);
        ScenarioMapPushManager.markDirty(level);
    }

    public boolean removeSignal(BlockPos signPos) {
        SegmentKey segmentKey = segmentKeyBySignPos.remove(signPos);
        SignalMarker marker = markerBySignPos.remove(signPos);
        if (segmentKey == null || marker == null) {
            return false;
        }

        pathCacheBySignPos.clear();
        List<SignalMarker> markers = markersBySegment.get(segmentKey);
        if (markers != null) {
            markers.removeIf(signalMarker -> signalMarker.signPos().equals(signPos));
            if (markers.isEmpty()) {
                markersBySegment.remove(segmentKey);
            }
        }

        setDirty();
        return true;
    }

    public List<SignalMarkerState> markerStates() {
        List<SignalMarkerState> markerStates = new ArrayList<>();
        for (Map.Entry<SegmentKey, List<SignalMarker>> entry : markersBySegment.entrySet()) {
            for (SignalMarker marker : entry.getValue()) {
                markerStates.add(new SignalMarkerState(
                        entry.getKey().startPos(),
                        entry.getKey().endPos(),
                        marker.distance(),
                        marker.forward(),
                        marker.signPos()
                ));
            }
        }

        return List.copyOf(markerStates);
    }

    public void setMarkerStates(List<SignalMarkerState> markerStates) {
        markersBySegment.clear();
        segmentKeyBySignPos.clear();
        markerBySignPos.clear();
        pathCacheBySignPos.clear();

        for (SignalMarkerState markerState : markerStates) {
            SegmentKey segmentKey = SegmentKey.from(markerState.startPos(), markerState.endPos());
            SignalMarker marker = new SignalMarker(markerState.distance(), markerState.forward(), markerState.signPos());
            markersBySegment.computeIfAbsent(segmentKey, ignored -> new ArrayList<>()).add(marker);
            segmentKeyBySignPos.put(marker.signPos(), segmentKey);
            markerBySignPos.put(marker.signPos(), marker);
        }

        for (List<SignalMarker> markers : markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        setDirty();
    }

    public SignalMarkerState markerState(BlockPos signPos) {
        SignalEntry entry = getEntry(signPos);
        if (entry == null) {
            return null;
        }

        return new SignalMarkerState(
                entry.segmentKey().startPos(),
                entry.segmentKey().endPos(),
                entry.marker().distance(),
                entry.marker().forward(),
                entry.marker().signPos()
        );
    }

    public SignalAspect getAspect(Level level, BlockPos signPos) {
        SignalEntry entry = getEntry(signPos);
        if (entry == null || level == null) {
            if (entry == null && signPos != null) {
                pathCacheBySignPos.remove(signPos);
            }

            return SignalAspect.RED;
        }

        RailSegment railSegment = resolveSignalSegment(level, entry.segmentKey());
        if (railSegment == null) {
            pathCacheBySignPos.remove(signPos);
            return SignalAspect.RED;
        }

        long railRevision = RailNetworkRegistry.get(level).revision();
        SignalPathCache cachedPath = pathCacheBySignPos.get(signPos);
        SignalPathResult firstPath;
        SignalPathResult secondPath;
        if (cachedPath != null && cachedPath.railRevision() == railRevision && matchesJunctionState(level, cachedPath)) {
            firstPath = cachedPath.firstPath;
            secondPath = cachedPath.secondPath;
        } else {
            firstPath = buildPathToNextSignal(level, railSegment, entry.marker().distance(), entry.marker().forward(), signPos, null);
            secondPath = buildSecondPath(level, firstPath);

            pathCacheBySignPos.put(signPos, new SignalPathCache(firstPath, secondPath, railRevision));
        }

        return evaluateAspect(level, firstPath, secondPath);
    }

    public SignalRouteAspects getRouteAspects(Level level, BlockPos signPos) {
        SignalAspect forwardAspect = resolveRouteAspect(level, signPos, false, false);
        SignalAspect divergingAspect = resolveRouteAspect(level, signPos, true, true);
        return new SignalRouteAspects(forwardAspect, divergingAspect);
    }

    private static RailSegment resolveSignalSegment(Level level, SegmentKey segmentKey) {
        return level.isClientSide
                ? RailSegmentIndex.createSegment(level, segmentKey.startPos(), segmentKey.endPos())
                : RailNetworkRegistry.get(level).createSegment(segmentKey.startPos(), segmentKey.endPos());
    }

    private SignalAspect resolveRouteAspect(Level level, BlockPos signPos, boolean divergingSelected, boolean mustApplyOverride) {
        SignalEntry entry = getEntry(signPos);
        if (entry == null || level == null) {
            return null;
        }

        RailSegment railSegment = resolveSignalSegment(level, entry.segmentKey());
        if (railSegment == null) {
            return null;
        }

        SignalPathResult firstPath = buildPathToNextSignal(level, railSegment, entry.marker().distance(), entry.marker().forward(), signPos, divergingSelected);
        if (!firstPath.routeAvailable()) {
            return SignalAspect.RED;
        }

        if (mustApplyOverride && !firstPath.routeOverrideApplied()) {
            return firstPath.blocked() ? SignalAspect.RED : null;
        }

        SignalPathResult secondPath = buildSecondPath(level, firstPath);
        return evaluateAspect(level, firstPath, secondPath);
    }

    private SignalAspect evaluateAspect(Level level, SignalPathResult firstPath, SignalPathResult secondPath) {
        boolean firstPathReserved = ScenarioTrainInterlocking.hasReservedPath(level, segmentKeys(firstPath.ranges()));

        if (firstPath.marker() == null) {
            if (firstPath.blocked()) {
                return SignalAspect.RED;
            }

            return isOccupied(level, firstPath.ranges()) ? SignalAspect.RED : SignalAspect.GREEN;
        }

        if (isOccupied(level, firstPath.ranges())) {
            return SignalAspect.RED;
        }

        if (secondPath.blocked() || isOccupied(level, secondPath.ranges())) {
            return SignalAspect.YELLOW;
        }

        if (secondPath.marker() != null) {
            if (firstPathReserved && !ScenarioTrainInterlocking.hasReservedPath(level, segmentKeys(secondPath.ranges()))) {
                return SignalAspect.YELLOW;
            }
        }

        return SignalAspect.GREEN;
    }

    private SignalPathResult buildSecondPath(Level level, SignalPathResult firstPath) {
        if (firstPath.marker() == null || firstPath.railSegment() == null) {
            return new SignalPathResult(null, null, List.of(), false, Map.of(), false, true);
        }

        return buildPathToNextSignal(level, firstPath.railSegment(), firstPath.marker().distance(), firstPath.marker().forward(), firstPath.marker().signPos(), null);
    }

    public List<BlockPos> getSignalPositionsInArea(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        List<BlockPos> positions = new ArrayList<>();
        for (BlockPos signPos : markerBySignPos.keySet()) {
            if (signPos.getX() < minX || signPos.getX() > maxX) {
                continue;
            }

            if (signPos.getY() < minY || signPos.getY() > maxY) {
                continue;
            }

            if (signPos.getZ() < minZ || signPos.getZ() > maxZ) {
                continue;
            }

            positions.add(signPos);
        }

        return positions;
    }

    public @Nullable BlockPos findNextSignalPos(Level level, RailAnchor railAnchor, boolean increasingRawDistance) {
        if (level == null || railAnchor == null) {
            return null;
        }

        RailSegment railSegment = railAnchor.railSegment();
        SignalPathResult path = buildPathToNextSignalRaw(level, railSegment, railAnchor.distanceAlong(), increasingRawDistance, null, null, Double.POSITIVE_INFINITY);
        return path.marker() == null ? null : path.marker().signPos();
    }

    public @Nullable SignalDistance findNextSignalDistance(Level level, RailAnchor railAnchor, boolean increasingRawDistance) {
        SignalPathDistance pathDistance = findNextSignalPathDistance(level, railAnchor, increasingRawDistance, Double.POSITIVE_INFINITY);
        if (pathDistance == null) {
            return null;
        }

        SignalAspect aspect = getAspect(level, pathDistance.signPos());
        return new SignalDistance(pathDistance.signPos(), pathDistance.distanceMeters(), aspect);
    }

    public @Nullable SignalPathDistance findNextSignalPathDistance(Level level, RailAnchor railAnchor, boolean increasingRawDistance, double maxDistance) {
        if (level == null || railAnchor == null) {
            return null;
        }

        RailSegment railSegment = railAnchor.railSegment();
        SignalPathResult path = buildPathToNextSignalRaw(level, railSegment, railAnchor.distanceAlong(), increasingRawDistance, null, null, maxDistance);
        if (path.marker() == null) {
            return null;
        }

        double distanceMeters = distanceFromRanges(level, path.ranges());
        if (distanceMeters > maxDistance) {
            return null;
        }

        return new SignalPathDistance(path.marker().signPos(), distanceMeters);
    }

    public List<SignalDistance> findUpcomingSignals(Level level, RailAnchor railAnchor, boolean increasingRawDistance, int maxCount, double maxDistanceMeters) {
        List<SignalDistance> results = new ArrayList<>();
        if (level == null || railAnchor == null || maxCount <= 0 || maxDistanceMeters <= 0.0) {
            return results;
        }

        RailSegment railSegment = railAnchor.railSegment();
        double distanceAlong = railAnchor.distanceAlong();
        boolean direction = increasingRawDistance;
        BlockPos originSign = null;

        for (int signalIndex = 0; signalIndex < maxCount; signalIndex++) {
            SignalPathResult nextPath = buildPathToNextSignalRaw(level, railSegment, distanceAlong, direction, originSign, null, Double.POSITIVE_INFINITY);
            if (nextPath.marker() == null) {
                break;
            }

            double distanceMeters = distanceFromRanges(level, nextPath.ranges());
            if (distanceMeters > maxDistanceMeters + 1.0e-6) {
                break;
            }

            SignalAspect aspect = getAspect(level, nextPath.marker().signPos());
            results.add(new SignalDistance(nextPath.marker().signPos(), distanceMeters, aspect));

            RailSegment nextSegment = nextPath.railSegment();
            if (nextSegment == null) {
                break;
            }

            RailTrace railTrace = RailTrace.cached(nextSegment);
            double markerRawDistance = RailSegmentRegistry.denormalizeDistance(nextSegment, nextPath.marker().distance(), railTrace.length());

            boolean nextDirection = RailSegmentRegistry.normalizedDirection(nextSegment, nextPath.marker().forward());
            railSegment = nextSegment;
            distanceAlong = markerRawDistance;
            direction = nextDirection;
            originSign = nextPath.marker().signPos();
        }

        return results;
    }

    private void addMarker(RailSegment railSegment, SignalMarker marker) {
        SegmentKey segmentKey = SegmentKey.from(railSegment);

        List<SignalMarker> markers = markersBySegment.computeIfAbsent(segmentKey, key -> new ArrayList<>());
        markers.add(marker);
        markers.sort(Comparator.naturalOrder());

        segmentKeyBySignPos.put(marker.signPos(), segmentKey);
        markerBySignPos.put(marker.signPos(), marker);
        setDirty();
    }

    private @Nullable SignalEntry getEntry(BlockPos signPos) {
        SegmentKey segmentKey = segmentKeyBySignPos.get(signPos);
        SignalMarker marker = markerBySignPos.get(signPos);
        if (segmentKey == null || marker == null) {
            return null;
        }

        return new SignalEntry(segmentKey, marker);
    }

    private SignalPathResult buildPathToNextSignal(Level level, RailSegment railSegment, double normalizedDistance, boolean forwardNormalized, BlockPos originSign, Boolean firstJunctionDiverging) {
        RailTrace railTrace = RailTrace.cached(railSegment);
        double rawDistance = RailSegmentRegistry.denormalizeDistance(railSegment, normalizedDistance, railTrace.length());
        boolean increasingRawDistance = RailSegmentRegistry.normalizedDirection(railSegment, forwardNormalized);

        return buildPathToNextSignalRaw(level, railSegment, rawDistance, increasingRawDistance, originSign, firstJunctionDiverging, Double.POSITIVE_INFINITY);
    }

    private SignalPathResult buildPathToNextSignalRaw(Level level, RailSegment railSegment, double distanceAlong, boolean increasingRawDistance, BlockPos originSign, Boolean firstJunctionDiverging, double maxDistance) {
        double travelled = 0.0;
        List<SegmentRange> ranges = new ArrayList<>();
        Map<BlockPos, Boolean> junctionSelections = new HashMap<>();

        RailSegment currentSegment = railSegment;
        double currentDistance = distanceAlong;
        boolean currentDirection = increasingRawDistance;
        boolean blocked = true;
        boolean routeOverrideApplied = false;
        boolean routeAvailable = true;

        Set<SegmentVisit> visited = new HashSet<>();

        for (int hop = 0; hop < maxHops; hop++) {
            if (currentSegment == null) {
                break;
            }

            RailTrace railTrace = RailTrace.cached(currentSegment);
            double length = railTrace.length();

            SegmentKey segmentKey = SegmentKey.from(currentSegment);
            boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(currentSegment, currentDirection);
            double normalizedDistance = RailSegmentRegistry.normalizeDistance(currentSegment, currentDistance);

            SignalMarker marker = findNextMarkerOnSegment(segmentKey, normalizedDistance, forwardNormalized, originSign);
            if (marker != null) {
                ranges.add(new SegmentRange(segmentKey, normalizedDistance, marker.distance()));
                return new SignalPathResult(marker, currentSegment, ranges, false, Map.copyOf(junctionSelections), routeOverrideApplied, routeAvailable);
            }

            double endNormalized = forwardNormalized ? length : 0.0;
            ranges.add(new SegmentRange(segmentKey, normalizedDistance, endNormalized));
            if (Double.isFinite(maxDistance) && RailSegmentIndex.createSegment(level, segmentKey.startPos(), segmentKey.endPos()) != null) {
                travelled += Math.abs(endNormalized - normalizedDistance);
                if (travelled > maxDistance) {
                    break;
                }
            }

            if (!visited.add(new SegmentVisit(segmentKey, forwardNormalized))) {
                break;
            }

            BlockPos junctionPos = currentDirection ? currentSegment.endPos() : currentSegment.startPos();
            RailGeometry.RailSample exitSample = railTrace.sampleAtDistance(currentDirection ? length : 0.0);
            Vec3 exitTangent = exitSample.tangent();
            if (!currentDirection) {
                exitTangent = exitTangent.scale(-1.0);
            }

            BlockPos junctionAnchor = RailGraph.resolveJunctionAnchor(level, junctionPos, exitTangent);
            RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, junctionAnchor);
            if (junctionState != null) {
                junctionSelections.put(junctionAnchor, junctionState.divergingSelected());
            }

            Boolean divergingOverride = null;
            if (firstJunctionDiverging != null && !routeOverrideApplied && junctionState != null && RailGraph.isFacingJunction(level, junctionAnchor, currentSegment)) {
                divergingOverride = firstJunctionDiverging;
                routeOverrideApplied = true;
                if (divergingOverride != junctionState.divergingSelected()) {
                    return new SignalPathResult(null, currentSegment, ranges, true, Map.copyOf(junctionSelections), true, false);
                }
            }

            RailSegment nextSegment = RailGraph.chooseConnectionAtAnchor(level, junctionAnchor, currentSegment, exitTangent, divergingOverride);
            if (nextSegment == null) {
                if (divergingOverride != null) {
                    routeAvailable = false;
                    return new SignalPathResult(null, currentSegment, ranges, false, Map.copyOf(junctionSelections), routeOverrideApplied, routeAvailable);
                }

                List<RailSegment> junctionConnections = RailSegmentIndex.get(level).getSegments(level, junctionAnchor);
                blocked = junctionConnections.size() != 1 || currentSegment == null || !RailGraph.sameSegment(junctionConnections.get(0), currentSegment);
                break;
            }

            RailTrace nextTrace = RailTrace.cached(nextSegment);
            double startDistanceSqr = nextTrace.sampleAtDistance(0.0).position().distanceToSqr(exitSample.position());
            double endDistanceSqr = nextTrace.sampleAtDistance(nextTrace.length()).position().distanceToSqr(exitSample.position());
            if (Math.min(startDistanceSqr, endDistanceSqr) > connectionToleranceSqr) {
                blocked = true;
                break;
            }

            boolean entersAtStart = startDistanceSqr <= endDistanceSqr;

            currentSegment = nextSegment;
            currentDirection = entersAtStart;
            currentDistance = currentDirection ? 0.0 : nextTrace.length();
        }

        return new SignalPathResult(null, currentSegment, ranges, blocked, Map.copyOf(junctionSelections), routeOverrideApplied, routeAvailable);
    }

    private static boolean matchesJunctionState(Level level, SignalPathCache cachedPath) {
        return matchesJunctionState(level, cachedPath.firstPath()) && matchesJunctionState(level, cachedPath.secondPath());
    }

    private static boolean matchesJunctionState(Level level, SignalPathResult path) {
        if (level == null || path == null || path.junctionSelections().isEmpty()) {
            return true;
        }

        for (Map.Entry<BlockPos, Boolean> entry : path.junctionSelections().entrySet()) {
            RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, entry.getKey());
            if (junctionState == null || junctionState.divergingSelected() != entry.getValue()) {
                return false;
            }
        }

        return true;
    }

    private SignalMarker findNextMarkerOnSegment(SegmentKey segmentKey, double normalizedDistance, boolean forwardNormalized, BlockPos originSign) {
        List<SignalMarker> markers = markersBySegment.get(segmentKey);
        if (markers == null || markers.isEmpty()) {
            return null;
        }

        SignalMarker best = null;
        if (forwardNormalized) {
            for (SignalMarker marker : markers) {
                if (marker.forward() != forwardNormalized) {
                    continue;
                }

                if (originSign != null && marker.signPos().equals(originSign)) {
                    continue;
                }

                if (marker.distance() >= normalizedDistance - epsilon && (best == null || marker.distance() < best.distance())) {
                    best = marker;
                }
            }
        } else {
            for (SignalMarker marker : markers) {
                if (marker.forward() != forwardNormalized) {
                    continue;
                }

                if (originSign != null && marker.signPos().equals(originSign)) {
                    continue;
                }

                if (marker.distance() <= normalizedDistance + epsilon && (best == null || marker.distance() > best.distance())) {
                    best = marker;
                }
            }
        }

        return best;
    }

    public boolean isPathOccupied(Level level, List<PathSection> pathSections) {
        List<SegmentRange> ranges = new ArrayList<>();
        for (PathSection pathSection : pathSections) {
            RailSegment railSegment = pathSection.railSegment();
            double start = RailSegmentRegistry.normalizeDistance(railSegment, pathSection.startDistanceAlong());
            double end = RailSegmentRegistry.normalizeDistance(railSegment, pathSection.endDistanceAlong());
            ranges.add(new SegmentRange(SegmentKey.from(railSegment), start, end));
        }

        return isOccupied(level, ranges);
    }

    private boolean isOccupied(Level level, List<SegmentRange> ranges) {
        if (ranges.isEmpty()) {
            return false;
        }

        AABB aabb = buildBounds(level, ranges);
        if (aabb == null) {
            return false;
        }

        List<TrainBogieEntity> bogies = level.getEntitiesOfClass(TrainBogieEntity.class, aabb);
        for (TrainBogieEntity bogie : bogies) {
            RailAnchor railAnchor = bogie.getAnchor();
            if (railAnchor == null) {
                continue;
            }

            RailSegment railSegment = railAnchor.railSegment();
            SegmentKey segmentKey = SegmentKey.from(railSegment);
            double normalizedDistance = RailSegmentRegistry.normalizeDistance(railSegment, railAnchor.distanceAlong());

            for (SegmentRange range : ranges) {
                if (!range.segmentKey().equals(segmentKey)) {
                    continue;
                }

                double min = Math.min(range.min(), range.max());
                double max = Math.max(range.min(), range.max());
                if (normalizedDistance + epsilon >= min && normalizedDistance - epsilon <= max) {
                    return true;
                }
            }
        }

        return level instanceof ServerLevel serverLevel
                && TrainSnapshotRegistry.get(level).anyUnloaded(serverLevel, train -> occupies(level, ranges, train));
    }

    private boolean occupies(Level level, List<SegmentRange> ranges, Train train) {
        if (train.position() == null || train.railKey() == null || train.railKey().isEmpty()) {
            return false;
        }

        long railKey;
        try {
            railKey = Long.parseUnsignedLong(train.railKey());
        } catch (NumberFormatException ignored) {
            return false;
        }

        for (SegmentRange range : ranges) {
            SegmentKey key = range.segmentKey();
            if (RailSegmentIndex.pairKey(key.startPos(), key.endPos()) != railKey) {
                continue;
            }

            RailSegment segment = RailNetworkRegistry.get(level).createSegment(key.startPos(), key.endPos());
            if (segment == null) {
                continue;
            }

            RailTrace trace = RailTrace.cached(segment);
            double distance = trace.nearest(new Vec3(train.position().x(), train.position().y(), train.position().z())).bestDistanceAlong();
            if (RailSegmentRegistry.isFlipped(segment)) {
                distance = trace.length() - distance;
            }

            double halfLength = train.lengthMeters() * 0.5;
            if (distance + halfLength + epsilon >= Math.min(range.min(), range.max())
                    && distance - halfLength - epsilon <= Math.max(range.min(), range.max())) {
                return true;
            }
        }

        return false;
    }

    private static List<Long> segmentKeys(List<SegmentRange> ranges) {
        if (ranges.isEmpty()) {
            return List.of();
        }

        List<Long> segmentKeys = new ArrayList<>(ranges.size());
        Set<Long> seen = new HashSet<>();
        for (SegmentRange range : ranges) {
            long segmentKey = RailSegmentIndex.pairKey(range.segmentKey().startPos(), range.segmentKey().endPos());
            if (seen.add(segmentKey)) {
                segmentKeys.add(segmentKey);
            }
        }

        return List.copyOf(segmentKeys);
    }

    private AABB buildBounds(Level level, List<SegmentRange> ranges) {
        AABB bounds = null;
        Set<SegmentKey> seen = new HashSet<>();
        for (SegmentRange range : ranges) {
            if (!seen.add(range.segmentKey())) {
                continue;
            }

            RailSegment railSegment = RailSegmentIndex.createSegment(level, range.segmentKey().startPos(), range.segmentKey().endPos());
            if (railSegment == null) {
                continue;
            }

            AABB segmentBounds = segmentBounds(railSegment);
            bounds = bounds == null ? segmentBounds : bounds.minmax(segmentBounds);
        }

        return bounds == null ? null : bounds.inflate(2.0);
    }

    private AABB segmentBounds(RailSegment railSegment) {
        AABB bounds = boundsBySegment.get(railSegment);
        if (bounds != null) {
            return bounds;
        }

        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (Vec3 point : RailGeometry.samplePoints(railSegment, RailTrace.sampleCount(railSegment))) {
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            minZ = Math.min(minZ, point.z);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
            maxZ = Math.max(maxZ, point.z);
        }

        bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        if (boundsBySegment.size() >= 8192) {
            boundsBySegment.clear();
        }
        boundsBySegment.put(railSegment, bounds);
        return bounds;
    }

    private static double distanceFromRanges(Level level, List<SegmentRange> ranges) {
        double total = 0.0;

        for (SegmentRange range : ranges) {
            RailSegment railSegment = RailSegmentIndex.createSegment(level, range.segmentKey().startPos(), range.segmentKey().endPos());
            if (railSegment == null) {
                continue;
            }

            total += Math.abs(range.max() - range.min());
        }

        return total;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag markerList = new ListTag();

        for (Map.Entry<SegmentKey, List<SignalMarker>> entry : markersBySegment.entrySet()) {
            SegmentKey segmentKey = entry.getKey();

            for (SignalMarker marker : entry.getValue()) {
                CompoundTag markerTag = new CompoundTag();
                markerTag.putLong("StartPos", segmentKey.startPos().asLong());
                markerTag.putLong("EndPos", segmentKey.endPos().asLong());
                markerTag.putDouble("Distance", marker.distance());
                markerTag.putBoolean("Forward", marker.forward());
                markerTag.putLong("SignPos", marker.signPos().asLong());
                markerList.add(markerTag);
            }
        }

        tag.put("Markers", markerList);
        return tag;
    }

    private static RailSignalRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        RailSignalRegistry registry = new RailSignalRegistry();
        ListTag markerList = tag.getList("Markers", Tag.TAG_COMPOUND);

        for (int markerIndex = 0; markerIndex < markerList.size(); markerIndex++) {
            CompoundTag markerTag = markerList.getCompound(markerIndex);

            BlockPos startPos = BlockPos.of(markerTag.getLong("StartPos"));
            BlockPos endPos = BlockPos.of(markerTag.getLong("EndPos"));
            double distance = markerTag.getDouble("Distance");
            boolean forward = markerTag.getBoolean("Forward");
            BlockPos signPos = BlockPos.of(markerTag.getLong("SignPos"));

            SegmentKey segmentKey = SegmentKey.from(startPos, endPos);
            SignalMarker marker = new SignalMarker(distance, forward, signPos);

            registry.markersBySegment.computeIfAbsent(segmentKey, ignored -> new ArrayList<>()).add(marker);
            registry.segmentKeyBySignPos.put(signPos, segmentKey);
            registry.markerBySignPos.put(signPos, marker);
        }

        for (List<SignalMarker> markers : registry.markersBySegment.values()) {
            markers.sort(Comparator.naturalOrder());
        }

        return registry;
    }

    private record SegmentRange(SegmentKey segmentKey, double min, double max) {}
    private record SegmentVisit(SegmentKey segmentKey, boolean forward) {}
    private record SignalEntry(SegmentKey segmentKey, SignalMarker marker) {}
    private record SignalPathResult(SignalMarker marker, RailSegment railSegment, List<SegmentRange> ranges, boolean blocked, Map<BlockPos, Boolean> junctionSelections, boolean routeOverrideApplied, boolean routeAvailable) {}
    private record SignalPathCache(SignalPathResult firstPath, SignalPathResult secondPath, long railRevision) {}
    public record SignalRouteAspects(SignalAspect forwardAspect, SignalAspect divergingAspect) {}
    public record SignalPathDistance(BlockPos signPos, double distanceMeters) {}
    public record SignalDistance(BlockPos signPos, double distanceMeters, SignalAspect aspect) {}
    public record SignalMarkerState(BlockPos startPos, BlockPos endPos, double distance, boolean forward, BlockPos signPos) {}
}
