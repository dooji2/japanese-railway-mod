package com.dooji.jrm.entity;

import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.door.TrainDoorPart;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

public final class TrainControlState {
    private final TrainEntity train;

    private int forwardSign = 1;
    private int driveSign = 1;
    private int reverser = 0;

    private boolean doorLeftTarget;
    private boolean doorRightTarget;
    private float doorLeftProgress;
    private float doorRightProgress;
    private float doorLeftProgressO;
    private float doorRightProgressO;
    private boolean doorLeftTargetO;
    private boolean doorRightTargetO;
    private int doorLeftDelayTicks;
    private int doorRightDelayTicks;
    private final Map<String, DoorState> doorStates = new HashMap<>();

    private int throttleNotch;
    private double lastSpeedSample;
    private double currentAccelKmhPerSec;
    private double motorAccelKmhPerSec;

    private boolean interiorLightsOn;
    private boolean headLightsOn;
    private boolean tailLightsOn;
    private boolean pantographRaised;
    private float pantographProgress;
    private boolean pantographInitialized;
    private boolean linePowered;
    private double lineCurrentA;
    private double tractionCurrentA;
    private double scenarioRemainingDistance = Double.POSITIVE_INFINITY;
    private int scenarioDwellTicksRemaining;

    public TrainControlState(TrainEntity train) {
        this.train = train;
    }

    private boolean isClientSide() {
        return train.level() != null && train.level().isClientSide;
    }

    private boolean isServerSide() {
        return train.level() != null && !train.level().isClientSide;
    }

    void resetMotionState() {
        setLineCurrentA(0.0);
        lastSpeedSample = 0.0;
        currentAccelKmhPerSec = 0.0;
        motorAccelKmhPerSec = 0.0;
    }

    void updateCurrentAccel(double speedNow) {
        currentAccelKmhPerSec = (speedNow - lastSpeedSample) * 72.0 * 20.0;
        lastSpeedSample = speedNow;
    }

    public void setLineCurrentA(double currentA) {
        lineCurrentA = Math.max(0.0, currentA);
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataLineCurrent, (float) lineCurrentA);
        }
    }

    public double getLineCurrentA() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataLineCurrent) : lineCurrentA;
    }

    public boolean isLinePowered() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataLinePowered) : linePowered;
    }

    public void setLinePowered(boolean powered) {
        linePowered = powered;
        if (!linePowered && interiorLightsOn) {
            setInteriorLightsOn(false);
        }

        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataLinePowered, linePowered);
        }
    }

    public void setTractionCurrentA(double currentA) {
        tractionCurrentA = Math.max(0.0, currentA);
    }

    public double getTractionCurrentA() {
        return tractionCurrentA;
    }

    public float getDoorLeftProgress() {
        return doorLeftProgress;
    }

    public float getDoorRightProgress() {
        return doorRightProgress;
    }

    public float getDoorLeftProgressO() {
        return doorLeftProgressO;
    }

    public float getDoorRightProgressO() {
        return doorRightProgressO;
    }

    public void setDoorLeftProgressO(float progress) {
        doorLeftProgressO = progress;
    }

    public void setDoorRightProgressO(float progress) {
        doorRightProgressO = progress;
    }

    public boolean isDoorLeftTargetPreviousOpen() {
        return doorLeftTargetO;
    }

    public boolean isDoorRightTargetPreviousOpen() {
        return doorRightTargetO;
    }

    public void setDoorLeftTargetPreviousOpen(boolean open) {
        doorLeftTargetO = open;
    }

    public void setDoorRightTargetPreviousOpen(boolean open) {
        doorRightTargetO = open;
    }

    public int getDoorLeftDelayTicks() {
        return doorLeftDelayTicks;
    }

    public int getDoorRightDelayTicks() {
        return doorRightDelayTicks;
    }

    public void setDoorLeftDelayTicks(int delayTicks) {
        doorLeftDelayTicks = delayTicks;
    }

    public void setDoorRightDelayTicks(int delayTicks) {
        doorRightDelayTicks = delayTicks;
    }

    public void decrementDoorLeftDelayTicks() {
        if (doorLeftDelayTicks > 0) {
            doorLeftDelayTicks--;
        }
    }

    public void decrementDoorRightDelayTicks() {
        if (doorRightDelayTicks > 0) {
            doorRightDelayTicks--;
        }
    }

    public boolean isDoorLeftTargetOpen() {
        return doorLeftTarget;
    }

    public boolean isDoorRightTargetOpen() {
        return doorRightTarget;
    }

    public void setDoorLeftTargetLocal(boolean open) {
        doorLeftTarget = open;
    }

    public void setDoorRightTargetLocal(boolean open) {
        doorRightTarget = open;
    }

    public void setDoorLeftProgress(float progress) {
        doorLeftProgress = progress;
    }

    public void setDoorRightProgress(float progress) {
        doorRightProgress = progress;
    }

    public void syncDoorTargetsToData() {
        train.data().set(TrainEntityDataKeys.dataDoorLeftTarget, doorLeftTarget);
        train.data().set(TrainEntityDataKeys.dataDoorRightTarget, doorRightTarget);
    }

    public void syncDoorProgressToData() {
        train.data().set(TrainEntityDataKeys.dataDoorLeftProgress, doorLeftProgress);
        train.data().set(TrainEntityDataKeys.dataDoorRightProgress, doorRightProgress);
    }

    public void toggleDoor(TrainDoorSide side) {
        if (!isLinePowered()) {
            return;
        }

        if (side == TrainDoorSide.LEFT) {
            setDoorLeftTarget(!doorLeftTarget);
        } else if (side == TrainDoorSide.RIGHT) {
            setDoorRightTarget(!doorRightTarget);
        } else if (side == TrainDoorSide.BOTH) {
            boolean nextDoorStateOpen = !(doorLeftTarget || doorRightTarget);
            setDoorLeftTarget(nextDoorStateOpen);
            setDoorRightTarget(nextDoorStateOpen);
        }
    }

    public void setDoorLeftTarget(boolean open) {
        doorLeftTarget = open;
        for (TrainDoorPart door : train.getDefinition().doors().parts()) {
            if (door.side() == TrainDoorSide.LEFT || door.side() == TrainDoorSide.BOTH) {
                setDoorTargetLocal(door.id(), open);
            }
        }

        syncDoorTargetsToData();
        syncDoorStatesToData();
    }

    public void setDoorRightTarget(boolean open) {
        doorRightTarget = open;
        for (TrainDoorPart door : train.getDefinition().doors().parts()) {
            if (door.side() == TrainDoorSide.RIGHT || door.side() == TrainDoorSide.BOTH) {
                setDoorTargetLocal(door.id(), open);
            }
        }

        syncDoorTargetsToData();
        syncDoorStatesToData();
    }

    public boolean isDoorTargetOpen(String id) {
        DoorState state = doorStates.get(id);
        return state != null && state.isTargetOpen();
    }

    public float getDoorProgress(String id) {
        DoorState state = doorStates.get(id);
        return state != null ? state.getProgress() : 0.0f;
    }

    public float getDoorProgressO(String id) {
        DoorState state = doorStates.get(id);
        return state != null ? state.getProgressO() : 0.0f;
    }

    public void setDoorTarget(String id, boolean open) {
        if (id == null || id.isEmpty()) {
            return;
        }

        setDoorTargetLocal(id, open);
        for (TrainDoorPart door : train.getDefinition().doors().parts()) {
            if (!door.id().equals(id)) {
                continue;
            }

            if (door.side() == TrainDoorSide.LEFT || door.side() == TrainDoorSide.BOTH) {
                updateDoorSideTarget(TrainDoorSide.LEFT);
            }

            if (door.side() == TrainDoorSide.RIGHT || door.side() == TrainDoorSide.BOTH) {
                updateDoorSideTarget(TrainDoorSide.RIGHT);
            }

            break;
        }

        syncDoorTargetsToData();
        syncDoorStatesToData();
    }

    private void setDoorTargetLocal(String id, boolean open) {
        if (id == null || id.isEmpty()) {
            return;
        }

        doorStates.computeIfAbsent(id, ignored -> new DoorState()).setTargetOpen(open);
    }

    private void updateDoorSideTarget(TrainDoorSide side) {
        boolean open = false;
        for (TrainDoorPart door : train.getDefinition().doors().parts()) {
            if (door.side() != side && door.side() != TrainDoorSide.BOTH) {
                continue;
            }

            DoorState state = doorStates.get(door.id());
            if (state != null && state.isTargetOpen()) {
                open = true;
                break;
            }
        }

        if (side == TrainDoorSide.LEFT) {
            doorLeftTarget = open;
        } else if (side == TrainDoorSide.RIGHT) {
            doorRightTarget = open;
        }
    }

    public DoorState doorState(String id) {
        return doorStates.computeIfAbsent(id, ignored -> new DoorState());
    }

    public void syncDoorStatesToData() {
        StringBuilder states = new StringBuilder();
        for (TrainDoorPart door : train.getDefinition().doors().parts()) {
            if (door.isEmpty()) {
                continue;
            }

            if (states.length() > 0) {
                states.append(';');
            }

            DoorState state = doorState(door.id());
            states.append(door.id()).append(',').append(state.isTargetOpen() ? '1' : '0').append(',').append(state.getProgress());
        }

        train.data().set(TrainEntityDataKeys.dataDoorStates, states.toString());
    }

    public void loadDoorStates(String states) {
        if (states == null || states.isEmpty()) {
            return;
        }

        for (String entry : states.split(";")) {
            String[] values = entry.split(",", 3);
            if (values.length != 3) {
                continue;
            }

            for (TrainDoorPart door : train.getDefinition().doors().parts()) {
                if (!door.id().equals(values[0])) {
                    continue;
                }

                DoorState state = doorState(door.id());
                state.setProgressO(state.getProgress());
                state.setTargetOpen("1".equals(values[1]));
                state.setProgress(Float.parseFloat(values[2]));
                break;
            }
        }
    }

    public boolean areInteriorLightsOn() {
        return train.data().get(TrainEntityDataKeys.dataInteriorLights);
    }

    public void toggleInteriorLights() {
        if (!isLinePowered()) {
            return;
        }

        setInteriorLightsOn(!interiorLightsOn);
    }

    public void setInteriorLightsOn(boolean enabled) {
        interiorLightsOn = enabled;
        train.data().set(TrainEntityDataKeys.dataInteriorLights, interiorLightsOn);
    }

    public boolean areHeadLightsOn() {
        return train.data().get(TrainEntityDataKeys.dataHeadLights);
    }

    public boolean areTailLightsOn() {
        return train.data().get(TrainEntityDataKeys.dataTailLights);
    }

    public void toggleHeadTailLights() {
        if (!isLinePowered()) {
            return;
        }

        boolean enabled = !(headLightsOn && tailLightsOn);
        setHeadLightsOn(enabled);
        setTailLightsOn(enabled);
    }

    public void setHeadLightsOn(boolean enabled) {
        headLightsOn = enabled;
        train.data().set(TrainEntityDataKeys.dataHeadLights, headLightsOn);
    }

    public void setTailLightsOn(boolean enabled) {
        tailLightsOn = enabled;
        train.data().set(TrainEntityDataKeys.dataTailLights, tailLightsOn);
    }

    public boolean frontHeadLights() {
        return train.data().get(TrainEntityDataKeys.dataFrontHeadLights);
    }

    public boolean rearHeadLights() {
        return train.data().get(TrainEntityDataKeys.dataRearHeadLights);
    }

    public boolean frontTailLights() {
        return train.data().get(TrainEntityDataKeys.dataFrontTailLights);
    }

    public boolean rearTailLights() {
        return train.data().get(TrainEntityDataKeys.dataRearTailLights);
    }

    public void setLightFaces(boolean frontHead, boolean rearHead, boolean frontTail, boolean rearTail) {
        train.data().set(TrainEntityDataKeys.dataFrontHeadLights, frontHead);
        train.data().set(TrainEntityDataKeys.dataRearHeadLights, rearHead);
        train.data().set(TrainEntityDataKeys.dataFrontTailLights, frontTail);
        train.data().set(TrainEntityDataKeys.dataRearTailLights, rearTail);
    }

    public boolean isPantographRaised() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataPantographRaised) : pantographRaised;
    }

    public boolean isConsistPantographRaised() {
        return isPantographRaised() || train.data().get(TrainEntityDataKeys.dataConsistPantographRaised);
    }

    public void setPantographRaised(boolean raised) {
        boolean wasInitialized = pantographInitialized;
        pantographRaised = raised && train.getDefinition().hasPantograph();
        if (!wasInitialized) {
            pantographProgress = pantographRaised ? 1.0f : 0.0f;
        }

        pantographInitialized = true;
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataPantographRaised, pantographRaised);
            if (!wasInitialized) {
                train.data().set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
            }
        }
    }

    public void togglePantograph() {
        if (!train.getDefinition().hasPantograph()) {
            return;
        }

        setPantographRaised(!pantographRaised);
    }

    public float getPantographProgress() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataPantographProgress) : pantographProgress;
    }

    public void setPantographProgress(float progress) {
        pantographProgress = Mth.clamp(progress, 0.0f, 1.0f);
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    void tickPantograph() {
        if (!isServerSide()) {
            return;
        }

        ensurePantographInitialized();
        float target = pantographRaised ? 1.0f : 0.0f;
        float next = Mth.approach(pantographProgress, target, 0.08f);
        if (Math.abs(next - pantographProgress) > 1.0e-4f) {
            setPantographProgress(next);
        } else {
            train.data().set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    void ensurePantographInitialized() {
        if (isClientSide() || pantographInitialized) {
            return;
        }

        pantographRaised = train.getDefinition().hasPantograph();
        pantographProgress = pantographRaised ? 1.0f : 0.0f;
        pantographInitialized = true;
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataPantographRaised, pantographRaised);
            train.data().set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    public int getThrottleNotch() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataThrottle) : throttleNotch;
    }

    public void setThrottleNotch(int notch) {
        throttleNotch = notch;
    }

    public void addThrottleNotch(int throttleDelta) {
        int maxNotch = Math.max(1, train.getDefinition().powerNotches());
        throttleNotch = Mth.clamp(throttleNotch + throttleDelta, train.getEmergencyBrakeNotch(), maxNotch);
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataThrottle, throttleNotch);
        }
    }

    public double getCurrentAccelKmhPerSec() {
        return currentAccelKmhPerSec;
    }

    public double getMotorAccelKmhPerSec() {
        return motorAccelKmhPerSec;
    }

    public void setMotorAccelKmhPerSec(double accelKmhPerSec) {
        motorAccelKmhPerSec = accelKmhPerSec;
    }

    public double getScenarioRemainingDistance() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataScenarioRemainingDistance) : scenarioRemainingDistance;
    }

    public void setScenarioRemainingDistance(double remainingDistance) {
        scenarioRemainingDistance = remainingDistance;
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataScenarioRemainingDistance, (float) remainingDistance);
        }
    }

    public int getScenarioDwellTicksRemaining() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataScenarioDwellTicksRemaining) : scenarioDwellTicksRemaining;
    }

    public void setScenarioDwellTicksRemaining(int dwellTicksRemaining) {
        scenarioDwellTicksRemaining = Math.max(dwellTicksRemaining, 0);
        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataScenarioDwellTicksRemaining, scenarioDwellTicksRemaining);
        }
    }

    public void setForwardSign(int sign) {
        int nextForwardSign = sign >= 0 ? 1 : -1;
        if (forwardSign == nextForwardSign) {
            return;
        }

        forwardSign = nextForwardSign;
        if (reverser != 0) {
            driveSign = forwardSign * reverser;
        } else {
            driveSign = forwardSign;
        }

        train.setFrontDistance(Double.NaN);
        train.setRearDistance(Double.NaN);
        train.rail().ensureDistances();
        if (isServerSide()) {
            train.rail().updateFromBogies();
        }
    }

    public void setForwardSignLocal(int sign) {
        forwardSign = sign >= 0 ? 1 : -1;
    }

    public int getForwardSign() {
        return forwardSign;
    }

    public int getReverser() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataReverser) : reverser;
    }

    public int getDriveSign() {
        return driveSign;
    }

    public void setDriveSignLocal(int sign) {
        driveSign = sign >= 0 ? 1 : -1;
    }

    public boolean setReverser(int reverserDirection) {
        int nextReverser = Mth.clamp(reverserDirection, -1, 1);
        double speedKmh = Math.abs(train.getSpeed() * 72.0);
        if (speedKmh > 0.5) {
            return false;
        }

        reverser = nextReverser;
        if (nextReverser != 0) {
            driveSign = forwardSign * nextReverser;
        }

        if (driveSign == 0) {
            driveSign = forwardSign;
        }

        if (isServerSide()) {
            train.data().set(TrainEntityDataKeys.dataReverser, reverser);
        }

        return true;
    }

    public void setReverserLocal(int reverserDirection) {
        reverser = Mth.clamp(reverserDirection, -1, 1);
        if (reverser != 0) {
            driveSign = forwardSign * reverser;
        }

        if (driveSign == 0) {
            driveSign = forwardSign;
        }
    }

    public static final class DoorState {
        private boolean target;
        private float progress;
        private float progressO;
        private boolean targetO;
        private int delayTicks;

        public boolean isTargetOpen() {
            return target;
        }

        public void setTargetOpen(boolean open) {
            target = open;
        }

        public float getProgress() {
            return progress;
        }

        public void setProgress(float progress) {
            this.progress = progress;
        }

        public float getProgressO() {
            return progressO;
        }

        public void setProgressO(float progress) {
            progressO = progress;
        }

        public boolean isTargetPreviousOpen() {
            return targetO;
        }

        public void setTargetPreviousOpen(boolean open) {
            targetO = open;
        }

        public int getDelayTicks() {
            return delayTicks;
        }

        public void setDelayTicks(int delayTicks) {
            this.delayTicks = delayTicks;
        }

        public void decrementDelayTicks() {
            if (delayTicks > 0) {
                delayTicks--;
            }
        }
    }
}
