package com.dooji.jrm.api;

import net.minecraft.core.BlockPos;

public record RailPoint(String railKey, BlockPos startPos, BlockPos endPos, double distanceMeters, double progress, Point position) {
}
