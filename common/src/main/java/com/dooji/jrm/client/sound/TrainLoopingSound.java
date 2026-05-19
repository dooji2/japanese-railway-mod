package com.dooji.jrm.client.sound;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

public class TrainLoopingSound extends AbstractTickableSoundInstance {
    private boolean stopped;

    public TrainLoopingSound(ResourceLocation soundId) {
        super(SoundEvent.createVariableRangeEvent(soundId), SoundSource.NEUTRAL, RandomSource.create());
        this.looping = true;
        this.delay = 0;
        this.attenuation = SoundInstance.Attenuation.LINEAR;
        this.relative = false;
    }

    public TrainLoopingSound(ResourceLocation soundId, boolean relativeToListener) {
        super(SoundEvent.createVariableRangeEvent(soundId), SoundSource.NEUTRAL, RandomSource.create());
        this.looping = true;
        this.delay = 0;
        this.attenuation = relativeToListener ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
        this.relative = relativeToListener;
    }

    public void update(float volume, float pitch, double x, double y, double z) {
        this.volume = volume;
        this.pitch = pitch;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void stopLoop() {
        this.stopped = true;
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }

    @Override
    public void tick() {
        if (stopped) {
            return;
        }
    }
}
