package com.dooji.jrm.client.sound;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class RailCrossingSoundManager {
    private static final ResourceLocation crossingSound = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "railway_crossing");
    private static final int staleTicks = 40;
    private static final Map<BlockPos, ActiveSound> active = new HashMap<>();

    public static void updateForRender(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || !level.isClientSide) {
            return;
        }

        BlockPos blockPos = blockEntity.getBlockPos();
        if (!blockEntity.isCrossingActive()) {
            stop(blockPos);
            return;
        }

        ActiveSound sound = active.get(blockPos);
        if (sound == null) {
            sound = new ActiveSound();
            active.put(blockPos, sound);
            sound.start();
        }

        sound.update(blockPos, level.getGameTime());
    }

    public static void onClientTick(Minecraft client) {
        Level level = client.level;
        if (level == null) {
            stopAll();
            return;
        }

        long now = level.getGameTime();
        Iterator<Map.Entry<BlockPos, ActiveSound>> activeSoundIterator = active.entrySet().iterator();
        while (activeSoundIterator.hasNext()) {
            Map.Entry<BlockPos, ActiveSound> entry = activeSoundIterator.next();
            if (now - entry.getValue().lastSeenTick > staleTicks) {
                entry.getValue().stop();
                activeSoundIterator.remove();
            }
        }
    }

    private static void stop(BlockPos blockPos) {
        ActiveSound sound = active.remove(blockPos);
        if (sound != null) {
            sound.stop();
        }
    }

    public static void stopAll() {
        for (ActiveSound sound : active.values()) {
            sound.stop();
        }

        active.clear();
    }

    private static class ActiveSound {
        private TrainLoopingSound sound;
        private long lastSeenTick;

        private void start() {
            Minecraft client = Minecraft.getInstance();
            sound = new TrainLoopingSound(crossingSound);
            client.getSoundManager().play(sound);
        }

        private void update(BlockPos blockPos, long tick) {
            if (sound != null) {
                sound.update(JRMClientConfig.railwayCrossingVolume(), 1.0f, blockPos.getX() + 0.5, blockPos.getY() + 0.5, blockPos.getZ() + 0.5);
            }
            
            lastSeenTick = tick;
        }

        private void stop() {
            if (sound != null) {
                sound.stopLoop();
                sound = null;
            }
        }
    }
}
