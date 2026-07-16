package com.dooji.jrm.client.sound;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.script.ScriptTrainData;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ScriptTrainSyncPayload;
import com.dooji.jrm.train.script.TrainScriptValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

public class TrainSoundManager {
    private static final Map<Integer, TrainSoundController> controllersByTrainId = new HashMap<>();
    private static final Map<Integer, Map<String, ScriptSound>> scriptSoundsByTrainId = new HashMap<>();

    public static void onClientTick(Minecraft client) {
        Level level = client.level;
        if (level == null || client.player == null) {
            stopAll();
            return;
        }

        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, client.player.getBoundingBox().inflate(256))) {
            updateScriptSounds(client, train);

            TrainSoundProfile profile = TrainSoundRegistry.get(train.getTrainType());
            if (profile == null) {
                continue;
            }

            TrainSoundController controller = controllerFor(train, profile);
            controller.tick(client);
        }

        Iterator<Map.Entry<Integer, TrainSoundController>> controllerIterator = controllersByTrainId.entrySet().iterator();
        while (controllerIterator.hasNext()) {
            Map.Entry<Integer, TrainSoundController> entry = controllerIterator.next();
            if (level.getEntity(entry.getKey()) == null) {
                entry.getValue().stop();
                controllerIterator.remove();
            }
        }

        Iterator<Map.Entry<Integer, Map<String, ScriptSound>>> scriptSoundIterator = scriptSoundsByTrainId.entrySet().iterator();
        while (scriptSoundIterator.hasNext()) {
            Map.Entry<Integer, Map<String, ScriptSound>> entry = scriptSoundIterator.next();
            if (level.getEntity(entry.getKey()) != null) {
                continue;
            }

            for (ScriptSound sound : entry.getValue().values()) {
                sound.stop();
            }

            scriptSoundIterator.remove();
        }
    }

    public static void playHorn(Level level, int trainId) {
        if (level == null) {
            return;
        }

        if (!(level.getEntity(trainId) instanceof TrainEntity train)) {
            return;
        }

        TrainSoundProfile profile = TrainSoundRegistry.get(train.getTrainType());
        if (profile == null) {
            return;
        }

        TrainSoundController controller = controllerFor(train, profile);
        controller.playHorn(Minecraft.getInstance());
    }

    private static TrainSoundController controllerFor(TrainEntity train, TrainSoundProfile profile) {
        TrainSoundController existing = controllersByTrainId.get(train.getId());
        if (existing != null && existing.usesProfile(profile)) {
            return existing;
        }

        if (existing != null) {
            existing.stop();
        }

        TrainSoundController controller = new TrainSoundController(train, profile);
        controllersByTrainId.put(train.getId(), controller);
        return controller;
    }

    private static void updateScriptSounds(Minecraft client, TrainEntity train) {
        Map<String, ScriptTrainSyncPayload.ScriptVar> vars = ScriptTrainData.scriptVars(train);
        Set<String> channels = scriptSoundChannels(vars);
        Map<String, ScriptSound> sounds = scriptSoundsByTrainId.get(train.getId());
        if (channels.isEmpty() && sounds == null) {
            return;
        }

        if (sounds == null) {
            sounds = new HashMap<>();
            scriptSoundsByTrainId.put(train.getId(), sounds);
        }

        for (String channel : channels) {
            String prefix = "sound." + channel + ".";
            String soundId = stringVar(vars, prefix + "id");
            float fade = (float) numberVar(vars, prefix + "fade", 0.0);
            ScriptSound scriptSound = sounds.computeIfAbsent(channel, ignored -> new ScriptSound());
            if (soundId == null || soundId.isBlank()) {
                scriptSound.fadeOut(fade);
                continue;
            }

            ResourceLocation sound = ResourceLocation.tryParse(soundId);
            if (sound == null) {
                scriptSound.fadeOut(fade);
                continue;
            }

            float volume = (float) numberVar(vars, prefix + "volume", 1.0);
            float pitch = (float) numberVar(vars, prefix + "pitch", 1.0);
            boolean looped = numberVar(vars, prefix + "loop", 1.0) != 0.0;
            double trigger = numberVar(vars, prefix + "trigger", 0.0);
            Vec3 source = scriptSoundSource(train,
                    numberVar(vars, prefix + "x", 0.0),
                    numberVar(vars, prefix + "y", 0.0),
                    numberVar(vars, prefix + "z", 0.0));
            if (!looped) {
                scriptSound.fadeOut(fade);
                scriptSound.playOnce(client, train, sound, trigger, volume, pitch, source);
                continue;
            }

            scriptSound.updateLoop(client, sound, volume, pitch, source, fade);
        }

        Iterator<Map.Entry<String, ScriptSound>> iterator = sounds.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, ScriptSound> entry = iterator.next();
            if (!channels.contains(entry.getKey())) {
                entry.getValue().fadeOut(0.0f);
            }

            if (entry.getValue().tick()) {
                iterator.remove();
            }
        }

        if (sounds.isEmpty()) {
            scriptSoundsByTrainId.remove(train.getId());
        }
    }

    private static Set<String> scriptSoundChannels(Map<String, ScriptTrainSyncPayload.ScriptVar> vars) {
        Set<String> channels = new HashSet<>();
        for (String name : vars.keySet()) {
            if (!name.startsWith("sound.")) {
                continue;
            }

            int fieldStart = name.indexOf('.', "sound.".length());
            if (fieldStart > "sound.".length()) {
                channels.add(name.substring("sound.".length(), fieldStart));
            }
        }

        return channels;
    }

    private static String stringVar(Map<String, ScriptTrainSyncPayload.ScriptVar> vars, String name) {
        ScriptTrainSyncPayload.ScriptVar value = vars.get(name);
        return value == null || value.value() == null ? null : value.value().stringOrNull();
    }

    private static double numberVar(Map<String, ScriptTrainSyncPayload.ScriptVar> vars, String name, double fallback) {
        ScriptTrainSyncPayload.ScriptVar value = vars.get(name);
        TrainScriptValue scriptValue = value == null ? null : value.value();
        return scriptValue == null ? fallback : scriptValue.numberOr(fallback);
    }

    private static Vec3 scriptSoundSource(TrainEntity train, double localX, double localY, double localZ) {
        float yaw = -train.getYRot() * Mth.DEG_TO_RAD;
        double x = localX * Math.cos(yaw) + localZ * Math.sin(yaw);
        double z = -localX * Math.sin(yaw) + localZ * Math.cos(yaw);
        return train.position().add(x, localY, z);
    }

    public static void stopAll() {
        for (TrainSoundController controller : controllersByTrainId.values()) {
            controller.stop();
        }
        
        controllersByTrainId.clear();
        for (Map<String, ScriptSound> sounds : scriptSoundsByTrainId.values()) {
            for (ScriptSound sound : sounds.values()) {
                sound.stop();
            }
        }

        scriptSoundsByTrainId.clear();
    }

    private static class ScriptSound {
        private ResourceLocation soundId;
        private TrainLoopingSound loop;
        private Double trigger;
        private float volume;
        private float targetVolume;
        private float pitch = 1.0f;
        private float fadeSeconds;
        private Vec3 source = Vec3.ZERO;
        private boolean stopping;
        private boolean removeWhenStopped;

        private void updateLoop(Minecraft client, ResourceLocation soundId, float targetVolume, float pitch, Vec3 source, float fadeSeconds) {
            if (loop == null || !soundId.equals(this.soundId)) {
                stop();
                this.soundId = soundId;
                this.loop = new TrainLoopingSound(soundId);
                client.getSoundManager().play(loop);
            }

            update(targetVolume, pitch, source, fadeSeconds);
            removeWhenStopped = false;
        }

        private void update(float targetVolume, float pitch, Vec3 source, float fadeSeconds) {
            this.targetVolume = Math.max(0.0f, targetVolume);
            this.pitch = Math.max(0.01f, pitch);
            this.source = source;
            this.fadeSeconds = Math.max(0.0f, fadeSeconds);
            this.stopping = false;
        }

        private void playOnce(Minecraft client, TrainEntity train, ResourceLocation soundId, double trigger, float volume, float pitch, Vec3 source) {
            if (this.trigger != null && this.trigger == trigger) {
                return;
            }

            this.trigger = trigger;
            this.removeWhenStopped = false;
            volume *= JRMClientConfig.scriptSoundVolume();
            SoundEvent event = SoundEvent.createVariableRangeEvent(soundId);
            if (train.level() != null) {
                train.level().playLocalSound(source.x, source.y, source.z, event, SoundSource.NEUTRAL, volume, pitch, false);
            } else {
                client.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(event, volume, pitch));
            }
        }

        private void fadeOut(float fadeSeconds) {
            this.targetVolume = 0.0f;
            this.fadeSeconds = Math.max(0.0f, fadeSeconds);
            this.stopping = true;
            this.removeWhenStopped = true;
        }

        private boolean tick() {
            if (loop == null) {
                return removeWhenStopped;
            }

            if (fadeSeconds <= 0.0f) {
                volume = targetVolume;
            } else {
                float step = 1.0f / (fadeSeconds * 20.0f);
                volume = Mth.lerp(Math.min(1.0f, step), volume, targetVolume);
            }

            if (loop != null) {
                loop.update(volume * JRMClientConfig.scriptSoundVolume(), pitch, source.x, source.y, source.z);
            }

            if (stopping && volume <= 0.001f) {
                stop();
                return removeWhenStopped;
            }

            return false;
        }

        private void stop() {
            if (loop != null) {
                loop.stopLoop();
                loop = null;
            }
        }
    }
}
