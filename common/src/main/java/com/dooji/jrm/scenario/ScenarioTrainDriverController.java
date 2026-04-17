package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class ScenarioTrainDriverController {
    private ScenarioTrainDriverController() {
    }

    public static ScenarioTrainDriverRegistry.DriverState state(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return ScenarioTrainDriverRegistry.DriverState.disabled();
        }

        return ScenarioTrainDriverRegistry.get(level).state(consistId);
    }

    public static boolean isDriverEnabled(TrainEntity train) {
        if (train == null) {
            return false;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        return consistId != null && ScenarioTrainDriverRegistry.get(train.level()).state(consistId).enabled();
    }

    public static void setEnabled(Level level, UUID consistId, boolean enabled) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        driverRegistry.setEnabled(consistId, enabled);
        if (!enabled) {
            stop(level, consistId);
        }
    }

    public static void setLoopRoute(Level level, UUID consistId, boolean loopRoute) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverRegistry.get(level).setLoopRoute(consistId, loopRoute);
    }

    public static boolean start(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(serverLevel);
        ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
        if (!driverState.running()) {
            return false;
        }

        boolean resumed = ScenarioTrainAiController.resume(serverLevel, consistId);
        if (!resumed && driverRegistry.state(consistId).running()) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
        }

        return resumed || ScenarioTrainAiController.isRunning(serverLevel, consistId);
    }

    public static boolean startNow(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(serverLevel).state(consistId);
        if (!driverState.enabled()) {
            return false;
        }

        Vec3 searchCenter = findSearchCenter(serverLevel, consistId);
        if (searchCenter == null) {
            return false;
        }

        boolean started = ScenarioTrainAiController.start(serverLevel, searchCenter, consistId);
        if (!started && ScenarioTrainDriverRegistry.get(serverLevel).state(consistId).running()) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
        }

        return started || ScenarioTrainAiController.isRunning(serverLevel, consistId);
    }

    public static void stop(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainAiController.stop(level, consistId);
    }

    public static void onRouteChanged(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        if (!driverState.running() && !ScenarioTrainAiController.isRunning(level, consistId)) {
            return;
        }

        stop(level, consistId);
    }

    public static void tick(TrainEntity train) {
        if (train == null) {
            return;
        }

        Level level = train.level();
        UUID consistId = TrainConsistManager.getConsistId(train);
        if (level == null || consistId == null) {
            return;
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
        if (!driverState.enabled()) {
            if (ScenarioTrainAiController.isRunning(level, consistId)) {
                stop(level, consistId);
            }
            return;
        }

        if (!driverState.running()) {
            if (ScenarioTrainAiController.isRunning(level, consistId)) {
                stop(level, consistId);
            }
            return;
        }

        if (!ScenarioTrainAiController.isRunning(level, consistId) && !ScenarioTrainAiController.resume(serverLevel, consistId)) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
            if (!ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }
        }

        if (!ScenarioTrainAiController.isRunning(level, consistId)) {
            return;
        }

        ScenarioTrainAiController.tick(train);
        if (!ScenarioTrainAiController.isRunning(level, consistId)) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
            if (!ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist == null || consist.isLead(train)) {
            ensureTrainDriver(train);
        }
    }

    private static void ensureTrainDriver(TrainEntity leadTrain) {
        if (!(leadTrain.level() instanceof ServerLevel serverLevel) || JRMEntities.trainDriver == null) {
            return;
        }

        TrainSeatFacing preferredFacing = leadTrain.getReverser() < 0 ? TrainSeatFacing.BACK : TrainSeatFacing.FRONT;
        TrainSeatEntity targetSeat = leadTrain.findDriverSeat(preferredFacing);
        if (targetSeat == null) {
            return;
        }

        if (!targetSeat.getPassengers().isEmpty()) {
            Entity passenger = targetSeat.getPassengers().get(0);
            if (passenger instanceof TrainDriverEntity) {
                return;
            }

            return;
        }

        TrainDriverEntity driver = new TrainDriverEntity(JRMEntities.trainDriver, serverLevel);
        driver.moveTo(targetSeat.getX(), targetSeat.getY(), targetSeat.getZ(), targetSeat.getYRot(), targetSeat.getXRot());
        if (!serverLevel.addFreshEntity(driver)) {
            driver.discard();
            return;
        }

        driver.startRiding(targetSeat, true);
    }

    private static Vec3 findSearchCenter(ServerLevel level, UUID consistId) {
        TrainEntity leadTrain = TrainConsistManager.getLead(level, consistId);
        if (leadTrain != null) {
            return leadTrain.position();
        }

        // TODO this is a bit insane but..
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof TrainEntity train)) {
                continue;
            }

            if (consistId.equals(TrainConsistManager.getConsistId(train))) {
                return train.position();
            }
        }

        return null;
    }
}
