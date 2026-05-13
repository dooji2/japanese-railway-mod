package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RailQuery {
    private static final int maxSegmentSpan = 64;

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
}
