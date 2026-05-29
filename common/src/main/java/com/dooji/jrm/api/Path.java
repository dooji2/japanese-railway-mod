package com.dooji.jrm.api;

import net.minecraft.core.BlockPos;

public record Path(String railKey, BlockPos startPos, BlockPos endPos, double fromMeters, double toMeters) {
}
