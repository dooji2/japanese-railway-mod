package com.dooji.jrm.network;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public final class TrainControlHandlers {
    private TrainControlHandlers() {
    }

    public static Integer resolveHornTrainId(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return null;
        }

        return train.getId();
    }

    public static void applyThrottle(ServerPlayer player, int throttleDelta) {
        TrainEntity train = resolveDriverTrain(player);
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return;
        }

        target.control().addThrottleNotch(throttleDelta);
    }

    public static void applyReverser(ServerPlayer player, int reverserDirection) {
        if (player == null || player.isSpectator()) {
            return;
        }

        if (!(player.getVehicle() instanceof TrainSeatEntity seat)) {
            return;
        }

        if (!seat.getSeatType().isDriver()) {
            return;
        }

        TrainEntity train = seat.getTrain();
        TrainEntity target = resolveCommandTrain(train);
        if (train == null || target == null) {
            return;
        }

        int mappedDirection = reverserDirection;
        if (seat.getSeatFacing() == TrainSeatFacing.BACK) {
            mappedDirection = -mappedDirection;
        }

        int targetDirection = mappedDirection;
        if (target != train) {
            int desiredDriveSign = train.control().getForwardSign() * mappedDirection;
            targetDirection = desiredDriveSign * target.control().getForwardSign();
        }

        target.control().setReverser(targetDirection);
    }

    public static void applyDoor(ServerPlayer player, byte doorSideRaw) {
        TrainEntity train = resolveDriverTrain(player);
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return;
        }

        TrainDoorSide doorSide = doorSideRaw == 0 ? TrainDoorSide.LEFT : TrainDoorSide.RIGHT;
        if (!ScenarioTrainDriverController.allowRequiredScheduleDoorToggle(target, doorSide)) {
            return;
        }

        target.control().toggleDoor(doorSide);
    }

    public static void acknowledgeAts(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return;
        }

        target.ats().acknowledge();
    }

    public static void toggleInteriorLights(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return;
        }

        target.control().toggleInteriorLights();
    }

    public static void toggleHeadTailLights(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return;
        }

        target.control().toggleHeadTailLights();
    }

    public static void togglePantograph(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist == null) {
            TrainEntity target = resolvePantographTrain(train);
            if (target == null) {
                return;
            }

            target.control().togglePantograph();
            return;
        }

        TrainEntity target = resolvePantographTrain(train);
        if (target == null) {
            return;
        }

        boolean raised = !target.control().isPantographRaised();
        for (TrainConsist.CarState car : consist.cars()) {
            if (car.definition().hasPantograph()) {
                car.train().control().setPantographRaised(raised);
            }
        }
    }

    public static void takeLead(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        if (TrainConsistManager.setLead(train)) {
            player.displayClientMessage(Component.translatable("message.jrm.train.lead_set_current"), true);
        }
    }

    public static void applySpeedLimit(ServerPlayer player, BlockPos blockPos, int speedLimit) {
        if (player == null || player.isSpectator()) {
            return;
        }

        if (!player.level().isLoaded(blockPos)) {
            return;
        }

        if (player.distanceToSqr(Vec3.atCenterOf(blockPos)) > 64.0) {
            return;
        }

        BlockEntity blockEntity = player.level().getBlockEntity(blockPos);
        if (!(blockEntity instanceof AbstractSpeedLimitSignBlockEntity signBlockEntity)) {
            return;
        }

        signBlockEntity.setSpeedLimit(speedLimit);
    }

    public static TrainEntity resolveDriverTrain(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return null;
        }

        if (!(player.getVehicle() instanceof TrainSeatEntity seat)) {
            return null;
        }

        if (!seat.getSeatType().isDriver()) {
            return null;
        }

        return seat.getTrain();
    }

    private static TrainEntity resolveCommandTrain(TrainEntity train) {
        if (train == null) {
            return null;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist == null) {
            return train;
        }

        TrainEntity lead = consist.lead();
        return lead != null ? lead : train;
    }

    private static TrainEntity resolvePantographTrain(TrainEntity train) {
        TrainEntity target = resolveCommandTrain(train);
        if (target == null) {
            return null;
        }

        if (target.getDefinition().hasPantograph()) {
            return target;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist == null) {
            return target;
        }

        for (TrainConsist.CarState car : consist.cars()) {
            if (car.definition().hasPantograph()) {
                return car.train();
            }
        }

        return target;
    }
}
