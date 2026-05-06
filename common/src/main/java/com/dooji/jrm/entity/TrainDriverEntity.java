package com.dooji.jrm.entity;

import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

public class TrainDriverEntity extends PathfinderMob {
    public TrainDriverEntity(EntityType<? extends TrainDriverEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void tick() {
        super.tick();
        setNoGravity(true);
        setDeltaMovement(getDeltaMovement().scale(0.0));

        if (level().isClientSide) {
            return;
        }

        if (!(getVehicle() instanceof TrainSeatEntity seat)) {
            discard();
            return;
        }

        TrainEntity train = seat.getTrain();
        if (train == null || !seat.getSeatType().isDriver() || !ScenarioTrainDriverController.isDriverEnabled(train)) {
            discard();
            return;
        }

        UUID consistId = TrainConsistManager.getConsistId(train);
        if (consistId == null) {
            discard();
            return;
        }

        ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverController.state(level(), consistId);
        if (!driverState.running()) {
            discard();
            return;
        }

        TrainConsist consist = TrainConsistManager.getConsist(train);
        if (consist != null && !consist.isLead(train)) {
            discard();
            return;
        }

        TrainSeatFacing preferredFacing = train.control().getReverser() < 0 ? TrainSeatFacing.BACK : TrainSeatFacing.FRONT;
        if (seat.getSeatFacing() != preferredFacing) {
            discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }
}
