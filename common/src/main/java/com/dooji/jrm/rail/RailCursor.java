package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class RailCursor {
    private static final double connectionToleranceSqr = 1.0e-4;

    private final Level level;
    private RailSegment railSegment;
    private RailTrace railTrace;
    private double distanceAlong;
    private double motionDirection;
    private boolean blocked;

    public RailCursor(Level level, RailSegment railSegment, double distanceAlong, double direction) {
        this.level = level;
        this.railSegment = railSegment;
        this.distanceAlong = distanceAlong;
        this.motionDirection = direction;
        rebuildTrace();
    }

    public double move(double delta) {
        return move(delta, null);
    }

    public double move(double delta, RailMovement railMovement) {
        if (railSegment == null || railTrace == null) {
            return 0.0;
        }

        blocked = false;
        double remainingDistance = delta;
        int transitionCount = 0;
        boolean enteredSegment = false;
        while (Math.abs(remainingDistance) > 1e-6 && transitionCount++ < 8) {
            double length = railTrace.length();
            double step = remainingDistance * motionDirection;
            boolean movingTowardSegmentEnd = step > 0.0;
            double distanceToEdge = movingTowardSegmentEnd ? (length - distanceAlong) : distanceAlong;
            if (Math.abs(step) <= distanceToEdge + 1e-9) {
                if (railMovement != null) {
                    railMovement.onPass(railSegment, distanceAlong, distanceAlong + step, enteredSegment);
                }

                distanceAlong += step;
                return delta;
            }

            double nextDistance = movingTowardSegmentEnd ? length : 0.0;
            if (railMovement != null && distanceToEdge > 1.0e-9) {
                railMovement.onPass(railSegment, distanceAlong, nextDistance, enteredSegment);
            }

            distanceAlong = nextDistance;
            remainingDistance -= Math.copySign(distanceToEdge, remainingDistance);

            BlockPos junction = movingTowardSegmentEnd ? railSegment.endPos() : railSegment.startPos();
            RailGeometry.RailSample exitSample = railTrace.sampleAtDistance(movingTowardSegmentEnd ? length : 0.0);
            Vec3 exitPosition = exitSample.position();
            Vec3 exitTangent = exitSample.tangent();
            if (!movingTowardSegmentEnd) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junction, railSegment, exitTangent, null);
            if (nextSegment == null) {
                distanceAlong = Mth.clamp(distanceAlong, 0.0, length);
                blocked = true;
                break;
            }

            RailTrace nextTrace = RailTrace.cached(nextSegment);
            double startDistanceSqr = nextTrace.sampleAtDistance(0.0).position().distanceToSqr(exitPosition);
            double endDistanceSqr = nextTrace.sampleAtDistance(nextTrace.length()).position().distanceToSqr(exitPosition);
            boolean entersNextSegmentAtStart = startDistanceSqr <= endDistanceSqr;
            if (Math.min(startDistanceSqr, endDistanceSqr) > connectionToleranceSqr) {
                distanceAlong = Mth.clamp(distanceAlong, 0.0, length);
                blocked = true;
                break;
            }

            railSegment = nextSegment;
            railTrace = nextTrace;

            if (movingTowardSegmentEnd != entersNextSegmentAtStart) {
                motionDirection = -motionDirection;
            }

            distanceAlong = entersNextSegmentAtStart ? 0.0 : railTrace.length();
            enteredSegment = true;
        }

        return delta - remainingDistance;
    }

    private void rebuildTrace() {
        if (railSegment == null) {
            railTrace = null;
            return;
        }
        
        railTrace = RailTrace.cached(railSegment);
        distanceAlong = Mth.clamp(distanceAlong, 0.0, railTrace.length());
    }

    public RailAnchor toAnchor() {
        return new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distanceAlong);
    }

    public RailSegment segment() {
        return railSegment;
    }

    public double distanceAlong() {
        return distanceAlong;
    }

    public double direction() {
        return motionDirection;
    }

    public Vec3 tangent() {
        return railTrace == null ? Vec3.ZERO : railTrace.sampleAtDistance(distanceAlong).tangent();
    }

    public boolean isBlocked() {
        return blocked;
    }

    public interface RailMovement {
        void onPass(RailSegment railSegment, double fromDistance, double toDistance, boolean enteredSegment);
    }
}
