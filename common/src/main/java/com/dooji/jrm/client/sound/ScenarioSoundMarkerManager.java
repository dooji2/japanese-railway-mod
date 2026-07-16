package com.dooji.jrm.client.sound;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.scenario.ScenarioSoundMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioSoundMarkerRegistry.SoundMarker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class ScenarioSoundMarkerManager {
    private static final Map<Integer, ActiveSound> soundsByMarkerId = new HashMap<>();

    public static void onClientTick(Minecraft client) {
        Level level = client.level;
        if (level == null || client.player == null) {
            stopAll();
            return;
        }

        List<SoundMarker> soundMarkers = ScenarioSoundMarkerRegistry.get(level).markers();
        if (soundMarkers.isEmpty()) {
            stopAll();
            return;
        }

        long gameTime = level.getGameTime();
        Vec3 playerPosition = client.player.position().add(0.0, client.player.getBbHeight() * 0.5, 0.0);
        for (SoundMarker marker : soundMarkers) {
            ActiveSound activeSound = soundsByMarkerId.computeIfAbsent(marker.markerId(), ignored -> new ActiveSound());
            activeSound.seen = true;
            activeSound.tick(client, marker, playerPosition, gameTime);
        }

        Iterator<Map.Entry<Integer, ActiveSound>> iterator = soundsByMarkerId.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, ActiveSound> entry = iterator.next();
            if (entry.getValue().seen) {
                entry.getValue().seen = false;
                continue;
            }

            entry.getValue().stop();
            iterator.remove();
        }
    }

    public static void stopAll() {
        for (ActiveSound sound : soundsByMarkerId.values()) {
            sound.stop();
        }

        soundsByMarkerId.clear();
    }

    private static class ActiveSound {
        private ResourceLocation soundId;
        private TrainLoopingSound loop;
        private long nextPlayTick;
        private boolean seen;

        private void tick(Minecraft client, SoundMarker marker, Vec3 playerPosition, long gameTime) {
            ResourceLocation nextSoundId = ResourceLocation.tryParse(marker.soundId());
            if (nextSoundId == null) {
                stop();
                return;
            }

            if (soundId == null || !soundId.equals(nextSoundId)) {
                stop();
                soundId = nextSoundId;
                nextPlayTick = 0L;
            }

            float strength = areaStrength(marker, playerPosition);
            if (strength <= 0.0f) {
                stopLoop();
                return;
            }

            if (marker.intervalSeconds() <= 0.0) {
                if (loop == null) {
                    loop = new TrainLoopingSound(soundId, true);
                    client.getSoundManager().play(loop);
                }

                loop.update(strength * JRMClientConfig.soundMarkerVolume(), 1.0f, marker.position().x, marker.position().y, marker.position().z);
                return;
            }

            stopLoop();
            if (gameTime < nextPlayTick) {
                return;
            }

            SoundEvent soundEvent = SoundEvent.createVariableRangeEvent(soundId);
            client.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(soundEvent, strength * JRMClientConfig.soundMarkerVolume(), 1.0f));
            nextPlayTick = gameTime + Math.max(1L, Math.round(marker.intervalSeconds() * 20.0));
        }

        private void stop() {
            stopLoop();
            soundId = null;
            nextPlayTick = 0L;
        }

        private void stopLoop() {
            if (loop != null) {
                loop.stopLoop();
                loop = null;
            }
        }

        private static float areaStrength(SoundMarker marker, Vec3 position) {
            if (marker.position() == null) {
                return 0.0f;
            }

            double horizontalRadius = marker.horizontalRadius();
            double dx = position.x - marker.position().x;
            double dz = position.z - marker.position().z;
            double dy = position.y - marker.position().y;
            double horizontalDistanceSquared = dx * dx + dz * dz;
            if (horizontalRadius <= 1.0e-6) {
                return horizontalDistanceSquared <= 0.0625 && dy <= marker.verticalTop() && dy >= -marker.verticalBottom() ? 1.0f : 0.0f;
            }

            if (horizontalDistanceSquared > horizontalRadius * horizontalRadius) {
                return 0.0f;
            }

            return dy <= marker.verticalTop() && dy >= -marker.verticalBottom() ? 1.0f : 0.0f;
        }
    }
}
