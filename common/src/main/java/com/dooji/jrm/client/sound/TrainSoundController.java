package com.dooji.jrm.client.sound;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.train.TrainMotorEntry;
import com.dooji.jrm.train.TrainMotorTable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

public class TrainSoundController {
    private static final double flangeYawThreshold = 2.0;
    private static final double flangeSpeedKmh = 5.0;
    private static final int flangeHoldTicks = 8;
    private static final int switchIntervalTicks = 40;
    private static final double switchNodeRadius = 0.9;

    private final TrainEntity train;
    private final TrainControlState control;
    private final TrainBrakeState brakes;
    private final TrainAtsState ats;
    private final TrainSoundProfile profile;
    private TrainLoopingSound[] runLoops = new TrainLoopingSound[0];
    private float[] runLoopVolumes = new float[0];
    private TrainLoopingSound motorLoop;
    private TrainLoopingSound motorLoopP1;
    private TrainLoopingSound motorLoopP2;
    private TrainLoopingSound noiseLoop;
    private float noiseVolume;
    private TrainLoopingSound compressorLoop;
    private TrainLoopingSound flangeFrontLoop;
    private TrainLoopingSound flangeRearLoop;
    private TrainLoopingSound atsLoop;
    private int lastMotorIndex = -1;
    private int lastMotorP1Index = Integer.MIN_VALUE;
    private int lastMotorP2Index = Integer.MIN_VALUE;
    private int lastMotorP1SoundIndex = Integer.MIN_VALUE;
    private int lastMotorP2SoundIndex = Integer.MIN_VALUE;
    private float lastYaw;
    private int flangeTicks;
    private int lastBrakeNotch;
    private int switchFrontTimer;
    private int switchRearTimer;
    private BlockPos lastSwitchFrontJunction;
    private BlockPos lastSwitchRearJunction;
    private int lastNotch;
    private boolean lastCompressorActive;
    private boolean lastDoorLeftTarget;
    private boolean lastDoorRightTarget;
    private int doorLeftSoundDelayTicks;
    private int doorRightSoundDelayTicks;
    private Boolean doorLeftSoundOpen;
    private Boolean doorRightSoundOpen;
    private int lastAtsState;
    private long lastRunFadeNanos;

    public TrainSoundController(TrainEntity train, TrainSoundProfile profile) {
        this.train = train;
        this.control = train.control();
        this.brakes = train.brakes();
        this.ats = train.ats();
        this.profile = profile;
        this.lastYaw = train.getYRot();
        this.lastNotch = control.getThrottleNotch();
        this.lastBrakeNotch = this.lastNotch;
        this.lastCompressorActive = brakes.isCompressorActive();
        this.lastDoorLeftTarget = control.isDoorLeftTargetOpen();
        this.lastDoorRightTarget = control.isDoorRightTargetOpen();
        this.lastAtsState = ats.getAtsState();
    }

    public void tick(Minecraft client) {
        double speedKmh = train.getSpeed() * 72.0;
        updateRunLoop(client, speedKmh);
        updateMotorLoop(client, speedKmh);
        updateNoiseLoop(client, speedKmh);
        updateCompressor(client);
        updateFlange(client, speedKmh);
        updateSwitch(client, speedKmh);
        updateBrake(client);
        updateControllerSounds(client);
        updateDoors(client);
        updateAts(client);
    }

    public void stop() {
        stopRunLoops();
        stopLoop(motorLoop);
        stopLoop(motorLoopP1);
        stopLoop(motorLoopP2);
        stopLoop(noiseLoop);
        stopLoop(compressorLoop);
        stopLoop(flangeFrontLoop);
        stopLoop(flangeRearLoop);
        stopLoop(atsLoop);
        atsLoop = null;
    }

    public void playHorn(Minecraft client) {
        ResourceLocation horn = profile.hornPrimary();
        if (horn != null) {
            playOneShotAt(client, horn, 1.0f, 1.0f, sourceFront());
        }
    }

    public boolean usesProfile(TrainSoundProfile soundProfile) {
        return profile == soundProfile;
    }

    public void playDoorOpen(Minecraft client, boolean left) {
        playDoor(client, left ? "open left" : "open right");
    }

    public void playDoorClose(Minecraft client, boolean left) {
        playDoor(client, left ? "close left" : "close right");
    }

    private void playDoor(Minecraft client, String doorAction) {
        ResourceLocation soundId = mappedSound(profile.door(), doorAction);
        if (soundId != null) {
            Vec3 source = doorAction.endsWith("left") ? sourceLeft() : sourceRight();
            playOneShotAt(client, soundId, 1.0f, 1.0f, source);
        }
    }

    private void updateRunLoop(Minecraft client, double speedKmh) {
        List<ResourceLocation> runSounds = profile.run();
        if (runSounds.isEmpty()) {
            stopRunLoops();
            lastRunFadeNanos = 0L;
            return;
        }

        if (runLoops.length != runSounds.size()) {
            stopRunLoops();
            runLoops = new TrainLoopingSound[runSounds.size()];
            runLoopVolumes = new float[runSounds.size()];
        }

        int index = selectIndex(runSounds.size(), speedKmh / Math.max(1.0, train.getDefinition().maxSpeedKmh()));
        float pitch = (float) (speedKmh / 90.0);
        float baseVolume = loopVolume(speedKmh, true) * Mth.clamp((pitch - 0.02f) / 0.08f, 0.0f, 1.0f);
        long now = System.nanoTime();
        float fadeStep = 3.0f * (lastRunFadeNanos == 0L ? 0.05f : (float) Mth.clamp((now - lastRunFadeNanos) / 1_000_000_000.0, 0.0, 0.25));
        lastRunFadeNanos = now;
        Vec3 source = sourceCenter();
        for (int i = 0; i < runLoops.length; i++) {
            float targetVolume = i == index ? baseVolume : 0.0f;
            float volume = runLoopVolumes[i];
            if (volume < targetVolume) {
                volume = Math.min(targetVolume, volume + fadeStep);
            } else if (volume > targetVolume) {
                volume = Math.max(targetVolume, volume - fadeStep);
            }

            runLoopVolumes[i] = volume;
            if (volume <= 0.0f) {
                stopLoop(runLoops[i]);
                runLoops[i] = null;
                continue;
            }

            if (runLoops[i] == null) {
                runLoops[i] = startLoop(client, runSounds.get(i));
            }

            if (runLoops[i] != null) {
                runLoops[i].update(volume * JRMClientConfig.trainVolume(), pitch, source.x, source.y, source.z);
            }
        }
    }

    private void updateMotorLoop(Minecraft client, double speedKmh) {
        if (!train.getDefinition().motorized() || !control.isLinePowered()) {
            stopLoop(motorLoop);
            stopLoop(motorLoopP1);
            stopLoop(motorLoopP2);
            motorLoop = null;
            motorLoopP1 = null;
            motorLoopP2 = null;
            lastMotorIndex = -1;
            lastMotorP1Index = Integer.MIN_VALUE;
            lastMotorP2Index = Integer.MIN_VALUE;
            lastMotorP1SoundIndex = Integer.MIN_VALUE;
            lastMotorP2SoundIndex = Integer.MIN_VALUE;
            return;
        }

        TrainMotorTable table = train.getDefinition().motorTable();
        int notch = control.getThrottleNotch();
        if (table != null && !profile.motor().isEmpty() && (!table.p1().isEmpty() || !table.b1().isEmpty())) {
            boolean power = notch > 0 && control.getReverser() != 0;
            boolean brake = notch < 0 && notch > train.getEmergencyBrakeNotch();
            List<TrainMotorEntry> p1MotorTable = power ? table.p1() : (brake ? table.b1() : List.of());
            List<TrainMotorEntry> p2MotorTable = power ? table.p2() : (brake ? table.b2() : List.of());
            updateMotorTableLoop(client, p1MotorTable, profile.motor(), profile.motorIndexed(), true, speedKmh, power || brake);
            updateMotorTableLoop(client, p2MotorTable, profile.motor(), profile.motorIndexed(), false, speedKmh, power || brake);
            stopLoop(motorLoop);
            motorLoop = null;
            lastMotorIndex = -1;
            return;
        }

        stopLoop(motorLoopP1);
        stopLoop(motorLoopP2);
        motorLoopP1 = null;
        motorLoopP2 = null;
        lastMotorP1Index = Integer.MIN_VALUE;
        lastMotorP2Index = Integer.MIN_VALUE;
        List<ResourceLocation> motorSounds = profile.motor();
        if (motorSounds.isEmpty() || notch <= 0 || control.getReverser() == 0) {
            stopLoop(motorLoop);
            motorLoop = null;
            lastMotorIndex = -1;
            return;
        }

        int index = Math.min(motorSounds.size() - 1, Math.max(0, control.getThrottleNotch() - 1));
        if (index != lastMotorIndex) {
            stopLoop(motorLoop);
            motorLoop = startLoop(client, motorSounds.get(index));
            lastMotorIndex = index;
        }

        if (motorLoop != null) {
            float volume = (float) Mth.clamp(control.getThrottleNotch() / 5.0, 0.2, 1.0);
            float pitch = (float) (0.8 + Mth.clamp(speedKmh / 120.0, 0.0, 1.0) * 0.5);
            Vec3 source = sourceCenter();
            motorLoop.update(volume * JRMClientConfig.trainVolume(), pitch, source.x, source.y, source.z);
        }
    }

    private void updateMotorTableLoop(Minecraft client, List<TrainMotorEntry> table, List<ResourceLocation> motorList, Map<Integer, ResourceLocation> motorIndexed, boolean p1, double speedKmh, boolean active) {
        TrainLoopingSound loop = p1 ? motorLoopP1 : motorLoopP2;
        int lastIndex = p1 ? lastMotorP1Index : lastMotorP2Index;
        int lastSoundIndex = p1 ? lastMotorP1SoundIndex : lastMotorP2SoundIndex;
        if (table.isEmpty() || !active) {
            stopLoop(loop);
            if (p1) {
                motorLoopP1 = null;
                lastMotorP1Index = Integer.MIN_VALUE;
                lastMotorP1SoundIndex = Integer.MIN_VALUE;
            } else {
                motorLoopP2 = null;
                lastMotorP2Index = Integer.MIN_VALUE;
                lastMotorP2SoundIndex = Integer.MIN_VALUE;
            }

            return;
        }

        int tableIndex = Math.min(table.size() - 1, Math.max(0, (int) Math.floor(speedKmh * 5.0)));
        TrainMotorEntry entry = table.get(tableIndex);
        int soundIndex = entry.soundIndex();
        ResourceLocation soundId = soundIndex < 0 ? null : motorIndexed.get(soundIndex);
        if (soundId == null && soundIndex >= 0 && soundIndex < motorList.size()) {
            soundId = motorList.get(soundIndex);
        }

        if (soundId == null) {
            stopLoop(loop);
            if (p1) {
                motorLoopP1 = null;
                lastMotorP1Index = Integer.MIN_VALUE;
                lastMotorP1SoundIndex = Integer.MIN_VALUE;
            } else {
                motorLoopP2 = null;
                lastMotorP2Index = Integer.MIN_VALUE;
                lastMotorP2SoundIndex = Integer.MIN_VALUE;
            }

            return;
        }

        if (soundIndex != lastSoundIndex) {
            stopLoop(loop);
            loop = startLoop(client, soundId);
            if (p1) {
                motorLoopP1 = loop;
                lastMotorP1Index = tableIndex;
                lastMotorP1SoundIndex = soundIndex;
            } else {
                motorLoopP2 = loop;
                lastMotorP2Index = tableIndex;
                lastMotorP2SoundIndex = soundIndex;
            }
        } else if (tableIndex != lastIndex) {
            if (p1) {
                lastMotorP1Index = tableIndex;
            } else {
                lastMotorP2Index = tableIndex;
            }
        }

        if (loop != null) {
            int notch = control.getThrottleNotch();
            double maxAccel;
            double motorAccel;
            if (notch > 0) {
                maxAccel = Math.max(1.0e-6, train.getDefinition().maxAccelKmhPerSec());
                motorAccel = train.getDefinition().accelForNotch(notch, speedKmh);
            } else {
                int maxBrake = Math.max(1, train.getMaxBrakeNotchForSounds());
                double ratio = Math.min(1.0, Math.abs(notch) / (double) maxBrake);
                maxAccel = Math.max(1.0e-6, train.getDefinition().serviceBrakeDecelKmhPerSec());
                motorAccel = train.getDefinition().serviceBrakeDecelKmhPerSec() * ratio;
            }

            float accelFactor = (float) Mth.clamp(motorAccel / maxAccel, 0.0, 1.0);
            float volume = (entry.volume() / 128.0f) * accelFactor;
            float pitch = entry.pitch() / 100.0f;
            Vec3 source = sourceCenter();
            loop.update(volume * JRMClientConfig.trainVolume(), pitch, source.x, source.y, source.z);
        }
    }

    private void updateNoiseLoop(Minecraft client, double speedKmh) {
        if (profile.noise() == null) {
            stopLoop(noiseLoop);
            noiseLoop = null;
            noiseVolume = 0.0f;
            return;
        }

        float targetVolume = control.isLinePowered() ? loopVolume(speedKmh, false) : 0.0f;
        noiseVolume = Mth.approach(noiseVolume, targetVolume, 0.02f);
        if (noiseVolume <= 0.0f) {
            stopLoop(noiseLoop);
            noiseLoop = null;
            return;
        }

        if (noiseLoop == null) {
            noiseLoop = startLoop(client, profile.noise());
        }

        if (noiseLoop != null) {
            Vec3 source = sourceCenter();
            noiseLoop.update(noiseVolume * JRMClientConfig.trainVolume(), 1.0f, source.x, source.y, source.z);
        }
    }

    private void updateCompressor(Minecraft client) {
        if (!train.getDefinition().hasCompressor()) {
            stopLoop(compressorLoop);
            compressorLoop = null;
            lastCompressorActive = false;
            return;
        }

        Map<String, ResourceLocation> compressorSounds = profile.compressor();
        if (compressorSounds.isEmpty()) {
            stopLoop(compressorLoop);
            compressorLoop = null;
            return;
        }

        boolean active = brakes.isCompressorActive();
        if (active != lastCompressorActive) {
            if (active) {
                ResourceLocation attackSoundId = mappedSound(compressorSounds, "attack");
                if (attackSoundId != null) {
                    playOneShotAt(client, attackSoundId, 1.0f, 1.0f, sourceCenter());
                }

                ResourceLocation loopSoundId = mappedSound(compressorSounds, "loop");
                if (loopSoundId != null) {
                    compressorLoop = startLoop(client, loopSoundId);
                }
            } else {
                ResourceLocation releaseSoundId = mappedSound(compressorSounds, "release");
                if (releaseSoundId != null) {
                    playOneShotAt(client, releaseSoundId, 0.8f, 1.0f, sourceCenter());
                }

                stopLoop(compressorLoop);
                compressorLoop = null;
            }

            lastCompressorActive = active;
        }

        if (active && compressorLoop == null) {
            ResourceLocation loopSoundId = mappedSound(compressorSounds, "loop");
            if (loopSoundId != null) {
                compressorLoop = startLoop(client, loopSoundId);
            }
        }

        if (compressorLoop != null) {
            Vec3 source = sourceCenter();
            compressorLoop.update(0.4f * JRMClientConfig.trainVolume(), 1.0f, source.x, source.y, source.z);
        }
    }

    private void updateFlange(Minecraft client, double speedKmh) {
        if (profile.flange().isEmpty()) {
            stopLoop(flangeFrontLoop);
            stopLoop(flangeRearLoop);
            flangeFrontLoop = null;
            flangeRearLoop = null;
            return;
        }

        float yaw = train.getYRot();
        float yawDelta = Math.abs(Mth.wrapDegrees(yaw - lastYaw));
        lastYaw = yaw;
        if (speedKmh >= flangeSpeedKmh && yawDelta >= flangeYawThreshold) {
            flangeTicks = flangeHoldTicks;
        }

        if (flangeTicks <= 0) {
            stopLoop(flangeFrontLoop);
            stopLoop(flangeRearLoop);
            flangeFrontLoop = null;
            flangeRearLoop = null;
            return;
        }

        flangeTicks--;
        if (flangeFrontLoop == null) {
            flangeFrontLoop = startLoop(client, profile.flange().get(0));
        }

        if (flangeRearLoop == null) {
            flangeRearLoop = startLoop(client, profile.flange().get(0));
        }

        float volume = 0.5f * (float) Mth.clamp(yawDelta / (flangeYawThreshold * 2.0), 0.35, 1.0) * (float) Mth.clamp(speedKmh / 45.0, 0.35, 1.0);
        float pitch = (float) (speedKmh / 45.0);
        Vec3 frontSource = sourceFrontAxle();
        Vec3 rearSource = sourceRearAxle();
        if (flangeFrontLoop != null) {
            flangeFrontLoop.update(volume * JRMClientConfig.trainVolume(), pitch, frontSource.x, frontSource.y, frontSource.z);
        }

        if (flangeRearLoop != null) {
            flangeRearLoop.update(volume * JRMClientConfig.trainVolume(), pitch, rearSource.x, rearSource.y, rearSource.z);
        }
    }

    private void updateSwitch(Minecraft client, double speedKmh) {
        if (profile.switches().isEmpty()) {
            return;
        }

        if (speedKmh < 2.0) {
            return;
        }

        if (switchFrontTimer > 0) {
            switchFrontTimer--;
        }

        if (switchRearTimer > 0) {
            switchRearTimer--;
        }

        Level level = train.level();
        int frontBogieEntityId = train.getFrontBogieEntityId();
        if (level != null && frontBogieEntityId != -1 && level.getEntity(frontBogieEntityId) instanceof TrainBogieEntity front) {
            triggerSwitchForProbe(client, front.position(), true);
        }

        int rearBogieEntityId = train.getRearBogieEntityId();
        if (level != null && rearBogieEntityId != -1 && level.getEntity(rearBogieEntityId) instanceof TrainBogieEntity rear) {
            triggerSwitchForProbe(client, rear.position(), false);
        }
    }

    private void triggerSwitchForProbe(Minecraft client, Vec3 probe, boolean frontBogie) {
        BlockPos junction = findNearbyJunction(probe);
        if (junction == null) {
            return;
        }

        if (!(train.level().getBlockEntity(junction) instanceof RailNodeBlockEntity node)) {
            return;
        }

        if (node.getLinkPositions().size() <= 1 || RailGraph.getConnections(train.level(), junction, null).size() <= 1) {
            return;
        }

        BlockPos lastJunction = frontBogie ? lastSwitchFrontJunction : lastSwitchRearJunction;
        int timer = frontBogie ? switchFrontTimer : switchRearTimer;
        if (junction.equals(lastJunction) && timer > 0) {
            return;
        }

        ResourceLocation soundId = pickRandomSound(profile.switches());
        playOneShotAt(client, soundId, 0.5f, 1.0f, probe);
        if (frontBogie) {
            lastSwitchFrontJunction = junction;
            switchFrontTimer = switchIntervalTicks;
        } else {
            lastSwitchRearJunction = junction;
            switchRearTimer = switchIntervalTicks;
        }
    }

    private BlockPos findNearbyJunction(Vec3 probe) {
        BlockPos center = BlockPos.containing(probe);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = center.getX() - 1; x <= center.getX() + 1; x++) {
            for (int y = center.getY() - 1; y <= center.getY() + 1; y++) {
                for (int z = center.getZ() - 1; z <= center.getZ() + 1; z++) {
                    cursor.set(x, y, z);
                    if (!(train.level().getBlockEntity(cursor) instanceof RailNodeBlockEntity)) {
                        continue;
                    }

                    Vec3 nodePos = Vec3.atCenterOf(cursor);
                    double dist = nodePos.distanceTo(probe);
                    if (dist <= switchNodeRadius && dist < bestDist) {
                        bestDist = dist;
                        best = cursor.immutable();
                    }
                }
            }
        }

        return best;
    }

    private void updateBrake(Minecraft client) {
        if (profile.brake().isEmpty()) {
            return;
        }

        double speedKmh = Math.max(Math.abs(train.getSpeed() * 72.0), train.getDeltaMovement().length() * 72.0);
        int notch = control.getThrottleNotch();
        if (notch == lastBrakeNotch || speedKmh <= 2.0) {
            lastBrakeNotch = notch;
            return;
        }

        if (notch <= train.getEmergencyBrakeNotch() && lastBrakeNotch > train.getEmergencyBrakeNotch()) {
            playOneShotAt(client, mappedSound(profile.brake(), "emergency"), 0.8f, 1.0f, sourceCenter());
        } else if (lastBrakeNotch < 0 && notch >= 0) {
            ResourceLocation brakeSoundId = notch == 0 ? mappedSound(profile.brake(), "bc release full") : mappedSound(profile.brake(), "bc release");
            if (brakeSoundId == null) {
                brakeSoundId = mappedSound(profile.brake(), "bc release");
            }

            playOneShotAt(client, brakeSoundId, 0.8f, 1.0f, sourceCenter());
        }

        lastBrakeNotch = notch;
    }

    private void updateControllerSounds(Minecraft client) {
        int notch = control.getThrottleNotch();
        if (notch == lastNotch) {
            return;
        }

        if (notch > lastNotch) {
            playOneShotAt(client, mappedSound(profile.masterController(), "up"), 0.7f, 1.0f, sourcePanel());
        } else {
            playOneShotAt(client, mappedSound(profile.masterController(), "down"), 0.7f, 1.0f, sourcePanel());
        }

        if (notch >= train.getMaxNotchForSounds()) {
            playOneShotAt(client, mappedSound(profile.masterController(), "max"), 0.7f, 1.0f, sourcePanel());
        } else if (notch <= -train.getMaxBrakeNotchForSounds()) {
            playOneShotAt(client, mappedSound(profile.masterController(), "min"), 0.7f, 1.0f, sourcePanel());
        }

        if (lastNotch >= 0 && notch < 0) {
            playOneShotAt(client, mappedSound(profile.brakeHandle(), "min"), 0.7f, 1.0f, sourceCab());
        } else if (lastNotch < 0 && notch >= 0) {
            playOneShotAt(client, mappedSound(profile.brakeHandle(), "release"), 0.7f, 1.0f, sourceCab());
        }

        lastNotch = notch;
    }

    private void updateDoors(Minecraft client) {
        if (doorLeftSoundDelayTicks > 0) {
            doorLeftSoundDelayTicks--;
            if (doorLeftSoundDelayTicks == 0 && doorLeftSoundOpen != null) {
                if (doorLeftSoundOpen) {
                    playDoorOpen(client, true);
                } else {
                    playDoorClose(client, true);
                }

                doorLeftSoundOpen = null;
            }
        }

        if (doorRightSoundDelayTicks > 0) {
            doorRightSoundDelayTicks--;
            if (doorRightSoundDelayTicks == 0 && doorRightSoundOpen != null) {
                if (doorRightSoundOpen) {
                    playDoorOpen(client, false);
                } else {
                    playDoorClose(client, false);
                }

                doorRightSoundOpen = null;
            }
        }

        boolean leftTarget = control.isDoorLeftTargetOpen();
        boolean rightTarget = control.isDoorRightTargetOpen();
        int delayTicks = (int) Math.round(train.getDefinition().doors().soundDelaySeconds() * 20.0);
        if (leftTarget != lastDoorLeftTarget) {
            doorLeftSoundOpen = leftTarget;
            doorLeftSoundDelayTicks = Math.max(0, delayTicks);
            if (doorLeftSoundDelayTicks == 0) {
                if (leftTarget) {
                    playDoorOpen(client, true);
                } else {
                    playDoorClose(client, true);
                }

                doorLeftSoundOpen = null;
            }

            lastDoorLeftTarget = leftTarget;
        }

        if (rightTarget != lastDoorRightTarget) {
            doorRightSoundOpen = rightTarget;
            doorRightSoundDelayTicks = Math.max(0, delayTicks);
            if (doorRightSoundDelayTicks == 0) {
                if (rightTarget) {
                    playDoorOpen(client, false);
                } else {
                    playDoorClose(client, false);
                }
                doorRightSoundOpen = null;
            }

            lastDoorRightTarget = rightTarget;
        }
    }

    private void updateAts(Minecraft client) {
        List<ResourceLocation> atsSounds = profile.ats();
        if (atsSounds.isEmpty()) {
            return;
        }

        int state = ats.getAtsState();
        if (state != lastAtsState) {
            stopLoop(atsLoop);
            atsLoop = null;
            lastAtsState = state;
            if (state == TrainEntity.atsStatePWarning || state == TrainEntity.atsStatePService || state == TrainEntity.atsStatePEmergency) {
                playOneShotAt(client, atsSounds.get(0), 1.0f, 1.0f, sourcePanel());
            }
        }

        if (state == TrainEntity.atsStateWarning || state == TrainEntity.atsStateEmergency || state == TrainEntity.atsStateSAcknowledged) {
            if (atsLoop == null) {
                int soundIndex = state == TrainEntity.atsStateSAcknowledged && atsSounds.size() > 1 ? 1 : 0;
                atsLoop = startLoop(client, atsSounds.get(soundIndex));
            }

            if (atsLoop != null) {
                Vec3 source = sourcePanel();
                atsLoop.update(JRMClientConfig.trainVolume(), 1.0f, source.x, source.y, source.z);
            }
        }
    }

    private TrainLoopingSound startLoop(Minecraft client, ResourceLocation soundId) {
        if (soundId == null) {
            return null;
        }

        TrainLoopingSound sound = new TrainLoopingSound(soundId);
        client.getSoundManager().play(sound);
        return sound;
    }

    private void stopLoop(TrainLoopingSound loop) {
        if (loop != null) {
            loop.stopLoop();
        }
    }

    private void playOneShotAt(Minecraft client, ResourceLocation soundId, float volume, float pitch, Vec3 source) {
        if (soundId == null) {
            return;
        }

        volume *= JRMClientConfig.trainVolume();
        SoundEvent event = SoundEvent.createVariableRangeEvent(soundId);
        Vec3 pos = source != null ? source : sourceCenter();
        if (train.level() != null) {
            train.level().playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.NEUTRAL, volume, pitch, false);
        } else {
            client.getSoundManager().play(SimpleSoundInstance.forLocalAmbience(event, volume, pitch));
        }
    }

    private Vec3 sourceCenter() {
        return new Vec3(train.getX(), train.getY(), train.getZ());
    }

    private Vec3 sourceFront() {
        Vec3 center = sourceCenter();
        Vec3 forward = forwardVector();
        double halfLength = train.getDefinition().bodyLength() * 0.5;
        return center.add(forward.scale(halfLength));
    }

    private Vec3 sourceRear() {
        Vec3 center = sourceCenter();
        Vec3 forward = forwardVector();
        double halfLength = train.getDefinition().bodyLength() * 0.5;
        return center.subtract(forward.scale(halfLength));
    }

    private Vec3 sourceLeft() {
        Vec3 center = sourceCenter();
        Vec3 right = rightVector();
        double sideOffset = Math.min(1.3, train.getDefinition().bodyWidth() * 0.5);
        return center.subtract(right.scale(sideOffset));
    }

    private Vec3 sourceRight() {
        Vec3 center = sourceCenter();
        Vec3 right = rightVector();
        double sideOffset = Math.min(1.3, train.getDefinition().bodyWidth() * 0.5);
        return center.add(right.scale(sideOffset));
    }

    private Vec3 sourcePanel() {
        Vec3 cab = sourceCab();
        return cab.add(forwardVector().scale(1.0));
    }

    private Vec3 sourceCab() {
        Vec3 front = sourceFront();
        return front.subtract(forwardVector().scale(1.2));
    }

    private Vec3 sourceFrontAxle() {
        Level level = train.level();
        int frontBogieEntityId = train.getFrontBogieEntityId();
        if (level != null && frontBogieEntityId != -1 && level.getEntity(frontBogieEntityId) instanceof TrainBogieEntity front) {
            return front.position();
        }

        return sourceFront();
    }

    private Vec3 sourceRearAxle() {
        Level level = train.level();
        int rearBogieEntityId = train.getRearBogieEntityId();
        if (level != null && rearBogieEntityId != -1 && level.getEntity(rearBogieEntityId) instanceof TrainBogieEntity rear) {
            return rear.position();
        }

        return sourceRear();
    }

    private Vec3 forwardVector() {
        float yawRad = train.getYRot() * ((float) Math.PI / 180.0f);
        double x = -Mth.sin(yawRad);
        double z = Mth.cos(yawRad);
        return new Vec3(x, 0.0, z);
    }

    private Vec3 rightVector() {
        Vec3 forward = forwardVector();
        return new Vec3(forward.z, 0.0, -forward.x);
    }

    private static int selectIndex(int size, double ratio) {
        if (size <= 1) {
            return 0;
        }

        int index = (int) Math.floor(ratio * size);
        return Math.min(size - 1, Math.max(0, index));
    }

    private static ResourceLocation pickRandomSound(List<ResourceLocation> soundIds) {
        if (soundIds.isEmpty()) {
            return null;
        }

        int randomIndex = (int) (Math.random() * soundIds.size());
        return soundIds.get(randomIndex);
    }

    private static ResourceLocation mappedSound(Map<String, ResourceLocation> soundsByAction, String soundAction) {
        if (soundsByAction == null) {
            return null;
        }

        return soundsByAction.get(soundAction);
    }

    private void stopRunLoops() {
        for (int i = 0; i < runLoops.length; i++) {
            stopLoop(runLoops[i]);
            runLoops[i] = null;
        }

        lastRunFadeNanos = 0L;
        runLoopVolumes = new float[0];
        runLoops = new TrainLoopingSound[0];
    }

    private static float loopVolume(double speedKmh, boolean muteAtStop) {
        float progress = (float) Mth.clamp(speedKmh / 20.0, 0.0, 1.0);
        if (muteAtStop && progress <= 0.0f) {
            return 0.0f;
        }

        return Mth.lerp(progress, 0.75f, 1.0f);
    }
}
