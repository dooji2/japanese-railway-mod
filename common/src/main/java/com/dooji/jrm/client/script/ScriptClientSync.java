package com.dooji.jrm.client.script;

import com.dooji.jrm.network.ScriptRequestPayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

final class ScriptClientSync {
    private static ResourceKey<Level> syncedDimension;
    private static int syncedLevelIdentity;

    private ScriptClientSync() {
    }

    static void ensureSynced(Level level) {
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
}
