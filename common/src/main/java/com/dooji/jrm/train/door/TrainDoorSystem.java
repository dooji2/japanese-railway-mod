package com.dooji.jrm.train.door;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;

public class TrainDoorSystem {
    public static void tickDoors(TrainEntity train) {
        train.setDoorLeftProgressO(train.getDoorLeftProgress());
        train.setDoorRightProgressO(train.getDoorRightProgress());

        if (train.level().isClientSide) {
            train.setDoorLeftTargetLocal(train.data().get(TrainEntityDataKeys.dataDoorLeftTarget));
            train.setDoorRightTargetLocal(train.data().get(TrainEntityDataKeys.dataDoorRightTarget));
            train.setDoorLeftProgress(train.data().get(TrainEntityDataKeys.dataDoorLeftProgress));
            train.setDoorRightProgress(train.data().get(TrainEntityDataKeys.dataDoorRightProgress));
            return;
        }

        TrainDoorConfig config = train.getDefinition().doors();
        double speedSeconds = config != null ? config.speedSeconds() : 0.0;
        double openDelaySeconds = config != null ? config.openDelaySeconds() : 0.0;
        double closeDelaySeconds = config != null ? config.closeDelaySeconds() : 0.0;

        if (!train.isLinePowered()) {
            train.syncDoorProgressToData();
            return;
        }

        if (train.isDoorLeftTargetOpen() != train.isDoorLeftTargetPreviousOpen()) {
            train.setDoorLeftDelayTicks((int) Math.round((train.isDoorLeftTargetOpen() ? openDelaySeconds : closeDelaySeconds) * 20.0));
            train.setDoorLeftTargetPreviousOpen(train.isDoorLeftTargetOpen());
        }

        if (train.isDoorRightTargetOpen() != train.isDoorRightTargetPreviousOpen()) {
            train.setDoorRightDelayTicks((int) Math.round((train.isDoorRightTargetOpen() ? openDelaySeconds : closeDelaySeconds) * 20.0));
            train.setDoorRightTargetPreviousOpen(train.isDoorRightTargetOpen());
        }

        train.decrementDoorLeftDelayTicks();
        train.decrementDoorRightDelayTicks();

        float leftStep = resolveDoorStep(speedSeconds, train.getDoorLeftDelayTicks());
        float rightStep = resolveDoorStep(speedSeconds, train.getDoorRightDelayTicks());
        train.setDoorLeftProgress(moveToward(train.getDoorLeftProgress(), train.isDoorLeftTargetOpen() ? 1.0f : 0.0f, leftStep));
        train.setDoorRightProgress(moveToward(train.getDoorRightProgress(), train.isDoorRightTargetOpen() ? 1.0f : 0.0f, rightStep));

        train.syncDoorProgressToData();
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
