package com.dooji.jrm.entity;

import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class TrainSeatManager {
    private final TrainEntity train;
    private boolean seatsSpawned;
    private int seatSpawnDelay;

    TrainSeatManager(TrainEntity train) {
        this.train = train;
    }

    boolean hasSpawned() {
        return seatsSpawned;
    }

    public TrainSeatEntity findDriverSeat(TrainSeatFacing facing) {
        TrainDefinition def = train.getDefinition();
        double range = seatSearchRange(def);
        List<TrainSeatEntity> seats = findNearbySeatEntities(range);
        for (TrainSeatEntity seat : seats) {
            if (seat.getTrain() != train) {
                continue;
            }

            if (!seat.getSeatType().isDriver() || seat.getSeatFacing() != facing) {
                continue;
            }

            if (!seat.getPassengers().isEmpty()) {
                continue;
            }

            return seat;
        }

        return null;
    }

    public void scheduleSpawn() {
        if (train.level() != null && !train.level().isClientSide) {
            seatsSpawned = false;
            seatSpawnDelay = 8;
        }
    }

    void tickSpawn() {
        if (seatsSpawned || train.level() == null || train.level().isClientSide) {
            return;
        }

        if (seatSpawnDelay > 0) {
            seatSpawnDelay--;
            return;
        }

        spawnSeats();
    }

    public void discardOwnedSeats() {
        TrainDefinition def = train.getDefinition();
        double range = seatSearchRange(def);
        discardOwnedSeats(range);
    }

    public void discardOwnedSeats(double bodyLengthRange) {
        double range = Math.max(8.0, bodyLengthRange * 0.75);
        List<TrainSeatEntity> seats = findNearbySeatEntities(range);
        for (TrainSeatEntity seat : seats) {
            if (isOwnedSeat(seat)) {
                seat.discard();
            }
        }
    }

    private void spawnSeats() {
        TrainDefinition def = train.getDefinition();
        List<TrainSeatDefinition> seats = def.seats();
        if (seats.isEmpty()) {
            seatsSpawned = true;
            return;
        }

        if (hasSeatEntities(def)) {
            seatsSpawned = true;
            return;
        }

        for (TrainSeatDefinition seat : seats) {
            TrainSeatEntity seatEntity = new TrainSeatEntity(JRMEntities.trainSeat, train.level());
            seatEntity.setTrain(train);
            seatEntity.setSeatDefinition(seat);
            if (!train.level().addFreshEntity(seatEntity)) {
                seatEntity.discard();
            }
        }

        seatsSpawned = true;
    }

    private boolean hasSeatEntities(TrainDefinition def) {
        double range = seatSearchRange(def);
        List<TrainSeatEntity> seats = findNearbySeatEntities(range);
        for (TrainSeatEntity seat : seats) {
            if (isOwnedSeat(seat)) {
                return true;
            }
        }

        return false;
    }

    private boolean isOwnedSeat(TrainSeatEntity seat) {
        return seat.getTrain() == train;
    }

    private double seatSearchRange(TrainDefinition def) {
        return Math.max(8.0, def.bodyLength() * 0.75);
    }

    private List<TrainSeatEntity> findNearbySeatEntities(double range) {
        Vec3 pos = train.position();
        AABB aabb = new AABB(pos.x - range, pos.y - range, pos.z - range, pos.x + range, pos.y + range, pos.z + range);
        return train.level().getEntitiesOfClass(TrainSeatEntity.class, aabb);
    }
}
