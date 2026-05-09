package com.dooji.jrm.client.script;

import com.dooji.jrm.client.render.RailWorldRenderer;
import com.dooji.jrm.network.ScriptRequestPayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class ScriptClientSync {
    private static final int minRailSubscriptionRadiusBlocks = 256;
    private static final int minRailSubscriptionHeightBlocks = 64;
    private static ResourceKey<Level> syncedDimension;
    private static int syncedLevelIdentity;

    private ScriptClientSync() {
    }

    public static void ensureSynced(Level level) {
        if (level == null || !level.isClientSide) {
            syncedDimension = null;
            syncedLevelIdentity = 0;
            return;
        }

        int levelIdentity = System.identityHashCode(level);
        if (levelIdentity == syncedLevelIdentity && level.dimension().equals(syncedDimension)) {
            return;
        }

        syncedDimension = level.dimension();
        syncedLevelIdentity = levelIdentity;
        Services.PLATFORM.sendToServer(new ScriptRequestPayload());
    }

    static void ensureRailSegments(Level level, Vec3 center, double radiusBlocks) {
        if (level == null || !level.isClientSide || center == null) {
            return;
        }

        int radius = Math.max(minRailSubscriptionRadiusBlocks, (int) Math.ceil(radiusBlocks));
        int heightRadius = Math.max(minRailSubscriptionHeightBlocks, radius / 4);
        BlockPos centerPos = BlockPos.containing(center);
        RailWorldRenderer.ensureSubscription(
                level,
                centerPos.getX() - radius,
                centerPos.getX() + radius,
                centerPos.getY() - heightRadius,
                centerPos.getY() + heightRadius,
                centerPos.getZ() - radius,
                centerPos.getZ() + radius
        );
    }
}
