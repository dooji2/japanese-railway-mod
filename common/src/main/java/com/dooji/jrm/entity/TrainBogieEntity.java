package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.network.ScenarioSelectedTrainSyncPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.scenario.ScenarioTrainRouteRegistry;
import com.dooji.jrm.scenario.ScenarioTrainSelectionManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainCouplingManager;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.UUID;

public class TrainBogieEntity extends Entity {
    private static final EntityDataAccessor<Long> syncRailStart = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> syncRailEnd = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> syncRailDistance = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncRailDirection = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanX = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanY = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanZ = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    
    private RailAnchor railAnchor;
    private RailSegment railSegment;
    private RailTrace railTrace;
    private Vec3 lastTangent = Vec3.ZERO;
    private UUID trainId;
    private ResourceLocation trainType = TrainRegistry.defaultId;
    private double railHeight;
    private RailCursor cursor;
    private double railDirection = 1.0;
    private double railTravelDirection = 1.0;
    private boolean isFront = true;
    private int currentSpeedLimit = 0;
    private boolean blocked;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYRot;
    private float lerpXRot;
    private long lastLerpGameTime = Long.MIN_VALUE;
    private long clientRailStartPacked = Long.MIN_VALUE;
    private long clientRailEndPacked = Long.MIN_VALUE;
    private RailTrace clientRailTrace;
    private boolean clientRailPoseInitialized;
    private boolean clientRailPoseDirty = true;
    private long lastClientRailSyncGameTime = Long.MIN_VALUE;
    private long lastQueuedSyncRailStart = Long.MIN_VALUE;
    private long lastQueuedSyncRailEnd = Long.MIN_VALUE;
    private Vec3 lastQueuedSyncPosition;

    public TrainBogieEntity(EntityType<? extends TrainBogieEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(syncRailStart, 0L);
        builder.define(syncRailEnd, 0L);
        builder.define(syncRailDistance, -1.0f);
        builder.define(syncRailDirection, 1.0f);
        builder.define(syncTanX, 0.0f);
        builder.define(syncTanY, 0.0f);
        builder.define(syncTanZ, 1.0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Rail")) {
            railAnchor = RailAnchor.load(tag.getCompound("Rail"));
        }

        if (tag.contains("TrainType")) {
            ResourceLocation trainTypeId = ResourceLocation.tryParse(tag.getString("TrainType"));
            if (trainTypeId != null) {
                trainType = trainTypeId;
            }
        }

        if (tag.contains("RailHeight")) {
            railHeight = tag.getDouble("RailHeight");
        }

        if (tag.hasUUID("TrainId")) {
            trainId = tag.getUUID("TrainId");
        }

        if (tag.contains("RailDirection")) {
            railDirection = tag.getDouble("RailDirection");
        }

        if (tag.contains("IsFront")) {
            isFront = tag.getBoolean("IsFront");
        }

        if (tag.contains("RailTravelDirection")) {
            railTravelDirection = tag.getDouble("RailTravelDirection");
        } else {
            railTravelDirection = railDirection >= 0.0 ? 1.0 : -1.0;
        }

        if (tag.contains("SpeedLimit")) {
            currentSpeedLimit = tag.getInt("SpeedLimit");
        }

        if (railAnchor != null) {
            railSegment = railAnchor.railSegment();
            railTrace = null;
            cursor = new RailCursor(level(), railSegment, railAnchor.distanceAlong(), railDirection);
            updateFromAnchor();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (railAnchor != null) {
            CompoundTag rail = new CompoundTag();
            railAnchor.save(rail);
            tag.put("Rail", rail);
        }

        if (trainType != null) {
            tag.putString("TrainType", trainType.toString());
        }

        if (railHeight != 0.0) {
            tag.putDouble("RailHeight", railHeight);
        }

        if (trainId != null) {
            tag.putUUID("TrainId", trainId);
        }

        tag.putDouble("RailDirection", railDirection);
        tag.putDouble("RailTravelDirection", railTravelDirection);
        tag.putBoolean("IsFront", isFront);

        if (currentSpeedLimit > 0) {
            tag.putInt("SpeedLimit", currentSpeedLimit);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (!clientRailPoseInitialized || clientRailPoseDirty) {
                if (queueClientRailPose()) {
                    clientRailPoseDirty = false;
                }
            }

            runLerpOncePerGameTime();
            return;
        }

        if (railAnchor != null) {
            updateFromAnchor();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        TrainDefinition trainDefinition = getDefinition();
        return EntityDimensions.scalable(trainDefinition.bogieWidth(), trainDefinition.bogieHeight());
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
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        TrainEntity train = findTrain();
        if (player instanceof ServerPlayer serverPlayer && player.getItemInHand(hand).is(JRMItems.scenarioEditor) && ScenarioTrainSelectionManager.isSelecting(serverPlayer)) {
            if (train == null) {
                return InteractionResult.PASS;
            }

            ScenarioTrainSelectionManager.setSelecting(serverPlayer, false);
            ScenarioTrainRouteRegistry trainRouteRegistry = ScenarioTrainRouteRegistry.get(level());
            UUID consistId = TrainConsistManager.getConsistId(train);
            ScenarioTrainDriverRegistry.DriverState driverState = ScenarioTrainDriverController.state(level(), consistId);
            Services.PLATFORM.sendToPlayer(serverPlayer, new ScenarioSelectedTrainSyncPayload(
                    consistId,
                    trainRouteRegistry.route(consistId),
                    driverState.enabled(),
                    driverState.loopRoute(),
                    driverState.serviceType(),
                    driverState.serviceName(),
                    driverState.serviceBackgroundColor(),
                    driverState.serviceTextColor()
            ));
            return InteractionResult.CONSUME;
        }

        TrainSeatFacing seatFacing = getSeatFacingForBogie(train);
        if (player.getItemInHand(hand).is(JRMItems.wrench)) {
            if (train == null || seatFacing == null) {
                return InteractionResult.PASS;
            }

            TrainCouplerEnd end = seatFacing == TrainSeatFacing.FRONT ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
            TrainCouplingManager.selectCoupler(player, train, end);
            return InteractionResult.CONSUME;
        }

        if (train == null || seatFacing == null) {
            return InteractionResult.PASS;
        }

        if (ScenarioTrainDriverController.isDriverEnabled(train)) {
            return InteractionResult.PASS;
        }

        TrainSeatEntity seat = findDriverSeat(train, seatFacing);
        if (seat == null) {
            return InteractionResult.PASS;
        }

        return player.startRiding(seat) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    public TrainDefinition getDefinition() {
        return TrainRegistry.get(trainType);
    }

    public void setAnchor(RailAnchor railAnchor) {
        setAnchor(railAnchor, 1.0);
    }

    public void setAnchor(RailAnchor railAnchor, double travelDirection) {
        this.railAnchor = railAnchor;
        if (railAnchor != null) {
            railSegment = railAnchor.railSegment();
        } else {
            railSegment = null;
        }

        railTrace = null;
        railDirection = 1.0;
        railTravelDirection = travelDirection < 0.0 ? -1.0 : 1.0;
        cursor = railAnchor == null ? null : new RailCursor(level(), railSegment, railAnchor.distanceAlong(), railDirection);
        updateFromAnchor();
    }

    public RailAnchor getAnchor() {
        return railAnchor;
    }

    public Vec3 getTangent() {
        if (level() != null && level().isClientSide) {
            Vec3 syncedTangent = new Vec3(entityData.get(syncTanX), entityData.get(syncTanY), entityData.get(syncTanZ));
            if (syncedTangent.lengthSqr() > 1.0e-9) {
                return syncedTangent.normalize();
            }
        }

        return lastTangent;
    }

    public double getRailMotionDirection() {
        return railDirection;
    }

    public void setRail(RailSegment railSegment, double distance) {
        setRail(railSegment, distance, 1.0);
    }

    public void setRail(RailSegment railSegment, double distance, double travelDirection) {
        if (railSegment == null) {
            return;
        }

        this.railSegment = railSegment;
        railTrace = null;
        railDirection = 1.0;
        railTravelDirection = travelDirection < 0.0 ? -1.0 : 1.0;
        railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distance);
        cursor = new RailCursor(level(), railSegment, railAnchor.distanceAlong(), railDirection);
        updateFromAnchor();
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainType(ResourceLocation trainTypeId) {
        trainType = trainTypeId;
        refreshDimensions();
    }

    public void setRailHeight(double height) {
        railHeight = height;
        refreshDimensions();
    }

    public ResourceLocation getTrainType() {
        return trainType;
    }

    public TrainEntity getTrain() {
        return findTrain();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved()) {
            return false;
        }

        if (!this.level().isClientSide) {
            Entity attacker = source.getEntity();
            if (attacker instanceof Player) {
                TrainEntity train = findTrain();
                if (train != null) {
                    train.hurt(source, amount);
                } else {
                    discard();
                }

                return true;
            }
        }

        return false;
    }

    private TrainEntity findTrain() {
        if (this.level() == null) {
            return null;
        }

        List<TrainEntity> candidates = this.level().getEntitiesOfClass(TrainEntity.class, getBoundingBox().inflate(96.0));
        if (trainId != null) {
            for (TrainEntity train : candidates) {
                if (trainId.equals(train.getUUID())) {
                    return train;
                }
            }

            return null;
        }

        int selfId = getId();
        for (TrainEntity train : candidates) {
            if (train.getFrontBogieEntityId() == selfId || train.getRearBogieEntityId() == selfId) {
                return train;
            }
        }

        return null;
    }

    private TrainSeatFacing getSeatFacingForBogie(TrainEntity train) {
        if (getId() == train.getFrontBogieEntityId()) {
            return TrainSeatFacing.FRONT;
        }

        if (getId() == train.getRearBogieEntityId()) {
            return TrainSeatFacing.BACK;
        }

        return null;
    }

    private TrainSeatEntity findDriverSeat(TrainEntity train, TrainSeatFacing facing) {
        TrainDefinition trainDefinition = train.getDefinition();
        double range = Math.max(8.0, trainDefinition.bodyLength() * 0.75);
        List<TrainSeatEntity> seats = level().getEntitiesOfClass(TrainSeatEntity.class, getBoundingBox().inflate(range));
        for (TrainSeatEntity seat : seats) {
            if (seat.getTrain() != train) {
                continue;
            }

            if (seat.getSeatType() != TrainSeatType.DRIVER || seat.getSeatFacing() != facing) {
                continue;
            }

            if (!seat.getPassengers().isEmpty()) {
                continue;
            }

            return seat;
        }

        return null;
    }

    public double getRenderLength() {
        return getDefinition().bogieLength();
    }

    public double getRenderWidth() {
        return getDefinition().bogieWidth();
    }

    public double getRenderHeight() {
        return getDefinition().bogieHeight();
    }

    public boolean isFront() {
        return isFront;
    }

    public void setIsFront(boolean front) {
        if (isFront == front) {
            return;
        }

        isFront = front;
        if (railAnchor != null) {
            updateFromAnchor();
        }
    }

    public void advance(double distanceDelta) {
        if (railAnchor == null || level() == null) {
            return;
        }

        if (cursor == null) {
            cursor = new RailCursor(level(), railAnchor.railSegment(), railAnchor.distanceAlong(), railDirection);
        }

        cursor.move(distanceDelta);
        railDirection = cursor.direction();
        double signedStep = distanceDelta * railDirection;
        if (Math.abs(signedStep) > 1.0e-6) {
            railTravelDirection = signedStep > 0.0 ? 1.0 : -1.0;
        }

        blocked = cursor.isBlocked();
        if (cursor.segment() != null) {
            double currentDist = cursor.distanceAlong();
            boolean increasingRawDistance = signedStep > 0.0;
            int queriedLimit = RailSegmentRegistry.get(level()).getSpeedLimitAt(cursor.segment(), currentDist, increasingRawDistance);
            if (queriedLimit >= 0) {
                currentSpeedLimit = queriedLimit;
            }
        }

        railAnchor = cursor.toAnchor();
        railSegment = railAnchor.railSegment();
        railTrace = null;
        updateFromAnchor();
    }

    public int getSpeedLimit() {
        return currentSpeedLimit;
    }

    public boolean isBlocked() {
        return blocked;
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

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level() == null || !level().isClientSide) {
            return;
        }

        if (key == syncRailStart
                || key == syncRailEnd
                || key == syncRailDistance
                || key == syncRailDirection
                || key == syncTanX
                || key == syncTanY
                || key == syncTanZ) {
            clientRailPoseDirty = true;
        }
    }

    public void runLerpOncePerGameTime() {
        if (!level().isClientSide) {
            return;
        }

        long gameTime = level().getGameTime();
        if (lastLerpGameTime == gameTime) {
            return;
        }

        lastLerpGameTime = gameTime;
        runLerp();
    }

    private void runLerp() {
        if (level().isClientSide) {
            RailGeometry.RailSample sample = sampleClientSyncedRail();
            if (sample != null) {
                Vec3 targetPosition = sample.position();
                float nextYaw = getYRot();
                float nextPitch = getXRot();
                ClientPose targetPose = clientPoseFromSyncedRail(sample);
                if (targetPose.valid()) {
                    nextYaw = targetPose.yaw();
                    nextPitch = targetPose.pitch();
                }

                setPos(targetPosition.x, targetPosition.y, targetPosition.z);
                setYRot(nextYaw);
                setXRot(nextPitch);
                lerpX = targetPosition.x;
                lerpY = targetPosition.y;
                lerpZ = targetPosition.z;
                return;
            }
        }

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

    public Vec3 getClientLerpSamplePos() {
        if (!level().isClientSide) {
            return position();
        }

        RailGeometry.RailSample sample = sampleClientSyncedRail();
        if (sample != null) {
            return sample.position();
        }

        long gameTime = level().getGameTime();
        if (lastLerpGameTime == gameTime || lerpSteps <= 0) {
            return position();
        }

        double factor = 1.0 / lerpSteps;
        double nextXPosition = getX() + (lerpX - getX()) * factor;
        double nextYPosition = getY() + (lerpY - getY()) * factor;
        double nextZPosition = getZ() + (lerpZ - getZ()) * factor;
        return new Vec3(nextXPosition, nextYPosition, nextZPosition);
    }

    private void updateFromAnchor() {
        if (railAnchor == null) {
            return;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return;
        }

        RailGeometry.RailSample sample = railTrace.sampleAtDistance(railAnchor.distanceAlong());
        Vec3 sampleTangent = sample.tangent();
        Vec3 movementTangent = sampleTangent;
        if (railTravelDirection < 0.0) {
            movementTangent = movementTangent.scale(-1.0);
        }

        TrainEntity train = findTrain();
        boolean carFacesForward = train == null || train.getForwardSign() >= 0;
        Vec3 renderTangent = carFacesForward ? sampleTangent : sampleTangent.scale(-1.0);
        lastTangent = movementTangent;
        syncRailForClient();
        syncTangentForClient(lastTangent);
        updateFromVector(sample.position(), renderTangent, renderTangent);
    }

    private void syncTangentForClient(Vec3 tangent) {
        if (level().isClientSide) {
            return;
        }

        Vec3 normalizedTangent = tangent.lengthSqr() > 1.0e-9 ? tangent.normalize() : new Vec3(0.0, 0.0, 1.0);
        entityData.set(syncTanX, (float) normalizedTangent.x);
        entityData.set(syncTanY, (float) normalizedTangent.y);
        entityData.set(syncTanZ, (float) normalizedTangent.z);
    }

    private void syncRailForClient() {
        if (level().isClientSide) {
            return;
        }

        if (railAnchor == null) {
            entityData.set(syncRailDistance, -1.0f);
            return;
        }

        RailSegment anchorSegment = railAnchor.railSegment();
        entityData.set(syncRailStart, anchorSegment.startPos().asLong());
        entityData.set(syncRailEnd, anchorSegment.endPos().asLong());
        entityData.set(syncRailDistance, (float) railAnchor.distanceAlong());
        TrainEntity train = findTrain();
        boolean carFacesForward = train == null || train.getForwardSign() >= 0;
        entityData.set(syncRailDirection, carFacesForward ? 1.0f : -1.0f);
    }

    private RailGeometry.RailSample sampleClientSyncedRail() {
        if (!level().isClientSide) {
            return null;
        }

        float distance = entityData.get(syncRailDistance);
        if (distance < 0.0f) {
            return null;
        }

        long startPacked = entityData.get(syncRailStart);
        long endPacked = entityData.get(syncRailEnd);
        if (startPacked == 0L && endPacked == 0L) {
            return null;
        }

        if (clientRailTrace == null || clientRailStartPacked != startPacked || clientRailEndPacked != endPacked) {
            RailSegment segment = RailSegmentIndex.createSegment(level(), BlockPos.of(startPacked), BlockPos.of(endPacked));
            if (segment == null) {
                clientRailTrace = null;
                return null;
            }

            clientRailTrace = RailTrace.build(segment, RailTrace.sampleCount(segment));
            clientRailStartPacked = startPacked;
            clientRailEndPacked = endPacked;
        }

        RailGeometry.RailSample sample = clientRailTrace.sampleAtDistance(distance);
        boolean carFacesForwardSynced = entityData.get(syncRailDirection) >= 0.0f;
        Vec3 tangent = carFacesForwardSynced ? sample.tangent() : sample.tangent().scale(-1.0);

        return new RailGeometry.RailSample(sample.position(), tangent);
    }

    private boolean queueClientRailPose() {
        RailGeometry.RailSample sample = sampleClientSyncedRail();
        if (sample == null) {
            return false;
        }

        ClientPose targetPose = clientPoseFromSyncedRail(sample);
        if (!targetPose.valid()) {
            return false;
        }

        Vec3 targetPosition = sample.position();
        long gameTime = level().getGameTime();
        long currentSyncRailStart = entityData.get(syncRailStart);
        long currentSyncRailEnd = entityData.get(syncRailEnd);
        boolean syncSegmentChanged = currentSyncRailStart != lastQueuedSyncRailStart || currentSyncRailEnd != lastQueuedSyncRailEnd;
        boolean largeTargetJump = lastQueuedSyncPosition != null && lastQueuedSyncPosition.distanceTo(targetPosition) > 1.5;

        if (!clientRailPoseInitialized || syncSegmentChanged || largeTargetJump) {
            setPos(targetPosition.x, targetPosition.y, targetPosition.z);
            setYRot(targetPose.yaw());
            setXRot(targetPose.pitch());
            clearClientLerp(targetPosition);
            clientRailPoseInitialized = true;
            lastClientRailSyncGameTime = gameTime;
            lastQueuedSyncRailStart = currentSyncRailStart;
            lastQueuedSyncRailEnd = currentSyncRailEnd;
            lastQueuedSyncPosition = targetPosition;
            return true;
        }

        int syncGap = lastClientRailSyncGameTime == Long.MIN_VALUE ? 1 : Mth.clamp((int) (gameTime - lastClientRailSyncGameTime), 1, 20);
        int rotationSteps = Mth.clamp(syncGap, 1, 2);
        if (lerpSteps <= 0) {
            lerpX = getX();
            lerpY = getY();
            lerpZ = getZ();
        }

        lerpX = targetPosition.x;
        lerpY = targetPosition.y;
        lerpZ = targetPosition.z;
        lerpYRot = targetPose.yaw();
        lerpXRot = targetPose.pitch();
        lerpSteps = Math.max(lerpSteps, rotationSteps);
        lastClientRailSyncGameTime = gameTime;
        lastQueuedSyncRailStart = currentSyncRailStart;
        lastQueuedSyncRailEnd = currentSyncRailEnd;
        lastQueuedSyncPosition = targetPosition;
        return true;
    }

    private void clearClientLerp(Vec3 position) {
        if (!level().isClientSide || position == null) {
            return;
        }

        lerpSteps = 0;
        lerpX = position.x;
        lerpY = position.y;
        lerpZ = position.z;
        lerpYRot = getYRot();
        lerpXRot = getXRot();
        lastLerpGameTime = level().getGameTime();
    }

    private ClientPose clientPoseFromSyncedRail(RailGeometry.RailSample sample) {
        float packetYaw = getYRot();
        Vec3 syncedTangent = sample.tangent();

        if (syncedTangent.lengthSqr() <= 1e-9) {
            return new ClientPose(packetYaw, getXRot(), false);
        }

        syncedTangent = syncedTangent.normalize();
        double tangentX = syncedTangent.x;
        double tangentZ = syncedTangent.z;
        if (Math.abs(tangentX) < 1e-4) {
            tangentX = 0.0;
        }

        if (Math.abs(tangentZ) < 1e-4) {
            tangentZ = 0.0;
        }

        float targetYaw = (float) (-Math.atan2(tangentX, tangentZ) * Mth.RAD_TO_DEG);
        float yaw = packetYaw + Mth.wrapDegrees(targetYaw - packetYaw);
        float pitch = (float) (Math.atan2(syncedTangent.y, Math.sqrt(tangentX * tangentX + tangentZ * tangentZ)) * Mth.RAD_TO_DEG);
        return new ClientPose(yaw, pitch, true);
    }

    private void updateFromVector(Vec3 pos, Vec3 direction, Vec3 railDirection) {
        double directionLength = direction.length();
        if (directionLength < 1e-6) {
            setPos(pos.x, pos.y, pos.z);
            return;
        }

        double normalizedX = direction.x / directionLength;
        double normalizedZ = direction.z / directionLength;
        if (Math.abs(normalizedX) < 1e-4) {
            normalizedX = 0.0;
        }

        if (Math.abs(normalizedZ) < 1e-4) {
            normalizedZ = 0.0;
        }

        float yaw = (float) (-Math.atan2(normalizedX, normalizedZ) * Mth.RAD_TO_DEG);
        Vec3 pitchDir = railDirection.lengthSqr() > 1e-9 ? railDirection : direction;
        double pitchDirectionLength = pitchDir.length();
        double pitchX = pitchDir.x / pitchDirectionLength;
        double pitchY = pitchDir.y / pitchDirectionLength;
        double pitchZ = pitchDir.z / pitchDirectionLength;

        float railYaw = (float) (-Math.atan2(pitchX, pitchZ) * Mth.RAD_TO_DEG);
        float pitch = (float) (Math.atan2(pitchY, Math.sqrt(pitchX * pitchX + pitchZ * pitchZ)) * Mth.RAD_TO_DEG);
        float yawDelta = Mth.wrapDegrees(yaw - railYaw);
        if (Math.abs(yawDelta) > 45.0f) {
            pitch = -pitch;
        }

        setPos(pos.x, pos.y, pos.z);
        setYRot(yaw);
        setXRot(pitch);
    }

    private RailTrace ensureRailTrace() {
        if (railAnchor == null) {
            return null;
        }

        RailSegment anchorSegment = railAnchor.railSegment();
        if (railTrace == null || railSegment == null || !railSegment.equals(anchorSegment)) {
            railSegment = anchorSegment;
            railTrace = RailTrace.build(anchorSegment, RailTrace.sampleCount(anchorSegment));
        }
        
        return railTrace;
    }

    private record ClientPose(float yaw, float pitch, boolean valid) {}
}
