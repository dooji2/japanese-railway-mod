package com.dooji.jrm.train.door;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.entity.TrainControlState;

public class TrainDoorSystem {
    public static void tickDoors(TrainEntity train) {
        TrainControlState control = train.control();
        control.setDoorLeftProgressO(control.getDoorLeftProgress());
        control.setDoorRightProgressO(control.getDoorRightProgress());

        if (train.level().isClientSide) {
            control.setDoorLeftTargetLocal(train.data().get(TrainEntityDataKeys.dataDoorLeftTarget));
            control.setDoorRightTargetLocal(train.data().get(TrainEntityDataKeys.dataDoorRightTarget));
            control.setDoorLeftProgress(train.data().get(TrainEntityDataKeys.dataDoorLeftProgress));
            control.setDoorRightProgress(train.data().get(TrainEntityDataKeys.dataDoorRightProgress));
            control.loadDoorStates(train.data().get(TrainEntityDataKeys.dataDoorStates));
            return;
        }

        TrainDoorConfig config = train.getDefinition().doors();
        double speedSeconds = config != null ? config.speedSeconds() : 0.0;
        double openDelaySeconds = config != null ? config.openDelaySeconds() : 0.0;
        double closeDelaySeconds = config != null ? config.closeDelaySeconds() : 0.0;

        if (!control.isLinePowered()) {
            control.syncDoorProgressToData();
            control.syncDoorStatesToData();
            return;
        }

        if (control.isDoorLeftTargetOpen() != control.isDoorLeftTargetPreviousOpen()) {
            control.setDoorLeftDelayTicks((int) Math.round((control.isDoorLeftTargetOpen() ? openDelaySeconds : closeDelaySeconds) * 20.0));
            control.setDoorLeftTargetPreviousOpen(control.isDoorLeftTargetOpen());
        }

        if (control.isDoorRightTargetOpen() != control.isDoorRightTargetPreviousOpen()) {
            control.setDoorRightDelayTicks((int) Math.round((control.isDoorRightTargetOpen() ? openDelaySeconds : closeDelaySeconds) * 20.0));
            control.setDoorRightTargetPreviousOpen(control.isDoorRightTargetOpen());
        }

        control.decrementDoorLeftDelayTicks();
        control.decrementDoorRightDelayTicks();

        float leftStep = resolveDoorStep(speedSeconds, control.getDoorLeftDelayTicks());
        float rightStep = resolveDoorStep(speedSeconds, control.getDoorRightDelayTicks());
        control.setDoorLeftProgress(moveToward(control.getDoorLeftProgress(), control.isDoorLeftTargetOpen() ? 1.0f : 0.0f, leftStep));
        control.setDoorRightProgress(moveToward(control.getDoorRightProgress(), control.isDoorRightTargetOpen() ? 1.0f : 0.0f, rightStep));

        for (TrainDoorPart door : config.parts()) {
            if (door.isEmpty()) {
                continue;
            }

            TrainControlState.DoorState state = control.doorState(door.id());
            state.setProgressO(state.getProgress());
            if (state.isTargetOpen() != state.isTargetPreviousOpen()) {
                state.setDelayTicks((int) Math.round((state.isTargetOpen() ? openDelaySeconds : closeDelaySeconds) * 20.0));
                state.setTargetPreviousOpen(state.isTargetOpen());
            }

            state.decrementDelayTicks();
            state.setProgress(moveToward(state.getProgress(), state.isTargetOpen() ? 1.0f : 0.0f, resolveDoorStep(speedSeconds, state.getDelayTicks())));
        }

        control.syncDoorProgressToData();
        control.syncDoorStatesToData();
    }

    private static float resolveDoorStep(double speedSeconds, int delayTicks) {
        if (delayTicks > 0) {
            return 0.0f;
        }

        return speedSeconds > 1.0e-6 ? (float) (1.0 / (speedSeconds * 20.0)) : 1.0f;
    }

    private static float moveToward(float value, float target, float step) {
        if (value < target) {
            return Math.min(target, value + step);
        }

        if (value > target) {
            return Math.max(target, value - step);
        }

        return value;
    }
}
