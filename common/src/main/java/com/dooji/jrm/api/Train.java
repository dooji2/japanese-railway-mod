package com.dooji.jrm.api;

import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record Train(
        UUID id,
        UUID consistId,
        ResourceLocation type,
        String railKey,
        double distanceMeters,
        double progress,
        Point position,
        Point direction,
        double speedMetersPerSecond,
        double lengthMeters,
        boolean locomotive
) {
}
