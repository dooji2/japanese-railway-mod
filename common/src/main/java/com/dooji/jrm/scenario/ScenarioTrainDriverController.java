package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class ScenarioTrainDriverController {
    private static final Map<ServerLevel, Long> dispatchTickByLevel = new WeakHashMap<>();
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

        if (ScenarioTrainAiController.isRunning(serverLevel, consistId)) {
            return true;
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

        if (ScenarioTrainAiController.isRunning(serverLevel, consistId)) {
            return true;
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
        driverState = ScenarioTrainDriverRegistry.get(serverLevel).state(consistId);
        if (!started && driverState.running()) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
        }

        return started || driverState.running();
    }

    public static boolean startSchedule(Level level, UUID consistId) {
        if (!(level instanceof ServerLevel serverLevel) || consistId == null) {
            return false;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(serverLevel);
        driverRegistry.setManualScheduleActive(consistId, true);
        clearAutomatedDrivers(serverLevel, consistId);

        if (ScenarioTrainAiController.isRunning(serverLevel, consistId)) {
            return true;
        }

        if (ScenarioTrainAiController.resume(serverLevel, consistId)) {
            return true;
        }

        Vec3 searchCenter = findSearchCenter(serverLevel, consistId);
        if (searchCenter == null) {
            driverRegistry.setManualScheduleActive(consistId, false);
            return false;
        }

        boolean started = ScenarioTrainAiController.start(serverLevel, searchCenter, consistId);
        if (!started && driverRegistry.state(consistId).running()) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
        }

        return started || driverRegistry.state(consistId).running() || ScenarioTrainAiController.isRunning(serverLevel, consistId);
    }

    public static void stop(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainAiController.stop(level, consistId, true);
    }

    public static void onRouteChanged(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
        if (!driverState.manualScheduleActive() && !driverState.running() && !ScenarioTrainAiController.isRunning(level, consistId)) {
            return;
        }

        stop(level, consistId);
        if (driverState.manualScheduleActive()) {
            driverRegistry.setManualScheduleActive(consistId, false);
        }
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

        if (ScenarioWorldState.isEditMode(serverLevel)) {
            return;
        }

        ScenarioTrainDriverRegistry driverRegistry = ScenarioTrainDriverRegistry.get(level);
        ScenarioTrainDriverRegistry.DriverState driverState = driverRegistry.state(consistId);
        if (!driverState.scheduleActive()) {
            if (ScenarioTrainAiController.isRunning(level, consistId)) {
                stop(level, consistId);
            }
            return;
        }

        if (!driverState.running()) {
            if (driverState.enabled()) {
                startNow(serverLevel, consistId);
                driverState = driverRegistry.state(consistId);
                if (driverState.running()) {
                    return;
                }
            }

            if (ScenarioTrainAiController.isRunning(level, consistId)) {
                stop(level, consistId);
            }
            return;
        }

        if (!ScenarioTrainAiController.isRunning(level, consistId) && !ScenarioTrainAiController.resume(serverLevel, consistId)) {
            long tick = serverLevel.getGameTime();
            Long previousTick = dispatchTickByLevel.put(serverLevel, tick);
            if (previousTick == null || previousTick != tick) {
                ScenarioTrainAiController.dispatchWaiting(serverLevel);
            }

            if (!ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }
        }

        if (!ScenarioTrainAiController.isRunning(level, consistId)) {
            return;
        }

        if (driverState.manualScheduleActive()) {
            ScenarioTrainManualDriving.tick(train);
        } else {
            ScenarioTrainAiController.tick(train);
        }

        if (!ScenarioTrainAiController.isRunning(level, consistId)) {
            ScenarioTrainAiController.dispatchWaiting(serverLevel);
            if (!ScenarioTrainAiController.isRunning(level, consistId)) {
                return;
            }
        }

        if (!driverState.manualScheduleActive()) {
            TrainConsist consist = TrainConsistManager.getConsist(train);
            if (consist == null || consist.isLead(train)) {
                ensureTrainDriver(train);
            }
        }
    }

    public static boolean allowRequiredScheduleDoorToggle(TrainEntity train, TrainDoorSide doorSide) {
        if (train == null || doorSide == TrainDoorSide.NONE || !(train.level() instanceof ServerLevel level)) {
            return true;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (consistId == null) {
            return true;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverRegistry.get(level).state(consistId);
        ScenarioTrainDriverRegistry.DriverRuntime driverRuntime = driverState.runtime();
        if (!driverState.manualScheduleActive() || driverRuntime == null || !driverRuntime.dwelling()) {
            return true;
        }

        boolean requiredLeft = "left".equals(driverRuntime.platformDoorSide()) || "both".equals(driverRuntime.platformDoorSide());
        boolean requiredRight = "right".equals(driverRuntime.platformDoorSide()) || "both".equals(driverRuntime.platformDoorSide());
        boolean requiredDoor = switch (doorSide) {
            case LEFT -> requiredLeft;
            case RIGHT -> requiredRight;
            case BOTH, NONE -> false;
        };
        if (!requiredDoor) {
            return true;
        }

        boolean currentlyOpen = switch (doorSide) {
            case LEFT -> train.control().isDoorLeftTargetOpen() || train.control().getDoorLeftProgress() > 1.0e-3f;
            case RIGHT -> train.control().isDoorRightTargetOpen() || train.control().getDoorRightProgress() > 1.0e-3f;
            case BOTH, NONE -> false;
        };
        if (driverRuntime.dwelling() && !driverRuntime.requiredPlatformDoorsOpened()) {
            return !currentlyOpen;
        }

        boolean dwellWindowActive = driverRuntime.dwelling() && driverRuntime.dwellTicksRemaining() > 0L;
        if (dwellWindowActive) {
            return !currentlyOpen;
        }

        return currentlyOpen;
    }

    private static void ensureTrainDriver(TrainEntity leadTrain) {
        if (!(leadTrain.level() instanceof ServerLevel serverLevel) || JRMEntities.trainDriver == null) {
            return;
        }

        TrainSeatFacing preferredFacing = leadTrain.control().getReverser() < 0 ? TrainSeatFacing.BACK : TrainSeatFacing.FRONT;
        TrainSeatEntity targetSeat = leadTrain.seats().findDriverSeat(preferredFacing);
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

    private static void clearAutomatedDrivers(ServerLevel level, UUID consistId) {
        if (level == null || consistId == null) {
            return;
        }

        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof TrainDriverEntity driverEntity)) {
                continue;
            }

            if (!(driverEntity.getVehicle() instanceof TrainSeatEntity seatEntity)) {
                continue;
            }

            TrainEntity train = seatEntity.getTrain();
            if (train == null || !consistId.equals(TrainConsistManager.getConsistId(train))) {
                continue;
            }

            driverEntity.discard();
        }
    }

    private static Vec3 findSearchCenter(ServerLevel level, UUID consistId) {
        TrainEntity leadTrain = TrainConsistManager.getLead(level, consistId);
        if (leadTrain != null) {
            return leadTrain.position();
        }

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
