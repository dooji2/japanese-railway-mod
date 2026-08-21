package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RailQuery {
    private static final int maxSegmentSpan = 64;
    private static final double minTrackSpacing = 1.5;
    private static final double maxTrackSpacing = 5.5;
    private static final double minTrackAlignment = 0.96;
    private static final double maxTrackHeightDifference = 1.5;

    private RailQuery() {
    }

    public static RailHit findNearest(Level level, Vec3 target, int radiusXZ, int radiusY) {
        BlockPos origin = BlockPos.containing(target);
        int minX = origin.getX() - radiusXZ;
        int maxX = origin.getX() + radiusXZ;
        int minY = origin.getY() - radiusY;
        int maxY = origin.getY() + radiusY;
        int minZ = origin.getZ() - radiusXZ;
        int maxZ = origin.getZ() + radiusXZ;

        List<RailSegment> railSegments = collectSegments(level, minX, maxX, minY, maxY, minZ, maxZ);
        RailHit bestHit = null;

        for (RailSegment railSegment : railSegments) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            RailHit railHit = railTrace.nearest(target);
            if (bestHit == null || railHit.bestDistanceSquared() < bestHit.bestDistanceSquared()) {
                bestHit = railHit;
            }
        }

        return bestHit;
    }

    public static RailHit raycast(Level level, Vec3 origin, Vec3 direction, double maxDistance, double hitRadius) {
        if (direction.lengthSqr() < 1.0e-9) {
            return null;
        }

        Vec3 rayDirection = direction.normalize();
        double searchPadding = Math.max(96.0, hitRadius + maxSegmentSpan);
        Vec3 rayEnd = origin.add(rayDirection.scale(maxDistance));
        AABB aabb = new AABB(origin, rayEnd).inflate(searchPadding);
        int minX = Mth.floor(aabb.minX);
        int maxX = Mth.ceil(aabb.maxX);
        int minY = Mth.floor(aabb.minY);
        int maxY = Mth.ceil(aabb.maxY);
        int minZ = Mth.floor(aabb.minZ);
        int maxZ = Mth.ceil(aabb.maxZ);
        List<RailSegment> railSegments = collectSegments(level, minX, maxX, minY, maxY, minZ, maxZ);
        return raycast(railSegments, origin, rayDirection, maxDistance, hitRadius);
    }

    public static RailGroupHit raycastGroup(Level level, Vec3 origin, Vec3 direction, double maxDistance, double hitRadius, int trackCount) {
        Vec3 rayDirection = direction.normalize();
        double searchPadding = trackCount == 1 ? hitRadius : hitRadius + (trackCount - 1) * maxTrackSpacing * 0.5 + maxTrackHeightDifference;
        RailHit seedHit = raycast(level, origin, rayDirection, maxDistance, searchPadding);
        if (seedHit == null) {
            return null;
        }

        RailCandidate seedCandidate = buildCandidate(seedHit, null);
        if (seedCandidate == null) {
            return null;
        }

        if (trackCount == 1) {
            double rayDistance = Mth.clamp(seedCandidate.position().subtract(origin).dot(rayDirection), 0.0, maxDistance);
            return new RailGroupHit(seedCandidate.position(), seedCandidate.tangent(), rayDistance, seedHit.bestDistanceSquared(), List.of(seedHit));
        }

        double searchRadius = (trackCount - 1) * maxTrackSpacing + maxTrackHeightDifference;
        List<RailHit> nearbyHits = RailSegmentIndex.get(level).findWithin(level, seedCandidate.position(), searchRadius);
        List<RailCandidate> candidates = new ArrayList<>();
        for (RailHit railHit : nearbyHits) {
            RailCandidate candidate = buildCandidate(railHit, seedCandidate.tangent());
            if (candidate == null || seedCandidate.tangent().dot(candidate.tangent()) < minTrackAlignment) {
                continue;
            }

            candidates.add(candidate);
        }

        Vec3 side = new Vec3(-seedCandidate.tangent().z, 0.0, seedCandidate.tangent().x);
        candidates.sort(Comparator.comparingDouble(candidate -> candidate.position().subtract(seedCandidate.position()).dot(side)));

        RailGroupHit bestHit = null;
        for (int startIndex = 0; startIndex <= candidates.size() - trackCount; startIndex++) {
            RailGroupHit groupHit = buildGroupHit(candidates.subList(startIndex, startIndex + trackCount), side, origin, rayDirection, maxDistance, hitRadius);
            if (groupHit == null || bestHit != null && groupHit.rayDistance() > bestHit.rayDistance() + 1.0e-9) {
                continue;
            }

            if (bestHit != null && Math.abs(groupHit.rayDistance() - bestHit.rayDistance()) <= 1.0e-9 && groupHit.distanceSquared() >= bestHit.distanceSquared()) {
                continue;
            }

            bestHit = groupHit;
        }

        return bestHit;
    }

    public static RailHit raycast(Iterable<RailSegment> railSegments, Vec3 origin, Vec3 direction, double maxDistance, double hitRadius) {
        if (direction.lengthSqr() < 1.0e-9) {
            return null;
        }

        RailHit bestHit = null;
        Vec3 rayDirection = direction.normalize();
        double bestRayDistance = maxDistance + 1.0;
        double bestDistanceSquared = Double.MAX_VALUE;
        double hitRadiusSquared = hitRadius * hitRadius;

        for (RailSegment railSegment : railSegments) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            Vec3[] points = railTrace.points();
            double[] distances = railTrace.distances();

            for (int i = 0; i < points.length - 1; i++) {
                Vec3 segmentStart = points[i];
                Vec3 segmentEnd = points[i + 1];

                Vec3 segmentVector = segmentEnd.subtract(segmentStart);
                double segmentLengthSquared = segmentVector.lengthSqr();
                if (segmentLengthSquared < 1.0e-9) {
                    continue;
                }

                Vec3 startToOrigin = origin.subtract(segmentStart);

                double rayDotSegment = rayDirection.dot(segmentVector);
                double rayDotOrigin = rayDirection.dot(startToOrigin);
                double segmentDotOrigin = segmentVector.dot(startToOrigin);

                double divisor = segmentLengthSquared - rayDotSegment * rayDotSegment;
                double segmentAlpha;
                if (Math.abs(divisor) > 1.0e-9) {
                    segmentAlpha = (segmentDotOrigin - rayDotOrigin * rayDotSegment) / divisor;
                } else {
                    segmentAlpha = segmentDotOrigin / segmentLengthSquared;
                }

                segmentAlpha = Mth.clamp(segmentAlpha, 0.0, 1.0);

                double rayDistance = -rayDotOrigin + segmentAlpha * rayDotSegment;
                if (rayDistance < 0.0) {
                    rayDistance = 0.0;
                    segmentAlpha = Mth.clamp(origin.subtract(segmentStart).dot(segmentVector) / segmentLengthSquared, 0.0, 1.0);
                }

                if (rayDistance > maxDistance) {
                    continue;
                }

                Vec3 closestOnRay = origin.add(rayDirection.scale(rayDistance));
                Vec3 closestOnSegment = segmentStart.add(segmentVector.scale(segmentAlpha));
                double distanceSquared = closestOnRay.distanceToSqr(closestOnSegment);

                if (distanceSquared > hitRadiusSquared) {
                    continue;
                }

                if (rayDistance > bestRayDistance + 1.0e-9) {
                    continue;
                }

                if (Math.abs(rayDistance - bestRayDistance) <= 1.0e-9 && distanceSquared >= bestDistanceSquared) {
                    continue;
                }

                double segmentLength = Math.sqrt(segmentLengthSquared);
                double distanceAlong = distances[i] + segmentLength * segmentAlpha;
                double progress = railTrace.progressAtDistance(distanceAlong);

                bestRayDistance = rayDistance;
                bestDistanceSquared = distanceSquared;
                bestHit = new RailHit(railSegment, progress, distanceAlong, distanceSquared, railTrace.length());
            }
        }

        return bestHit;
    }

    private static RailCandidate buildCandidate(RailHit railHit, Vec3 referenceTangent) {
        RailTrace railTrace = RailTrace.build(railHit.railSegment(), RailTrace.sampleCount(railHit.railSegment()));
        RailGeometry.RailSample railSample = railTrace.sampleAtDistance(railHit.bestDistanceAlong());
        Vec3 tangent = new Vec3(railSample.tangent().x, 0.0, railSample.tangent().z);
        if (tangent.lengthSqr() < 1.0e-9) {
            return null;
        }

        tangent = tangent.normalize();
        if (referenceTangent != null && tangent.dot(referenceTangent) < 0.0) {
            tangent = tangent.scale(-1.0);
        }

        return new RailCandidate(railHit, railSample.position(), tangent);
    }

    private static RailGroupHit buildGroupHit(List<RailCandidate> candidates, Vec3 side, Vec3 origin, Vec3 rayDirection, double maxDistance, double hitRadius) {
        Vec3 position = Vec3.ZERO;
        Vec3 tangent = Vec3.ZERO;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int candidateIndex = 0; candidateIndex < candidates.size(); candidateIndex++) {
            RailCandidate candidate = candidates.get(candidateIndex);
            position = position.add(candidate.position());
            tangent = tangent.add(candidate.tangent());
            minY = Math.min(minY, candidate.position().y);
            maxY = Math.max(maxY, candidate.position().y);
            for (int otherIndex = candidateIndex + 1; otherIndex < candidates.size(); otherIndex++) {
                if (candidate.tangent().dot(candidates.get(otherIndex).tangent()) < minTrackAlignment) {
                    return null;
                }
            }

            if (candidateIndex == 0) {
                continue;
            }

            Vec3 previousPosition = candidates.get(candidateIndex - 1).position();
            double dx = candidate.position().x - previousPosition.x;
            double dz = candidate.position().z - previousPosition.z;
            double spacing = Math.sqrt(dx * dx + dz * dz);
            double lateralSpacing = Math.abs(candidate.position().subtract(previousPosition).dot(side));
            if (lateralSpacing < minTrackSpacing || spacing > maxTrackSpacing) {
                return null;
            }
        }

        position = position.scale(1.0 / candidates.size());
        if (maxY - minY > maxTrackHeightDifference) {
            return null;
        }

        tangent = tangent.normalize();
        double rayDistance = position.subtract(origin).dot(rayDirection);
        double distanceSquared = origin.add(rayDirection.scale(rayDistance)).distanceToSqr(position);
        if (rayDistance < 0.0 || rayDistance > maxDistance || distanceSquared > hitRadius * hitRadius) {
            return null;
        }

        return new RailGroupHit(position, tangent, rayDistance, distanceSquared, candidates.stream().map(RailCandidate::railHit).toList());
    }

    private static List<RailSegment> collectSegments(Level level, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        List<RailSegment> syncedSegments = RailClientSegmentCache.collectSegments(level, minX, maxX, minY, maxY, minZ, maxZ);
        if (!syncedSegments.isEmpty()) {
            return List.copyOf(syncedSegments);
        }

        List<RailSegment> networkSegments = RailNetworkRegistry.get(level).getSegments(minX, maxX, minY, maxY, minZ, maxZ);
        if (!networkSegments.isEmpty()) {
            return networkSegments;
        }

        if (level.isClientSide) {
            return List.of();
        }

        List<RailSegment> railSegments = new ArrayList<>();
        Set<Long> visitedPairs = new HashSet<>();

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    if (!(level.getBlockState(cursor).getBlock() instanceof RailNodeBlock)) {
                        continue;
                    }

                    BlockEntity blockEntity = level.getBlockEntity(cursor);
                    if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
                        continue;
                    }

                    BlockPos startPos = cursor.immutable();
                    for (BlockPos endPos : railNode.getLinkPositions()) {
                        if (!(level.getBlockState(endPos).getBlock() instanceof RailNodeBlock)) {
                            continue;
                        }

                        BlockEntity otherEntity = level.getBlockEntity(endPos);
                        if (!(otherEntity instanceof RailNodeBlockEntity otherNode)) {
                            continue;
                        }
                        
                        if (!otherNode.hasLink(startPos)) {
                            continue;
                        }

                        long pairKey = RailSegmentIndex.pairKey(startPos, endPos);
                        if (!visitedPairs.add(pairKey)) {
                            continue;
                        }

                        RailSegment railSegment = RailSegmentIndex.createSegment(level, startPos, endPos);
                        if (railSegment != null) {
                            railSegments.add(railSegment);
                        }
                    }
                }
            }
        }

        return railSegments;
    }

    private record RailCandidate(RailHit railHit, Vec3 position, Vec3 tangent) {}
    public record RailGroupHit(Vec3 position, Vec3 tangent, double rayDistance, double distanceSquared, List<RailHit> railHits) {}
}
