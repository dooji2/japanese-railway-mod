package com.dooji.jrm.rail;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class RailCursor {
    private static final int junctionSearchRadius = 1;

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

    public void move(double delta) {
        if (railSegment == null || railTrace == null) {
            return;
        }

        blocked = false;
        double remainingDistance = delta;
        int transitionCount = 0;
        while (Math.abs(remainingDistance) > 1e-6 && transitionCount++ < 8) {
            double length = railTrace.length();
            double step = remainingDistance * motionDirection;
            boolean movingTowardSegmentEnd = step > 0.0;
            double distanceToEdge = movingTowardSegmentEnd ? (length - distanceAlong) : distanceAlong;
            if (Math.abs(step) <= distanceToEdge + 1e-9) {
                distanceAlong += step;
                return;
            }

            distanceAlong = movingTowardSegmentEnd ? length : 0.0;
            remainingDistance -= Math.copySign(distanceToEdge, remainingDistance);

            BlockPos junction = movingTowardSegmentEnd ? railSegment.endPos() : railSegment.startPos();
            Vec3 exitTangent = railTrace.sampleAtDistance(movingTowardSegmentEnd ? length : 0.0).tangent();
            if (!movingTowardSegmentEnd) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, junction, railSegment, exitTangent);
            if (nextSegment == null) {
                distanceAlong = Mth.clamp(distanceAlong, 0.0, length);
                blocked = true;
                return;
            }

            boolean entersNextSegmentAtStart = nextSegment.startPos().distManhattan(junction) <= junctionSearchRadius;
            railSegment = nextSegment;

            rebuildTrace();
            if (movingTowardSegmentEnd != entersNextSegmentAtStart) {
                motionDirection = -motionDirection;
            }

            distanceAlong = entersNextSegmentAtStart ? 0.0 : railTrace.length();
        }
    }

    private void rebuildTrace() {
        if (railSegment == null) {
            railTrace = null;
            return;
        }
        
        railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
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

    public boolean isBlocked() {
        return blocked;
    }
}
