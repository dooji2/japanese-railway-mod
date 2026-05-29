package com.dooji.jrm.api;

import net.minecraft.core.BlockPos;

import java.util.List;

public record Rail(String key, BlockPos startPos, BlockPos endPos, List<Point> polyline, double lengthMeters) {
}
