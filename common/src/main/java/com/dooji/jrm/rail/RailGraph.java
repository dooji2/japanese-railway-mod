package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RailGraph {
    private static final int junctionSearchRadius = 1;

    private RailGraph() {
    }

    public static List<RailSegment> getConnections(Level level, BlockPos nodePos, RailSegment ignoredSegment) {
        List<RailSegment> indexedConnections = level instanceof ServerLevel && nodePos != null
                ? RailNetworkRegistry.get(level).indexedConnections(level, nodePos, ignoredSegment)
                : getConnectionsNearbyFromIndex(level, nodePos, ignoredSegment);
        if (!indexedConnections.isEmpty()) {
            return indexedConnections;
        }

        List<RailSegment> connections = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int radius = junctionSearchRadius;

        for (int x = nodePos.getX() - radius; x <= nodePos.getX() + radius; x++) {
            for (int y = nodePos.getY() - radius; y <= nodePos.getY() + radius; y++) {
                for (int z = nodePos.getZ() - radius; z <= nodePos.getZ() + radius; z++) {
                    cursor.set(x, y, z);
                    BlockEntity blockEntity = level.getBlockEntity(cursor);
                    if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
                        continue;
                    }

                    boolean nodeCloseToJunction = cursor.distManhattan(nodePos) <= junctionSearchRadius;
                    for (BlockPos linkPos : railNode.getLinkPositions()) {
                        boolean linkCloseToJunction = linkPos.distManhattan(nodePos) <= junctionSearchRadius;
                        if (!nodeCloseToJunction && !linkCloseToJunction) {
                            continue;
                        }

                        RailSegment railSegment = buildSegment(level, cursor.immutable(), linkPos);
                        if (railSegment == null) {
                            continue;
                        }
                        if (ignoredSegment != null && sameSegment(railSegment, ignoredSegment)) {
                            continue;
                        }

                        long key = segmentKey(railSegment.startPos(), railSegment.endPos());
                        if (!seen.add(key)) {
                            continue;
                        }

                        connections.add(railSegment);
                    }
                }
            }
        }

        return connections;
    }

    public static List<RailSegment> getTrainConnections(Level level, BlockPos nodePos, RailSegment incoming) {
        List<RailSegment> connections = getConnections(level, nodePos, incoming);
        if (connections.size() < 2) {
            return connections;
        }

        Vec3 exitDirection = tangentAwayFromJunction(incoming, nodePos).scale(-1.0);
        BlockPos anchor = resolveJunctionAnchor(level, nodePos, exitDirection);
        if (RailNetworkRegistry.get(level).junctionState(level, anchor) == null) {
            return connections;
        }

        RailSegment falseSelection = chooseConnectionAtAnchor(level, anchor, incoming, exitDirection, Boolean.FALSE);
        RailSegment trueSelection = chooseConnectionAtAnchor(level, anchor, incoming, exitDirection, Boolean.TRUE);
        return connections.stream().filter(segment -> sameSegment(segment, falseSelection) || sameSegment(segment, trueSelection)).toList();
    }

    static List<RailSegment> getConnectionsNearbyFromIndex(Level level, BlockPos nodePos, RailSegment ignoredSegment) {
        if (level == null || nodePos == null) {
            return List.of();
        }

        List<RailSegment> connections = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int radius = junctionSearchRadius;
        for (int x = nodePos.getX() - radius; x <= nodePos.getX() + radius; x++) {
            for (int y = nodePos.getY() - radius; y <= nodePos.getY() + radius; y++) {
                for (int z = nodePos.getZ() - radius; z <= nodePos.getZ() + radius; z++) {
                    cursor.set(x, y, z);
                    if (cursor.distManhattan(nodePos) > junctionSearchRadius) {
                        continue;
                    }

                    for (RailSegment railSegment : RailSegmentIndex.get(level).getSegments(level, cursor)) {
                        if (ignoredSegment != null && sameSegment(railSegment, ignoredSegment)) {
                            continue;
                        }

                        boolean nodeCloseToJunction = railSegment.startPos().distManhattan(nodePos) <= junctionSearchRadius
                                || railSegment.endPos().distManhattan(nodePos) <= junctionSearchRadius;
                        if (!nodeCloseToJunction) {
                            continue;
                        }

                        long key = segmentKey(railSegment.startPos(), railSegment.endPos());
                        if (!seen.add(key)) {
                            continue;
                        }

                        connections.add(railSegment);
                    }
                }
            }
        }

        return connections;
    }

    public static RailSegment chooseConnection(Level level, BlockPos junction, RailSegment ignoredSegment, Vec3 exitDirection, Boolean divergingOverride) {
        return chooseConnectionAtAnchor(level, resolveJunctionAnchor(level, junction, exitDirection), ignoredSegment, exitDirection, divergingOverride);
    }

    public static RailSegment chooseConnectionAtAnchor(Level level, BlockPos junctionAnchor, RailSegment ignoredSegment, Vec3 exitDirection, Boolean divergingOverride) {
        List<RailSegment> allConnections = getConnections(level, junctionAnchor, null);
        List<RailSegment> connections = getConnections(level, junctionAnchor, ignoredSegment);

        if (connections.isEmpty() && ignoredSegment != null && allConnections.size() == 1 && sameSegment(allConnections.get(0), ignoredSegment)) {
            return null;
        }

        if (allConnections.isEmpty() && connections.isEmpty()) {
            return null;
        }

        RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, junctionAnchor);
        if (junctionState != null) {
            boolean divergingSelected = divergingOverride != null ? divergingOverride : junctionState.divergingSelected();
            JunctionChoice junctionChoice = junctionChoice(allConnections, junctionAnchor, junctionState.facing(), divergingSelected);
            RailSegment straight = junctionChoice.straight();
            RailSegment stem = junctionChoice.stem();
            RailSegment diverging = junctionChoice.diverging();
            RailSegment desired = junctionChoice.desired();

            if (ignoredSegment != null) {
                if (desired != null && sameSegment(ignoredSegment, desired)) {
                    return stem;
                }

                if (stem != null && sameSegment(ignoredSegment, stem)) {
                    return desired;
                }

                if (straight != null && sameSegment(ignoredSegment, straight)) {
                    if (!divergingSelected) {
                        return stem;
                    }

                    RailSegment best = null;
                    double bestAlignment = 0.05;
                    for (RailSegment candidate : connections) {
                        if (sameSegment(candidate, ignoredSegment) || sameSegment(candidate, stem)) {
                            continue;
                        }

                        Vec3 tangent = tangentAwayFromJunction(candidate, junctionAnchor);
                        double alignment = dot(exitDirection, tangent);
                        if (alignment > bestAlignment) {
                            bestAlignment = alignment;
                            best = candidate;
                        }
                    }

                    return best;
                }

                if (diverging != null && sameSegment(ignoredSegment, diverging)) {
                    return null;
                }
            }

            if (desired != null) {
                return desired;
            }
        }

        return chooseBestAlignment(connections.isEmpty() ? allConnections : connections, junctionAnchor, exitDirection);
    }

    public static RailSegment selectedJunctionConnection(Level level, BlockPos junction) {
        RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, junction);
        if (junctionState == null) {
            return null;
        }

        List<RailSegment> junctionConnections = getConnections(level, junctionState.nodePos(), null);
        return junctionChoice(junctionConnections, junctionState.nodePos(), junctionState.facing(), junctionState.divergingSelected()).desired();
    }

    public static boolean isFacingJunction(Level level, BlockPos junction, RailSegment currentSegment) {
        RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, junction);
        if (junctionState == null) {
            return false;
        }

        List<RailSegment> junctionConnections = getConnections(level, junctionState.nodePos(), null);
        JunctionChoice choice = junctionChoice(junctionConnections, junctionState.nodePos(), junctionState.facing(), junctionState.divergingSelected());
        return choice.straight() != null && choice.diverging() != null && sameSegment(currentSegment, choice.stem());
    }

    public static Boolean junctionSelectionAtAnchor(Level level, BlockPos junctionAnchor, Vec3 exitDirection, RailSegment currentSegment, RailSegment nextSegment) {
        RailNetworkRegistry.JunctionState junctionState = RailNetworkRegistry.get(level).junctionState(level, junctionAnchor);
        if (junctionState == null) {
            return null;
        }

        RailSegment falseSelection = chooseConnectionAtAnchor(level, junctionAnchor, currentSegment, exitDirection, Boolean.FALSE);
        if (sameSegment(nextSegment, falseSelection)) {
            return Boolean.FALSE;
        }

        RailSegment trueSelection = chooseConnectionAtAnchor(level, junctionAnchor, currentSegment, exitDirection, Boolean.TRUE);
        if (sameSegment(nextSegment, trueSelection)) {
            return Boolean.TRUE;
        }

        return null;
    }

    private static RailSegment buildSegment(Level level, BlockPos startPos, BlockPos endPos) {
        RailSegment railSegment = RailNetworkRegistry.get(level).createSegment(startPos, endPos);
        if (railSegment != null) {
            return railSegment;
        }

        BlockState startState = level.getBlockState(startPos);
        BlockState endState = level.getBlockState(endPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            return null;
        }

        BlockEntity startEntity = level.getBlockEntity(startPos);
        BlockEntity endEntity = level.getBlockEntity(endPos);
        if (!(startEntity instanceof RailNodeBlockEntity startNode) || !(endEntity instanceof RailNodeBlockEntity endNode)) {
            return null;
        }

        if (!startNode.hasLink(endPos) || !endNode.hasLink(startPos)) {
            return null;
        }

        Direction startFacing = startState.getValue(RailNodeBlock.facing);
        Direction endFacing = endState.getValue(RailNodeBlock.facing).getOpposite();
        return new RailSegment(startPos, endPos, startFacing, endFacing);
    }

    private static long segmentKey(BlockPos a, BlockPos b) {
        long aKey = a.asLong();
        long bKey = b.asLong();
        return aKey < bKey ? (aKey * 31L) ^ bKey : (bKey * 31L) ^ aKey;
    }

    private static RailSegment chooseBestAlignment(List<RailSegment> connections, BlockPos junction, Vec3 exitDirection) {
        RailSegment best = null;
        double bestAlignment = -Double.MAX_VALUE;
        for (RailSegment candidate : connections) {
            Vec3 tangent = tangentAwayFromJunction(candidate, junction);
            double alignment = dot(exitDirection, tangent);
            if (alignment > bestAlignment) {
                bestAlignment = alignment;
                best = candidate;
            }
        }

        return best;
    }

    private static Vec3 tangentAwayFromJunction(RailSegment railSegment, BlockPos junction) {
        RailTrace railTrace = RailTrace.cached(railSegment);
        double length = railTrace.length();
        boolean atStart = railSegment.startPos().distManhattan(junction) <= junctionSearchRadius;
        Vec3 tangent = railTrace.sampleAtDistance(atStart ? 0.0 : length).tangent();
        if (!atStart) {
            tangent = tangent.scale(-1.0);
        }

        return tangent;
    }

    public static BlockPos resolveJunctionAnchor(Level level, BlockPos junction, Vec3 exitDirection) {
        if (isJunctionAnchor(level, junction)) {
            return junction;
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        int bestDistance = Integer.MAX_VALUE;
        int radius = junctionSearchRadius;
        Vec3 normalizedExitDirection = exitDirection.lengthSqr() > 1.0e-9 ? exitDirection.normalize() : null;

        for (int x = junction.getX() - radius; x <= junction.getX() + radius; x++) {
            for (int y = junction.getY() - radius; y <= junction.getY() + radius; y++) {
                for (int z = junction.getZ() - radius; z <= junction.getZ() + radius; z++) {
                    cursor.set(x, y, z);
                    int distance = cursor.distManhattan(junction);
                    if (distance == 0 || distance >= bestDistance) {
                        continue;
                    }

                    if (normalizedExitDirection != null) {
                        Vec3 toCandidate = new Vec3(cursor.getX() - junction.getX(), cursor.getY() - junction.getY(), cursor.getZ() - junction.getZ());
                        if (normalizedExitDirection.dot(toCandidate.normalize()) < 0.35) {
                            continue;
                        }
                    }

                    if (isJunctionAnchor(level, cursor)) {
                        bestDistance = distance;
                        best = cursor.immutable();
                    }
                }
            }
        }

        return best != null ? best : junction;
    }

    private static boolean isJunctionAnchor(Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel && serverLevel.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
            return RailNetworkRegistry.get(level).hasIndexedJunction(pos);
        }

        if (!(level.getBlockEntity(pos) instanceof RailNodeBlockEntity node)) {
            return false;
        }

        BlockPos first = node.getLinkPosA();
        BlockPos second = node.getLinkPosB();
        return first != null && second != null && !first.equals(second);
    }

    private static RailSegment findMostAligned(List<RailSegment> connections, BlockPos junction, Vec3 axis) {
        RailSegment best = null;
        double bestAlignment = -Double.MAX_VALUE;
        for (RailSegment railSegment : connections) {
            Vec3 tangent = tangentAwayFromJunction(railSegment, junction);
            double alignment = dot(axis, tangent);
            if (alignment > bestAlignment) {
                bestAlignment = alignment;
                best = railSegment;
            }
        }

        return best;
    }

    private static RailSegment findLeastAligned(List<RailSegment> connections, BlockPos junction, Vec3 axis) {
        RailSegment best = null;
        double bestAlignment = Double.MAX_VALUE;
        for (RailSegment railSegment : connections) {
            Vec3 tangent = tangentAwayFromJunction(railSegment, junction);
            double alignment = dot(axis, tangent);
            if (alignment < bestAlignment) {
                bestAlignment = alignment;
                best = railSegment;
            }
        }

        return best;
    }

    private static RailSegment findOtherSegment(List<RailSegment> connections, RailSegment a, RailSegment b) {
        for (RailSegment railSegment : connections) {
            if (!sameSegment(railSegment, a) && !sameSegment(railSegment, b)) {
                return railSegment;
            }
        }

        return null;
    }

    public static boolean sameSegment(RailSegment a, RailSegment b) {
        if (a == null || b == null) {
            return false;
        }

        return (a.startPos().equals(b.startPos()) && a.endPos().equals(b.endPos())) || (a.startPos().equals(b.endPos()) && a.endPos().equals(b.startPos()));
    }

    private static double dot(Vec3 a, Vec3 b) {
        double aLength = a.length();
        double bLength = b.length();
        if (aLength < 1.0e-9 || bLength < 1.0e-9) {
            return 0.0;
        }
        
        return a.dot(b) / (aLength * bLength);
    }

    private static JunctionChoice junctionChoice(List<RailSegment> junctionConnections, BlockPos junctionAnchor, Direction facing, boolean divergingSelected) {
        if (junctionConnections.size() < 2) {
            return new JunctionChoice(null, null, null, null);
        }

        Vec3 axis = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        RailSegment straight = findMostAligned(junctionConnections, junctionAnchor, axis);
        RailSegment stem = findLeastAligned(junctionConnections, junctionAnchor, axis);
        RailSegment diverging = findOtherSegment(junctionConnections, straight, stem);
        return new JunctionChoice(straight, stem, diverging, divergingSelected ? diverging : straight);
    }

    private record JunctionChoice(RailSegment straight, RailSegment stem, RailSegment diverging, RailSegment desired) {}
}
