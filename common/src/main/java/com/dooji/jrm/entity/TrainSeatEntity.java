package com.dooji.jrm.entity;

import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public class TrainSeatEntity extends Entity {
    private static final EntityDataAccessor<Integer> trainEntityId = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> seatType = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> seatFacing = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> seatOffsetX = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> seatOffsetY = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> seatOffsetZ = SynchedEntityData.defineId(TrainSeatEntity.class, EntityDataSerializers.FLOAT);
    private static final int maxMissingTicks = 40;
    private static final double trainLookupRange = 64.0;
    private static final double seatRiderOffset = -0.6;
    private TrainEntity cachedTrain;
    private UUID trainUuid;
    private int missingTrainTicks;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYRot;
    private float lerpXRot;

    public TrainSeatEntity(EntityType<? extends TrainSeatEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(trainEntityId, -1);
        builder.define(seatType, (byte) 0);
        builder.define(seatFacing, (byte) 0);
        builder.define(seatOffsetX, 0.0f);
        builder.define(seatOffsetY, 0.0f);
        builder.define(seatOffsetZ, 0.0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("TrainId")) {
            trainUuid = tag.getUUID("TrainId");
        }

        if (tag.contains("SeatType")) {
            byte type = tag.getByte("SeatType");
            this.entityData.set(seatType, type);
        }

        if (tag.contains("SeatFacing")) {
            byte facing = tag.getByte("SeatFacing");
            this.entityData.set(seatFacing, facing);
        }

        float seatOffsetXValue = (float) tag.getDouble("SeatX");
        float seatOffsetYValue = (float) tag.getDouble("SeatY");
        float seatOffsetZValue = (float) tag.getDouble("SeatZ");
        this.entityData.set(seatOffsetX, seatOffsetXValue);
        this.entityData.set(seatOffsetY, seatOffsetYValue);
        this.entityData.set(seatOffsetZ, seatOffsetZValue);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (trainUuid != null) {
            tag.putUUID("TrainId", trainUuid);
        }

        tag.putByte("SeatType", this.entityData.get(seatType));
        tag.putByte("SeatFacing", this.entityData.get(seatFacing));
        Vec3 offset = getSyncedOffset();
        tag.putDouble("SeatX", offset.x);
        tag.putDouble("SeatY", offset.y);
        tag.putDouble("SeatZ", offset.z);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            tickClientSeat();
            return;
        }

        tickServerSeat();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(0.6f, 0.9f);
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        Vec3 ridingPosition = super.getPassengerRidingPosition(passenger);
        TrainEntity train = getTrain();
        if (train == null) {
            return ridingPosition.add(0.0, seatRiderOffset, 0.0);
        }

        double offsetY = ridingPosition.y - getY() + seatRiderOffset;
        Vec3 offset = TrainBodyPose.ofBogieEntityIds(train, 1.0f).localDirectionToWorld(new Vec3(0.0, offsetY, 0.0));
        return position().add(offset);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        TrainEntity train = getTrain();
        if (passenger instanceof ServerPlayer player && train != null && !train.isRemoved()) {
            Vec3 position = train.walking().dismountPlayer(player);
            if (position != null) {
                return position;
            }
        }

        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (!getPassengers().isEmpty()) {
            return InteractionResult.PASS;
        }

        TrainEntity train = getTrain();
        if (getSeatType().isDriver() && ScenarioTrainDriverController.isDriverEnabled(train)) {
            return InteractionResult.PASS;
        }

        return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    public void setTrain(TrainEntity train) {
        cacheTrain(train);
        trainUuid = train.getUUID();
        this.entityData.set(trainEntityId, train.getId());
        updateFromTrain(train);
    }

    public TrainEntity getTrain() {
        if (cachedTrain != null && !cachedTrain.isRemoved()) {
            return cachedTrain;
        }

        TrainEntity train = findTrainByEntityId();
        if (train != null) {
            return train;
        }

        return findTrainByUuid();
    }

    public void setSeatDefinition(TrainSeatDefinition seat) {
        Vec3 seatOffset = seat.offset();
        this.entityData.set(seatType, (byte) seat.type().ordinal());
        this.entityData.set(seatFacing, (byte) seat.facing().ordinal());
        this.entityData.set(seatOffsetX, (float) seatOffset.x);
        this.entityData.set(seatOffsetY, (float) seatOffset.y);
        this.entityData.set(seatOffsetZ, (float) seatOffset.z);
    }

    public TrainSeatType getSeatType() {
        byte raw = this.entityData.get(seatType);
        TrainSeatType[] values = TrainSeatType.values();
        if (raw < 0 || raw >= values.length) {
            return TrainSeatType.PASSENGER;
        }

        return values[raw];
    }

    public TrainSeatFacing getSeatFacing() {
        byte raw = this.entityData.get(seatFacing);
        TrainSeatFacing[] values = TrainSeatFacing.values();
        if (raw < 0 || raw >= values.length) {
            return TrainSeatFacing.FRONT;
        }

        return values[raw];
    }

    public Vec3 getLocalOffset() {
        return getSyncedOffset();
    }

    private void tickClientSeat() {
        Vec3 positionBefore = position();
        TrainEntity train = getTrain();
        if (train != null) {
            if (!updateFromBogiesClient(train)) {
                updateFromTrain(train);
            }
        } else {
            runLerp();
        }

        setDeltaMovement(position().subtract(positionBefore));
    }

    private void tickServerSeat() {
        TrainEntity train = getTrain();
        if (train == null) {
            missingTrainTicks++;
            if (missingTrainTicks >= maxMissingTicks) {
                discard();
            }

            return;
        }

        missingTrainTicks = 0;
        updateFromTrain(train);
    }

    private TrainEntity findTrainByEntityId() {
        int trainEntityIdValue = this.entityData.get(trainEntityId);
        if (trainEntityIdValue == -1) {
            return null;
        }

        Entity entity = level().getEntity(trainEntityIdValue);
        if (entity instanceof TrainEntity train) {
            return cacheTrain(train);
        }

        return null;
    }

    private TrainEntity findTrainByUuid() {
        if (trainUuid == null) {
            return null;
        }

        Vec3 pos = position();
        AABB aabb = new AABB(pos.x - trainLookupRange, pos.y - trainLookupRange, pos.z - trainLookupRange, pos.x + trainLookupRange, pos.y + trainLookupRange, pos.z + trainLookupRange);
        List<TrainEntity> trains = level().getEntitiesOfClass(TrainEntity.class, aabb);
        for (TrainEntity train : trains) {
            if (trainUuid.equals(train.getUUID())) {
                cacheTrain(train);
                this.entityData.set(trainEntityId, train.getId());
                return train;
            }
        }

        return null;
    }

    private TrainEntity cacheTrain(TrainEntity train) {
        cachedTrain = train;
        return train;
    }

    private void updateFromTrain(TrainEntity train) {
        applySeatPose(TrainBodyPose.ofBogieEntityIds(train, 1.0f));
    }

    private boolean updateFromBogiesClient(TrainEntity train) {
        if (train.level() == null) {
            return false;
        }

        int frontId = train.getFrontBogieEntityId();
        int rearId = train.getRearBogieEntityId();
        if (frontId == -1 || rearId == -1) {
            return false;
        }

        Entity front = train.level().getEntity(frontId);
        Entity rear = train.level().getEntity(rearId);
        if (!(front instanceof TrainBogieEntity) || !(rear instanceof TrainBogieEntity)) {
            return false;
        }

        TrainBogieEntity frontBogie = (TrainBogieEntity) front;
        TrainBogieEntity rearBogie = (TrainBogieEntity) rear;
        frontBogie.updateClientRailPoseForSeatSampling();
        rearBogie.updateClientRailPoseForSeatSampling();
        Vec3 frontPos = frontBogie.position();
        Vec3 rearPos = rearBogie.position();
        Vec3 direction = frontPos.subtract(rearPos);
        if (direction.lengthSqr() < 1e-9) {
            return false;
        }
        
        applySeatPose(TrainBodyPose.ofBogies(train, frontBogie, rearBogie, 1.0f));
        return true;
    }

    private void applySeatPose(TrainBodyPose bodyPose) {
        Vec3 seatPosition = bodyPose.localToWorld(getSyncedOffset());
        setPos(seatPosition.x, seatPosition.y, seatPosition.z);

        setYRot(bodyPose.bodyYawDegrees());
        setXRot(bodyPose.bodyPitchDegrees());
    }

    private Vec3 getSyncedOffset() {
        return new Vec3(this.entityData.get(seatOffsetX), this.entityData.get(seatOffsetY), this.entityData.get(seatOffsetZ));
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = 1;
    }

    private void runLerp() {
        if (lerpSteps > 0) {
            double factor = 1.0 / lerpSteps;
            double nextXPosition = getX() + (lerpX - getX()) * factor;
            double nextYPosition = getY() + (lerpY - getY()) * factor;
            double nextZPosition = getZ() + (lerpZ - getZ()) * factor;
            float nextYaw = (float) (getYRot() + Mth.wrapDegrees(lerpYRot - getYRot()) * factor);
            float nextPitch = (float) (getXRot() + (lerpXRot - getXRot()) * factor);
            lerpSteps--;
            setPos(nextXPosition, nextYPosition, nextZPosition);
            setYRot(nextYaw);
            setXRot(nextPitch);
        }
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction callback) {
        super.positionRider(passenger, callback);
        float yawDelta = Mth.wrapDegrees(this.getYRot() - this.yRotO);
        if (Math.abs(yawDelta) > 1.0e-5F) {
            passenger.setYRot(passenger.getYRot() + yawDelta);
            if (passenger instanceof LivingEntity living) {
                living.setYHeadRot(living.getYHeadRot() + yawDelta);
                living.setYBodyRot(living.yBodyRot + yawDelta);
            }
        }
    }
}
