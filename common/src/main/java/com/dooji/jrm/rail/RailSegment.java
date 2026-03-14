package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public record RailSegment(BlockPos startPos, BlockPos endPos, Direction startFacing, Direction endFacing) {}
