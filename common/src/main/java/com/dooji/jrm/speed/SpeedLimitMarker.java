package com.dooji.jrm.speed;

import net.minecraft.core.BlockPos;

public record SpeedLimitMarker(double distance, int speedLimit, int direction, BlockPos signPos) implements Comparable<SpeedLimitMarker> {
    public static final int directionBoth = -1;
    public static final int directionBackward = 0;
    public static final int directionForward = 1;

    @Override
    public int compareTo(SpeedLimitMarker other) {
        return Double.compare(distance, other.distance);
    }
}
