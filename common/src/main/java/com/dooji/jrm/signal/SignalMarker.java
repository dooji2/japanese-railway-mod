package com.dooji.jrm.signal;

import net.minecraft.core.BlockPos;

public record SignalMarker(double distance, boolean forward, BlockPos signPos) implements Comparable<SignalMarker> {
    @Override
    public int compareTo(SignalMarker other) {
        return Double.compare(distance, other.distance);
    }
}
