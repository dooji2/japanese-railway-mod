package com.dooji.jrm.entity;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainCouplingManager;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.TrainChunkLoader;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainPersistence;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import com.dooji.jrm.train.door.TrainDoorSystem;
import com.dooji.jrm.train.safety.ats.TrainAtsSystem;
import com.dooji.jrm.train.simulation.TrainBrakeSystem;
import com.dooji.jrm.train.simulation.TrainMotionSystem;
import com.dooji.jrm.train.walk.TrainWalkingController;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import com.dooji.jrm.train.walk.TrainCollisionResolver;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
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

public class TrainEntity extends Entity {
    static {
        TrainEntityDataKeys.init();
    }

    public static final double massRef = 30.0;
    public static final double gradeGravity = 9.80665 / 400.0;
    public static final double compressorRateKpaPerSec = 5.0;

    public static final int atsStateNone = 0;
    public static final int atsStateWarning = 1;
    public static final int atsStateEmergency = 2;
    public static final int atsStatePWarning = 3;
    public static final int atsStatePService = 4;
    public static final int atsStatePEmergency = 5;

    public static final double atsSpeedToleranceKmh = 0.5;
    public static final double atsReleaseHysteresisKmh = 0.5;
    public static final double atsPServiceOnKmh = 1.0;
    public static final double atsPServiceOffKmh = 2.0;

    public static final int atsEmergencyDelayTicks = 40;
    public static final int atsSAckWindowTicks = 5 * 20;
    public static final int atsPAckWindowTicks = 5 * 20;

    public static final double atsBeaconCrossEps = 0.1;
    public static final double atsBeaconClearEps = 0.5;

    public static final int atsPSourceNone = 0;
    public static final int atsPSourceSpeedLimit = 1;
    public static final int atsPSourceSignal = 2;

    public static final double atsBlockToM = 1.0;

    private RailAnchor railAnchor;
    private double frontDistance = Double.NaN;
    private double rearDistance = Double.NaN;

    private double speed;

    private Vec3 lastRailDir = new Vec3(0.0, 0.0, 1.0);

    private ResourceLocation trainType = TrainRegistry.defaultTrainId;
    private TrainDefinition runtimeDefinition;
    private UUID frontBogieUuid;
    private UUID rearBogieUuid;
    private UUID consistId = UUID.randomUUID();
    private double railHeight;

    private final TrainControlState control = new TrainControlState(this);
    private final TrainBrakeState brakes = new TrainBrakeState(this);
    private final TrainAtsState ats = new TrainAtsState(this);
    private final TrainSafetyState safety = new TrainSafetyState(this);
    private final TrainSeatManager seats = new TrainSeatManager(this);
    private final TrainRailState railState = new TrainRailState(this);
    private final TrainBodyMotionState bodyMotion = new TrainBodyMotionState(this);
    private final TrainWalkingController walking = new TrainWalkingController(this);

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYRot;
    private float lerpXRot;
    private UUID pendingConsistLead;
    private int pendingConsistIndex = -1;
    private int pendingConsistSize = 1;
    private boolean pendingConsistInverted;
    private boolean placementRefreshPending;
    private int missingBogieRecoveryTicks;
    private double couplerFrontOffsetOverride = Double.NaN;
    private double couplerRearOffsetOverride = Double.NaN;

    public TrainEntity(EntityType<? extends TrainEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
        this.speed = 0.0;
    }

    public SynchedEntityData data() {
        return entityData;
    }

    public TrainControlState control() {
        return control;
    }

    public TrainBrakeState brakes() {
        return brakes;
    }

    public TrainAtsState ats() {
        return ats;
    }

    public TrainSafetyState safety() {
        return safety;
    }

    public TrainSeatManager seats() {
        return seats;
    }

    public TrainRailState rail() {
        return railState;
    }

    public UUID getConsistId() {
        if (level().isClientSide) {
            String syncedConsistId = entityData.get(TrainEntityDataKeys.dataConsistId);
            if (!syncedConsistId.isBlank()) {
                try {
                    return UUID.fromString(syncedConsistId);
                } catch (IllegalArgumentException exception) {
                    Constants.LOGGER.warn("Ignoring invalid synced consist id {}", syncedConsistId, exception);
                }
            }

            return null;
        }

        return consistId;
    }

    public void setConsistId(UUID consistId) {
        this.consistId = consistId;
        if (isServerSide()) {
            syncConsistIdData();
        }
    }

    private boolean isServerSide() {
        return !level().isClientSide;
    }

    private void syncSpeedData() {
        entityData.set(TrainEntityDataKeys.dataSpeed, (float) speed);
    }

    private void syncConsistIdData() {
        entityData.set(TrainEntityDataKeys.dataConsistId, consistId == null ? "" : consistId.toString());
    }

    void syncBogieEntityIds(TrainBogieEntity front, TrainBogieEntity rear) {
        if (front != null && !front.isFront()) {
            front.setIsFront(true);
        }

        if (front != null && entityData.get(TrainEntityDataKeys.frontBogieId) != front.getId()) {
            entityData.set(TrainEntityDataKeys.frontBogieId, front.getId());
        }

        if (rear != null && rear.isFront()) {
            rear.setIsFront(false);
        }

        if (rear != null && entityData.get(TrainEntityDataKeys.rearBogieId) != rear.getId()) {
            entityData.set(TrainEntityDataKeys.rearBogieId, rear.getId());
        }
    }

    private void resetMotionState() {
        this.speed = 0.0;
        this.syncSpeedData();
        control.resetMotionState();
        bodyMotion.reset();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        TrainEntityDataKeys.define(builder);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        TrainPersistence.read(this, tag);
        if (isServerSide()) {
            syncConsistIdData();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        TrainPersistence.write(this, tag);
    }

    @Override
    public void tick() {
        super.tick();
        control.tickPantograph();

        if (isServerSide()) {
            syncConsistIdIfNeeded();
        }

        if (level().isClientSide) {
            tickClientTrain();
            return;
        }

        tickServerTrain();
        TrainSnapshotRegistry.update(this);
    }

    private void syncConsistIdIfNeeded() {
        String syncedConsistId = entityData.get(TrainEntityDataKeys.dataConsistId);
        String expectedConsistId = consistId == null ? "" : consistId.toString();
        if (!expectedConsistId.equals(syncedConsistId)) {
            syncConsistIdData();
        }
    }

    private void tickClientTrain() {
        tickDoors();
        bodyMotion.capturePreviousClientState();
        bodyMotion.pullClientStateFromData();

        control.updateCurrentAccel(getSpeed());
        Vec3 previousPosition = position();
        runLerp();
        setDeltaMovement(position().subtract(previousPosition));
    }

    private void tickServerTrain() {
        TrainChunkLoader.update(this);
        if (railAnchor == null) {
            walking.tickServer();
            return;
        }

        resolvePendingConsist();

        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        syncBogieEntityIds(front, rear);

        if (placementRefreshPending && front != null && rear != null) {
            railState.updateTrainTypePlacement(getDefinition());
            front = findBogie(frontBogieUuid);
            rear = findBogie(rearBogieUuid);
            syncBogieEntityIds(front, rear);
            placementRefreshPending = false;
        }

        if (handleMissingBogies(front, rear)) {
            return;
        }

        TrainCouplingManager.tick(level());
        ScenarioTrainDriverController.tick(this);
        TrainConsist consist = getConsist();
        updateServerSpeedState(consist, front);
        tickDoors();
        tickServerRailMovement(consist, front, rear);
        seats.tickSpawn();
        bodyMotion.updateSuspension(front, rear);
        control.updateCurrentAccel(speed);
        walking.tickServer();
    }

    private void resolvePendingConsist() {
        TrainConsist consist = getConsist();
        if (consist != null || pendingConsistLead == null) {
            return;
        }

        boolean rebuilt = TrainConsistManager.registerPending(this, pendingConsistLead, pendingConsistIndex, pendingConsistSize, pendingConsistInverted);
        if (!rebuilt) {
            return;
        }

        pendingConsistLead = null;
        pendingConsistIndex = -1;
        pendingConsistSize = 1;
        pendingConsistInverted = false;
    }

    private boolean handleMissingBogies(TrainBogieEntity front, TrainBogieEntity rear) {
        if (front != null && rear != null) {
            missingBogieRecoveryTicks = 0;
            return false;
        }

        missingBogieRecoveryTicks++;
        boolean waitingForKnownBogies = frontBogieUuid != null || rearBogieUuid != null;
        if (!waitingForKnownBogies) {
            RailTrace railTrace = ensureRailTrace();
            if (railTrace != null && !Double.isNaN(frontDistance) && !Double.isNaN(rearDistance)) {
                railState.initializePlacement(railTrace, frontDistance, rearDistance);
            }
        }

        if (missingBogieRecoveryTicks >= 40) {
            recoverBogies();
        }

        return true;
    }

    private void updateServerSpeedState(TrainConsist consist, TrainBogieEntity front) {
        if (consist == null) {
            updateSpeedLimitAndAts(front);
            TrainMotionSystem.updateSpeed(this);
            return;
        }

        if (consist.isLead(this)) {
            updateSpeedLimitAndAts(front);
            updateSpeedWithConsist(consist);
            return;
        }

        if (consist.lead() != null) {
            speed = consist.lead().getSpeed();
            syncSpeedData();
        }
    }

    private void tickServerRailMovement(TrainConsist consist, TrainBogieEntity front, TrainBogieEntity rear) {
        Vec3 previousPosition = position();
        Vec3 previousRailDirection = getRailDirection();
        double travelDelta = speed * resolveTravelSign(consist);

        if (consist != null) {
            moveWithConsist(consist, travelDelta, front, rear);
        } else {
            moveSingleCar(front, rear, travelDelta);
        }

        setDeltaMovement(position().subtract(previousPosition));
        markScenarioMapDirtyIfNeeded(previousPosition, previousRailDirection);
    }

    private int resolveTravelSign(TrainConsist consist) {
        if (consist != null && consist.lead() != null) {
            return consist.lead().control().getDriveSign();
        }

        return control.getDriveSign();
    }

    private void moveWithConsist(TrainConsist consist, double travelDelta, TrainBogieEntity front, TrainBogieEntity rear) {
        if (!consist.isLead(this)) {
            railState.updateFromBogies(front, rear);
            return;
        }

        TrainConsistManager.advanceConsist(consist, travelDelta);
        if (hasBlockedCar(consist)) {
            resetBlockedConsistCars(consist);
        }
    }

    private void moveSingleCar(TrainBogieEntity front, TrainBogieEntity rear, double travelDelta) {
        front.advance(travelDelta);
        rear.advance(travelDelta);
        if (front.isBlocked() || rear.isBlocked()) {
            resetMotionState();
        }

        railState.updateFromBogies(front, rear);
    }

    private boolean hasBlockedCar(TrainConsist consist) {
        for (TrainConsist.CarState car : consist.cars()) {
            if (car.train().hasBlockedBogies()) {
                return true;
            }
        }

        return false;
    }

    private void resetBlockedConsistCars(TrainConsist consist) {
        for (TrainConsist.CarState car : consist.cars()) {
            car.train().resetMotionState();
        }
    }

    private void markScenarioMapDirtyIfNeeded(Vec3 previousPosition, Vec3 previousRailDirection) {
        Vec3 currentRailDirection = getRailDirection();
        if (Math.abs(getX() - previousPosition.x) > 1.0e-4
                || Math.abs(getZ() - previousPosition.z) > 1.0e-4
                || Math.abs(currentRailDirection.x - previousRailDirection.x) > 1.0e-4
                || Math.abs(currentRailDirection.z - previousRailDirection.z) > 1.0e-4) {
            ScenarioMapPushManager.markDirty(level());
        }
    }

    private void updateSpeedWithConsist(TrainConsist consist) {
        TrainMotionSystem.updateSpeedWithConsist(this, consist);
    }

    private TrainConsist getConsist() {
        return TrainConsistManager.getConsist(this);
    }

    boolean isInvertedInConsist() {
        TrainConsist consist = getConsist();
        if (consist == null) {
            return false;
        }

        int index = consist.indexOf(this);
        if (index < 0 || index >= consist.cars().size()) {
            return false;
        }

        return consist.cars().get(index).inverted();
    }

    private void tickDoors() {
        TrainDoorSystem.tickDoors(this);
    }

    private void updateSpeedLimitAndAts(TrainBogieEntity front) {
        TrainAtsSystem.updateSpeedLimitAndAts(this, front);
    }

    public int getFrontBogieEntityId() {
        return entityData.get(TrainEntityDataKeys.frontBogieId);
    }

    public int getRearBogieEntityId() {
        return entityData.get(TrainEntityDataKeys.rearBogieId);
    }

    @Override
    public void remove(RemovalReason reason) {
        walking.onRemoved();
        if (level() != null && !level().isClientSide) {
            ScenarioMapPushManager.markDirty(level());
            TrainChunkLoader.clear(this);
            TrainConsistManager.onTrainRemoved(this);
            if (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION) {
                TrainSnapshotRegistry.remove(level(), getUUID());
            }
        }

        super.remove(reason);
        if (level() == null || level().isClientSide) {
            return;
        }

        railState.discardBogies();
        seats.discardOwnedSeats();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        TrainDefinition def = getDefinition();
        return EntityDimensions.scalable(def.bodyWidth(), def.bodyHeight());
    }

    public float getBodyRoll(float partialTicks) {
        return bodyMotion.bodyRoll(partialTicks);
    }

    public float getBodyPitch(float partialTicks) {
        return bodyMotion.bodyPitch(partialTicks);
    }

    public float getBodyHeave(float partialTicks) {
        return bodyMotion.bodyHeave(partialTicks);
    }

    public float getBodySway(float partialTicks) {
        return bodyMotion.bodySway(partialTicks);
    }

    public float getBodyHuntYaw(float partialTicks) {
        return bodyMotion.bodyHuntYaw(partialTicks);
    }

    public float getLongAccel(float partialTicks) {
        return bodyMotion.longAccel(partialTicks);
    }

    public float getLatAccel(float partialTicks) {
        return bodyMotion.latAccel(partialTicks);
    }

    public float getLongJerk(float partialTicks) {
        return bodyMotion.longJerk(partialTicks);
    }

    public void setScriptBodyMotion(Float roll, Float pitch, Float heave, Float sway, Float huntYaw) {
        bodyMotion.setScriptBodyMotion(roll, pitch, heave, sway, huntYaw);
    }

    public void clearScriptBodyMotionOverride() {
        bodyMotion.clearScriptBodyMotionOverride();
    }

    @Override
    protected AABB makeBoundingBox() {
        Vec3 railPosition = position().add(0.0, railHeight, 0.0);
        return getDimensions(getPose()).makeBoundingBox(railPosition);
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
    protected boolean canAddPassenger(Entity passenger) {
        return walking.canAddPassenger(passenger);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        walking.onPassengerRemoved(passenger);
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction callback) {
        TrainCollisionResolver.LocalBody walkingBody = walking.localBodyForPassenger(passenger);
        if (walkingBody == null) {
            super.positionRider(passenger, callback);
            return;
        }

        TrainBodyPose bodyPose = walkingBodyPose();
        Vec3 worldFeet = bodyPose.localToWorld(walkingBody.feetPos());
        Vec3 attachment = passenger.getVehicleAttachmentPoint(this);
        callback.accept(passenger, worldFeet.x + attachment.x, worldFeet.y + attachment.y, worldFeet.z + attachment.z);

        float yawDelta = TrainWalkingManager.rotatePassengerWithBodyYaw(passenger, bodyPose.bodyYawDegrees());
        if (Math.abs(yawDelta) > 1.0e-5F) {
            passenger.setYRot(passenger.getYRot() + yawDelta);
            if (passenger instanceof LivingEntity living) {
                living.setYHeadRot(living.getYHeadRot() + yawDelta);
                living.setYBodyRot(living.yBodyRot + yawDelta);
            }
        }
    }

    private TrainBodyPose walkingBodyPose() {
        if (level() != null && level().isClientSide) {
            Entity front = level().getEntity(getFrontBogieEntityId());
            Entity rear = level().getEntity(getRearBogieEntityId());
            if (front instanceof TrainBogieEntity frontBogie && rear instanceof TrainBogieEntity rearBogie) {
                frontBogie.updateClientRailPoseForSeatSampling();
                rearBogie.updateClientRailPoseForSeatSampling();
                return TrainBodyPose.ofBogies(this, frontBogie, rearBogie, 1.0f);
            }
        }

        return TrainBodyPose.ofBogieEntityIds(this, 1.0f);
    }

    public TrainWalkingController walking() {
        return walking;
    }

    public TrainDefinition getDefinition() {
        if (runtimeDefinition != null) {
            return runtimeDefinition;
        }

        return TrainRegistry.get(getTrainType());
    }

    public TrainDefinition getRuntimeDefinition() {
        return runtimeDefinition;
    }

    public void setRuntimeDefinition(TrainDefinition def) {
        runtimeDefinition = def;
        control.ensurePantographInitialized();
    }

    public void clearRuntimeDefinition() {
        runtimeDefinition = null;
        control.ensurePantographInitialized();
    }

    public void setPendingConsist(UUID consistLead, int consistIndex, int consistSize, boolean consistInverted) {
        pendingConsistLead = consistLead;
        pendingConsistIndex = consistIndex;
        pendingConsistSize = Math.max(1, consistSize);
        pendingConsistInverted = consistInverted;
    }

    public void schedulePlacementRefresh() {
        placementRefreshPending = true;
    }

    public void setTrainType(ResourceLocation trainTypeId) {
        setTrainType(trainTypeId, getDefinition());
    }

    public void setTrainType(ResourceLocation trainTypeId, TrainDefinition previousDefinition) {
        if (runtimeDefinition != null && trainTypeId != null && !runtimeDefinition.id().equals(trainTypeId)) {
            runtimeDefinition = null;
        }

        TrainDefinition definitionBeforeChange = previousDefinition != null ? previousDefinition : getDefinition();
        trainType = trainTypeId;

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataTrainType, trainType.toString());
        }

        syncBrakeState();
        refreshDimensions();
        railState.updateTrainTypePlacement(definitionBeforeChange);
        seats.scheduleSpawn();
    }

    public void setTrainTypeLocal(ResourceLocation trainTypeId) {
        trainType = trainTypeId != null ? trainTypeId : TrainRegistry.defaultTrainId;
        control.ensurePantographInitialized();
    }

    public void setRailHeight(double height) {
        railHeight = height;
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataRailHeight, (float) height);
        }

        TrainBogieEntity front = findBogie(frontBogieUuid);
        if (front != null) {
            front.setRailHeight(height);
        }

        TrainBogieEntity rear = findBogie(rearBogieUuid);
        if (rear != null) {
            rear.setRailHeight(height);
        }

        refreshDimensions();
    }

    public double getRailHeight() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataRailHeight) : railHeight;
    }

    public double getFrontDistance() {
        return frontDistance;
    }

    public void setFrontDistance(double distance) {
        frontDistance = distance;
    }

    public double getRearDistance() {
        return rearDistance;
    }

    public void setRearDistance(double distance) {
        rearDistance = distance;
    }

    public UUID getFrontBogieUuid() {
        return frontBogieUuid;
    }

    public void setFrontBogieUuid(UUID bogieUuid) {
        frontBogieUuid = bogieUuid;
    }

    public UUID getRearBogieUuid() {
        return rearBogieUuid;
    }

    public void setRearBogieUuid(UUID bogieUuid) {
        rearBogieUuid = bogieUuid;
    }

    void setMissingBogieRecoveryTicks(int ticks) {
        missingBogieRecoveryTicks = ticks;
    }

    boolean hasSpawnedSeats() {
        return seats.hasSpawned();
    }

    void discardOwnedSeats(double range) {
        seats.discardOwnedSeats(range);
    }

    public void setCouplerOffsets(double couplerFrontOffset, double couplerRearOffset) {
        couplerFrontOffsetOverride = Double.isFinite(couplerFrontOffset) ? couplerFrontOffset : Double.NaN;
        couplerRearOffsetOverride = Double.isFinite(couplerRearOffset) ? couplerRearOffset : Double.NaN;
    }

    public double getCouplerFrontOffsetOverride() {
        return couplerFrontOffsetOverride;
    }

    public double getCouplerRearOffsetOverride() {
        return couplerRearOffsetOverride;
    }

    public ResourceLocation getTrainType() {
        if (level().isClientSide) {
            ResourceLocation synced = ResourceLocation.tryParse(entityData.get(TrainEntityDataKeys.dataTrainType));
            return synced != null ? synced : trainType;
        }

        return trainType;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
        if (isServerSide()) {
            syncSpeedData();
        }
    }

    public double getSpeed() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataSpeed) : speed;
    }

    public void setAnchor(RailAnchor railAnchor) {
        this.railAnchor = railAnchor;
        railState.ensureDistances();
        if (!level().isClientSide) {
            railState.updateFromBogies();
            seats.scheduleSpawn();
        }
    }

    public void setAnchorLocal(RailAnchor railAnchor) {
        this.railAnchor = railAnchor;
    }

    public RailAnchor getAnchor() {
        return railAnchor;
    }

    public double getRenderLength() {
        return getDefinition().bodyLength();
    }

    public double getRenderWidth() {
        return getDefinition().bodyWidth();
    }

    public double getRenderHeight() {
        return getDefinition().bodyHeight();
    }

    void applyPose(Vec3 railPosition, Vec3 directionVector, Vec3 railDirection) {
        setPos(railPosition.x, railPosition.y, railPosition.z);
        if (directionVector.lengthSqr() < 1e-12) {
            return;
        }

        lastRailDir = directionVector.normalize();
        float yaw = (float) (-Mth.atan2(lastRailDir.x, lastRailDir.z) * Mth.RAD_TO_DEG);

        Vec3 pitchDir = (railDirection.lengthSqr() > 1e-9 ? railDirection : directionVector).normalize();
        float railYaw = (float) (-Mth.atan2(pitchDir.x, pitchDir.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (Mth.atan2(pitchDir.y, pitchDir.horizontalDistance()) * Mth.RAD_TO_DEG);

        if (Math.abs(Mth.wrapDegrees(yaw - railYaw)) > 45.0f) {
            pitch = -pitch;
        }

        setYRot(yaw);
        setXRot(pitch);
    }

    public Vec3 getRailDirection() {
        if (lastRailDir.lengthSqr() < 1.0e-9) {
            return new Vec3(0.0, 0.0, 1.0);
        }

        return lastRailDir.normalize();
    }

    public Vec3 getCouplerPosition(TrainCouplerEnd couplerEnd) {
        return railState.couplerPosition(couplerEnd);
    }

    public Vec3 getCouplerAxis(TrainCouplerEnd couplerEnd) {
        return railState.couplerAxis(couplerEnd);
    }

    TrainBogieEntity findBogie(UUID bogieId) {
        if (bogieId == null || level() == null) {
            return null;
        }

        TrainDefinition def = getDefinition();
        Vec3 trainPosition = position();
        double range = Math.max(32.0, def.bodyLength() * 4.0);
        AABB aabb = new AABB(trainPosition.x - range, trainPosition.y - range, trainPosition.z - range, trainPosition.x + range, trainPosition.y + range, trainPosition.z + range);
        List<TrainBogieEntity> bogies = level().getEntitiesOfClass(TrainBogieEntity.class, aabb);
        for (TrainBogieEntity bogie : bogies) {
            if (bogieId.equals(bogie.getUUID())) {
                return bogie;
            }
        }

        return null;
    }

    private boolean hasBlockedBogies() {
        return railState.hasBlockedBogies();
    }

    private void recoverBogies() {
        railState.recoverBogies();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved()) {
            return false;
        }

        if (isServerSide()) {
            Entity attacker = source.getEntity();

            if (attacker instanceof Player player) {
                if (!player.getAbilities().instabuild) {
                    spawnAtLocation(JRMItems.train);
                }

                discard();
                return true;
            }
        }

        return false;
    }

    private RailTrace ensureRailTrace() {
        if (railAnchor == null) {
            return null;
        }

        RailSegment railSegment = railAnchor.railSegment();
        return RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
    }

    public void syncBrakeState() {
        TrainBrakeSystem.syncBrakeState(this);
    }

    private int getMaxNotch() {
        TrainDefinition def = getDefinition();
        return Math.max(1, def.powerNotches());
    }

    public int getMaxNotchForSounds() {
        return getMaxNotch();
    }

    public int getMaxBrakeNotchForSounds() {
        return getMaxBrakeNotch();
    }

    public int getMaxBrakeNotch() {
        TrainDefinition def = getDefinition();
        return Math.max(1, def.brakeNotches());
    }

    public int getEmergencyBrakeNotch() {
        return -(getMaxBrakeNotch() + 1);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = steps;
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
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).is(JRMItems.wrench)) {
            if (level().isClientSide) {
                Services.PLATFORM.sendToServer(OpenModelPickerScreenPayload.forTrainEntity(this.getId()));
            }

            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        return InteractionResult.PASS;
    }

    public double getMotorAccelMs2() {
        return control.getMotorAccelKmhPerSec() / 3.6;
    }

    public double getAccelMs2() {
        return bodyMotion.accelMs2();
    }
}
