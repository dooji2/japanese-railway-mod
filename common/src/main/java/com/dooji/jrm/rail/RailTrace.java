package com.dooji.jrm.rail;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;

public final class RailTrace {
    private static final ThreadLocal<LinkedHashMap<RailSegment, RailTrace>> tracesBySegment = ThreadLocal.withInitial(LinkedHashMap::new);
    private final RailSegment railSegment;
    private final double[] progressValues;
    private final Vec3[] points;
    private final Vec3[] tangents;
    private final double[] distances;
    private final double length;

    public RailTrace(RailSegment railSegment, double[] progressValues, Vec3[] points, Vec3[] tangents, double[] distances, double length) {
        this.railSegment = railSegment;
        this.progressValues = progressValues;
        this.points = points;
        this.tangents = tangents;
        this.distances = distances;
        this.length = length;
    }

    public static RailTrace cached(RailSegment railSegment) {
        LinkedHashMap<RailSegment, RailTrace> cache = tracesBySegment.get();
        RailTrace trace = cache.get(railSegment);
        if (trace != null) {
            return trace;
        }

        trace = build(railSegment, sampleCount(railSegment));
        if (cache.size() >= 4096) {
            cache.pollFirstEntry();
        }

        cache.put(railSegment, trace);
        return trace;
    }

    public static RailTrace build(RailSegment railSegment, int sampleCount) {
        sampleCount = Math.max(2, sampleCount);

        double[] progressValues = new double[sampleCount + 1];
        Vec3[] points = new Vec3[sampleCount + 1];
        Vec3[] tangents = new Vec3[sampleCount + 1];
        double[] distances = new double[sampleCount + 1];
        List<Vec3> sampledPoints = RailGeometry.samplePoints(railSegment, sampleCount);

        for (int i = 0; i <= sampleCount; i++) {
            double progress = (double) i / sampleCount;
            progressValues[i] = progress;
            points[i] = sampledPoints.get(i);

            if (i > 0) {
                distances[i] = distances[i - 1] + points[i].distanceTo(points[i - 1]);
            }
        }

        for (int i = 0; i <= sampleCount; i++) {
            Vec3 previous = points[Math.max(0, i - 1)];
            Vec3 next = points[Math.min(sampleCount, i + 1)];
            Vec3 direction = next.subtract(previous);

            if (direction.lengthSqr() > 1.0e-9) {
                tangents[i] = direction.normalize();
            } else {
                tangents[i] = new Vec3(0.0, 1.0, 0.0);
            }
        }

        double length = distances[sampleCount];
        return new RailTrace(railSegment, progressValues, points, tangents, distances, length);
    }

    public Vec3 pointAtDistance(double distance) {
        return sampleAtDistance(distance).position();
    }

    public RailGeometry.RailSample sampleAtDistance(double distance) {
        if (length < 1.0e-9) {
            return new RailGeometry.RailSample(points[0], tangents[0]);
        }

        distance = Mth.clamp(distance, 0.0, length);

        Vec3 position = null;
        Vec3 tangent = null;

        for (int i = 0; i < distances.length - 1; i++) {
            if (distance >= distances[i] && distance <= distances[i + 1]) {
                double segmentLength = distances[i + 1] - distances[i];
                double alpha = segmentLength <= 1.0e-9 ? 0.0 : (distance - distances[i]) / segmentLength;

                position = points[i].add(points[i + 1].subtract(points[i]).scale(alpha));

                double averageStep = length / Math.max(1.0, points.length - 1);
                double step = Math.max(1.0e-3, averageStep * 0.5);

                Vec3 p0 = interpolatePosition(Math.max(0.0, distance - step));
                Vec3 p1 = interpolatePosition(Math.min(length, distance + step));
                tangent = p1.subtract(p0);

                if (tangent.lengthSqr() > 1.0e-9) {
                    tangent = tangent.normalize();
                } else {
                    tangent = tangents[i];
                }

                break;
            }
        }

        if (position == null) {
            position = points[points.length - 1];
        }

        if (tangent == null) {
            tangent = tangents[tangents.length - 1];
        }

        return new RailGeometry.RailSample(position, tangent);
    }

    public RailGeometry.RailSample sampleAtDistance(double distance, RailGeometry.RailCant railCant) {
        if (railCant.isFlat() || length <= 1.0e-6) {
            return sampleAtDistance(distance);
        }

        distance = Mth.clamp(distance, 0.0, length);
        RailGeometry.RailSample sample = sampleAtDistance(distance);
        double cant = railCant.target();
        if (cant == 0.0) {
            if (railCant.start() != 0.0 && railCant.end() != 0.0 && Math.abs(railCant.start()) + Math.abs(railCant.end()) > length * RailGeometry.cantRate) {
                cant = Mth.lerp(distance / length, railCant.start(), railCant.end());
            } else {
                double startCant = Math.copySign(Math.max(0.0, Math.abs(railCant.start()) - distance * RailGeometry.cantRate), railCant.start());
                double endCant = Math.copySign(Math.max(0.0, Math.abs(railCant.end()) - (length - distance) * RailGeometry.cantRate), railCant.end());
                cant = startCant;
                if (Math.abs(endCant) > Math.abs(startCant)) {
                    cant = endCant;
                }
            }
        }

        return new RailGeometry.RailSample(
                sample.position().add(0.0, Math.abs(cant) / 2000.0, 0.0),
                sample.tangent(),
                (float) Math.asin(Mth.clamp(cant / (railCant.gauge() * 1000.0), -1.0, 1.0))
        );
    }

    public double progressAtDistance(double distance) {
        if (length <= 1.0e-6) {
            return 0.0;
        }

        distance = Mth.clamp(distance, 0.0, length);

        for (int i = 0; i < distances.length - 1; i++) {
            if (distance >= distances[i] && distance <= distances[i + 1]) {
                double segmentLength = distances[i + 1] - distances[i];
                double alpha = segmentLength <= 1.0e-9 ? 0.0 : (distance - distances[i]) / segmentLength;
                return Mth.lerp(alpha, progressValues[i], progressValues[i + 1]);
            }
        }

        return progressValues[progressValues.length - 1];
    }

    public RailHit nearest(Vec3 target) {
        double bestDistanceSquared = Double.MAX_VALUE;
        double bestProgress = 0.0;
        double bestDistanceAlong = 0.0;

        for (int i = 0; i < points.length - 1; i++) {
            Vec3 a = points[i];
            Vec3 b = points[i + 1];
            Vec3 ab = b.subtract(a);

            double abLengthSquared = ab.lengthSqr();
            double alpha = 0.0;
            if (abLengthSquared > 1.0e-9) {
                Vec3 ap = target.subtract(a);
                alpha = Mth.clamp(ap.dot(ab) / abLengthSquared, 0.0, 1.0);
            }

            Vec3 projected = a.add(ab.scale(alpha));
            double distanceSquared = projected.distanceToSqr(target);

            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                bestProgress = Mth.lerp(alpha, progressValues[i], progressValues[i + 1]);
                bestDistanceAlong = distances[i] + ab.length() * alpha;
            }
        }

        return new RailHit(railSegment, bestProgress, bestDistanceAlong, bestDistanceSquared, length);
    }

    private Vec3 interpolatePosition(double distance) {
        distance = Mth.clamp(distance, 0.0, length);

        for (int i = 0; i < distances.length - 1; i++) {
            if (distance >= distances[i] && distance <= distances[i + 1]) {
                double segmentLength = distances[i + 1] - distances[i];
                double alpha = segmentLength <= 1.0e-9 ? 0.0 : (distance - distances[i]) / segmentLength;
                return points[i].add(points[i + 1].subtract(points[i]).scale(alpha));
            }
        }

        return points[points.length - 1];
    }

    public static int sampleCount(RailSegment railSegment) {
        double distance = Math.sqrt(railSegment.startPos().distSqr(railSegment.endPos())) + 1.0;
        return Mth.clamp((int) (distance * 24.0), 32, 512);
    }

    public RailSegment railSegment() {
        return railSegment;
    }

    public double length() {
        return length;
    }

    public Vec3[] points() {
        return points;
    }

    public double[] distances() {
        return distances;
    }
}
