package com.dooji.jrm.network;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.rail.block.AbstractSpeedLimitSignBlockEntity;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public class TrainControlHandlers {
    public static Integer resolveHornTrainId(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return null;
        }

        return train.getId();
    }

    public static void applyThrottle(ServerPlayer player, int throttleDelta) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        train.addThrottleNotch(throttleDelta);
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
        if (train == null) {
            return;
        }

        int mappedDirection = reverserDirection;
        if (seat.getSeatFacing() == TrainSeatFacing.BACK) {
            mappedDirection = -mappedDirection;
        }

        train.setReverser(mappedDirection);
    }

    public static void applyDoor(ServerPlayer player, byte doorSideRaw) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        TrainDoorSide doorSide = doorSideRaw == 0 ? TrainDoorSide.LEFT : TrainDoorSide.RIGHT;
        train.toggleDoor(doorSide);
    }

    public static void acknowledgeAts(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        TrainEntity target = consist != null ? consist.lead() : train;
        if (target != null) {
            target.acknowledgeAts();
        }
    }

    public static void toggleInteriorLights(ServerPlayer player) {
        TrainEntity train = resolveDriverTrain(player);
        if (train == null) {
            return;
        }

        train.toggleInteriorLights();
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
}
