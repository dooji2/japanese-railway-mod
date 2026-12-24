package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainCouplingManager;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public class TrainBogieEntity extends Entity {
    private static final EntityDataAccessor<Long> syncRailStart = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> syncRailEnd = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> syncRailDistance = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> syncRailGameTime = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> syncRailStep = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncRailMovementDistance = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncRailDirection = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanX = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanY = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> syncTanZ = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> syncTrainType = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> syncIsFront = SynchedEntityData.defineId(TrainBogieEntity.class, EntityDataSerializers.BOOLEAN);
    
    private RailAnchor railAnchor;
    private RailSegment railSegment;
    private RailTrace railTrace;
    private Vec3 lastTangent = Vec3.ZERO;
    private long syncedTravelTick = Long.MIN_VALUE;
    private double syncedTickDistance;
    private double syncedMovementDistance;
    private UUID trainId;
    private ResourceLocation trainType = TrainRegistry.defaultTrainId;
    private double railHeight;
    private float railRoll;
    private float railRollO;
    private RailCursor cursor;
    private double railDirection = 1.0;
    private double railTravelDirection = 1.0;
    private boolean isFront = true;
    private int currentSpeedLimit = 0;
    private boolean blocked;
    private long clientSeatSampledTick = Long.MIN_VALUE;
    private double clientSeatSampledXo;
    private double clientSeatSampledYo;
    private double clientSeatSampledZo;
    private double clientSeatSampledXOld;
    private double clientSeatSampledYOld;
    private double clientSeatSampledZOld;
    private float clientSeatSampledYRotO;
    private float clientSeatSampledXRotO;
    private float clientSeatSampledRailRoll;
    private int cachedTrainEntityId = -1;
    private ResourceLocation lastClientTrainType = TrainRegistry.defaultTrainId;
    private boolean lastClientIsFront = true;
    private final TrainBogieClientRailState clientRail = new TrainBogieClientRailState(this);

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
        builder.define(syncRailGameTime, 0L);
        builder.define(syncRailStep, 0.0f);
        builder.define(syncRailMovementDistance, 0.0f);
        builder.define(syncRailDirection, 1.0f);
        builder.define(syncTanX, 0.0f);
        builder.define(syncTanY, 0.0f);
        builder.define(syncTanZ, 1.0f);
        builder.define(syncTrainType, TrainRegistry.defaultTrainId.toString());
        builder.define(syncIsFront, true);
    }

    @Override
    public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> newData) {
        super.onSyncedDataUpdated(newData);
        if (level().isClientSide && newData.stream().anyMatch(value -> value.id() == syncRailGameTime.id())) {
            clientRail.updateRailGameTime(entityData.get(syncRailGameTime));
        }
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

        railTravelDirection = tag.getDouble("RailTravelDirection");

        if (tag.contains("SpeedLimit")) {
            currentSpeedLimit = tag.getInt("SpeedLimit");
        }

        if (railAnchor != null) {
            railSegment = railAnchor.railSegment();
            railTrace = null;
            cursor = createCursor(railAnchor);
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
        railRollO = railRoll;
        if (level().isClientSide) {
            tickClientBogie();
            return;
        }

        tickServerBogie();
    }

    private void tickClientBogie() {
        syncClientBogieData();
        clientRail.tick();
        restoreSampledPose();
    }

    private void tickServerBogie() {
        syncBogieData();
        if (railAnchor != null) {
            updateFromAnchor();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        TrainDefinition def = getDefinition();
        return EntityDimensions.scalable(def.bogieWidth(), def.bogieHeight());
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
        if (train == null) {
            return InteractionResult.PASS;
        }

        TrainSeatFacing seatFacing = getSeatFacingForBogie(train);
        if (player.getItemInHand(hand).is(JRMItems.wrench)) {
            if (seatFacing == null) {
                return InteractionResult.PASS;
            }

            TrainCouplerEnd end = seatFacing == TrainSeatFacing.FRONT ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
            TrainCouplingManager.selectCoupler(player, train, end);
            return InteractionResult.CONSUME;
        }

        if (seatFacing == null) {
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
        return TrainRegistry.get(getTrainType());
    }

    public void setAnchor(RailAnchor railAnchor) {
        setAnchor(railAnchor, 1.0, 1.0);
    }

    void setAnchor(RailAnchor railAnchor, double travelDirection, double motionDirection) {
        RailSegment nextSegment = railAnchor == null ? null : railAnchor.railSegment();
        applyRailState(railAnchor, nextSegment, travelDirection, motionDirection);
    }

    public RailAnchor getAnchor() {
        return railAnchor;
    }

    public Vec3 getTangent() {
        if (level().isClientSide) {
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

    public double getRailTravelDirection() {
        return railTravelDirection;
    }

    public void setRail(RailSegment railSegment, double distance) {
        setRail(railSegment, distance, 1.0);
    }

    public void setRail(RailSegment railSegment, double distance, double travelDirection) {
        if (railSegment == null) {
            return;
        }

        RailAnchor nextAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distance);
        applyRailState(nextAnchor, railSegment, travelDirection, 1.0);
    }

    void setClientAnchor(RailSegment railSegment, double distanceAlong) {
        if (railSegment == null) {
            return;
        }

        railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distanceAlong);
        this.railSegment = railSegment;
        cursor = createCursor(railAnchor);
    }

    public void setTrainId(UUID trainId) {
        this.trainId = trainId;
    }

    public UUID getTrainId() {
        return trainId;
    }

    public void setTrainType(ResourceLocation trainTypeId) {
        trainType = trainTypeId == null ? TrainRegistry.defaultTrainId : trainTypeId;
        syncBogieData();
        refreshDimensions();
    }

    public void setRailHeight(double height) {
        railHeight = height;
        refreshDimensions();
    }

    public ResourceLocation getTrainType() {
        if (level() != null && level().isClientSide) {
            ResourceLocation syncedTrainType = ResourceLocation.tryParse(entityData.get(syncTrainType));
            if (syncedTrainType != null) {
                return syncedTrainType;
            }
        }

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

        if (this.level().isClientSide) {
            return false;
        }

        Entity attacker = source.getEntity();
        if (!(attacker instanceof Player)) {
            return false;
        }

        TrainEntity train = findTrain();
        if (train != null) {
            train.hurt(source, amount);
        } else {
            discard();
        }

        return true;
    }

    private TrainEntity findTrain() {
        if (this.level() == null) {
            return null;
        }

        if (level() instanceof ServerLevel level && trainId != null) {
            return level.getEntity(trainId) instanceof TrainEntity train ? train : null;
        }

        TrainEntity cachedTrain = findCachedTrain();
        if (cachedTrain != null) {
            return cachedTrain;
        }

        List<TrainEntity> candidates = findNearbyTrainCandidates();
        if (trainId != null) {
            return findTrainByUuid(candidates);
        }

        return findTrainByBogieEntityId(candidates);
    }

    private void applyRailState(RailAnchor nextAnchor, RailSegment nextSegment, double travelDirection, double motionDirection) {
        railAnchor = nextAnchor;
        railSegment = nextSegment;
        railTrace = null;
        railDirection = motionDirection;
        syncedTickDistance = 0.0;
        syncedMovementDistance = 0.0;
        railTravelDirection = normalizeDirectionSign(travelDirection);
        cursor = createCursor(nextAnchor);
        updateFromAnchor();
    }

    private TrainEntity findCachedTrain() {
        if (cachedTrainEntityId == -1) {
            return null;
        }

        Entity cached = level().getEntity(cachedTrainEntityId);
        if (cached instanceof TrainEntity train && !train.isRemoved()) {
            return train;
        }

        cachedTrainEntityId = -1;
        return null;
    }

    private List<TrainEntity> findNearbyTrainCandidates() {
        return level().getEntitiesOfClass(TrainEntity.class, getBoundingBox().inflate(96.0));
    }

    private TrainEntity findTrainByUuid(List<TrainEntity> candidates) {
        for (TrainEntity train : candidates) {
            if (trainId.equals(train.getUUID())) {
                return cacheTrain(train);
            }
        }

        return null;
    }

    private TrainEntity findTrainByBogieEntityId(List<TrainEntity> candidates) {
        int selfId = getId();
        for (TrainEntity train : candidates) {
            if (train.getFrontBogieEntityId() == selfId || train.getRearBogieEntityId() == selfId) {
                return cacheTrain(train);
            }
        }

        return null;
    }

    private TrainEntity cacheTrain(TrainEntity train) {
        cachedTrainEntityId = train.getId();
        return train;
    }

    private TrainSeatFacing getSeatFacingForBogie(TrainEntity train) {
        if (train == null) {
            return null;
        }

        if (getId() == train.getFrontBogieEntityId()) {
            return TrainSeatFacing.FRONT;
        }

        if (getId() == train.getRearBogieEntityId()) {
            return TrainSeatFacing.BACK;
        }

        return null;
    }

    private TrainSeatEntity findDriverSeat(TrainEntity train, TrainSeatFacing facing) {
        TrainDefinition def = train.getDefinition();
        double range = Math.max(8.0, def.bodyLength() * 0.75);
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
        if (level() != null && level().isClientSide) {
            return entityData.get(syncIsFront);
        }

        return isFront;
    }

    public void setIsFront(boolean front) {
        if (isFront == front) {
            syncBogieData();
            return;
        }

        isFront = front;
        syncBogieData();
        if (railAnchor != null) {
            updateFromAnchor();
        }
    }

    void advance(double distanceDelta, RailCursor.RailMovement railMovement, boolean trackMovement) {
        if (railAnchor == null || level() == null) {
            return;
        }

        if (cursor == null) {
            cursor = createCursor(railAnchor);
        }

        double travelled = cursor.move(distanceDelta, railMovement);
        railDirection = cursor.direction();
        double signedStep = distanceDelta * railDirection;
        if (Math.abs(signedStep) > 1.0e-6) {
            railTravelDirection = normalizeDirectionSign(signedStep);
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
        RailSegment nextSegment = railAnchor.railSegment();
        if (railSegment == null || !railSegment.equals(nextSegment)) {
            railTrace = null;
        }

        railSegment = nextSegment;
        updateFromAnchor(trackMovement ? travelled : 0.0);
    }

    public int getSpeedLimit() {
        return currentSpeedLimit;
    }

    public boolean isBlocked() {
        return blocked;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
    }

    public void updatePoseForSeat() {
        if (level() == null || !level().isClientSide) {
            return;
        }

        long tick = TrainBogieClientRailState.clientTickCount();
        if (clientRail.wasUpdatedThisTick(tick)) {
            return;
        }

        setOldPosAndRot();
        saveSampledPose();
        clientSeatSampledTick = tick;
        clientRail.update();
    }

    private void saveSampledPose() {
        clientSeatSampledXo = xo;
        clientSeatSampledYo = yo;
        clientSeatSampledZo = zo;
        clientSeatSampledXOld = xOld;
        clientSeatSampledYOld = yOld;
        clientSeatSampledZOld = zOld;
        clientSeatSampledYRotO = yRotO;
        clientSeatSampledXRotO = xRotO;
        clientSeatSampledRailRoll = railRoll;
    }

    private void restoreSampledPose() {
        if (clientSeatSampledTick != TrainBogieClientRailState.clientTickCount()) {
            return;
        }

        xo = clientSeatSampledXo;
        yo = clientSeatSampledYo;
        zo = clientSeatSampledZo;
        xOld = clientSeatSampledXOld;
        yOld = clientSeatSampledYOld;
        zOld = clientSeatSampledZOld;
        yRotO = clientSeatSampledYRotO;
        xRotO = clientSeatSampledXRotO;
        railRollO = clientSeatSampledRailRoll;
        clientSeatSampledTick = Long.MIN_VALUE;
    }

    void resetClientOldPose() {
        setOldPosAndRot();
        railRollO = railRoll;
        if (clientSeatSampledTick == TrainBogieClientRailState.clientTickCount()) {
            saveSampledPose();
        }
    }

    private void updateFromAnchor() {
        updateFromAnchor(0.0);
    }

    private void updateFromAnchor(double distanceDelta) {
        if (railAnchor == null) {
            return;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return;
        }

        RailGeometry.RailSample sample = railTrace.sampleAtDistance(railAnchor.distanceAlong(), RailNodeBlockEntity.getSegmentCant(level(), railSegment));
        Vec3 sampleTangent = sample.tangent();
        Vec3 movementTangent = sampleTangent;
        if (railTravelDirection < 0.0) {
            movementTangent = movementTangent.scale(-1.0);
        }

        TrainEntity train = findTrain();
        boolean facesSegmentEnd = train == null || railDirection * train.control().getForwardSign() >= 0.0;
        Vec3 renderTangent = facesSegmentEnd ? sampleTangent : sampleTangent.scale(-1.0);
        railRoll = facesSegmentEnd ? -sample.rollRadians() : sample.rollRadians();
        lastTangent = movementTangent;
        syncRailForClient(distanceDelta);
        syncTangentForClient(lastTangent);
        updateFromVector(sample.position(), renderTangent);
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

    private void syncBogieData() {
        if (level() == null || level().isClientSide) {
            return;
        }

        ResourceLocation nextTrainType = trainType == null ? TrainRegistry.defaultTrainId : trainType;
        String nextTrainTypeString = nextTrainType.toString();
        if (!entityData.get(syncTrainType).equals(nextTrainTypeString)) {
            entityData.set(syncTrainType, nextTrainTypeString);
        }

        if (entityData.get(syncIsFront) != isFront) {
            entityData.set(syncIsFront, isFront);
        }
    }

    private void syncClientBogieData() {
        ResourceLocation syncedTrainType = ResourceLocation.tryParse(entityData.get(syncTrainType));
        if (syncedTrainType == null) {
            syncedTrainType = TrainRegistry.defaultTrainId;
        }

        boolean syncedIsFront = entityData.get(syncIsFront);
        boolean changed = !syncedTrainType.equals(lastClientTrainType) || syncedIsFront != lastClientIsFront;
        trainType = syncedTrainType;
        isFront = syncedIsFront;
        if (!changed) {
            return;
        }

        lastClientTrainType = syncedTrainType;
        lastClientIsFront = syncedIsFront;
        refreshDimensions();
    }

    private void syncRailForClient(double distanceDelta) {
        if (level().isClientSide) {
            return;
        }

        if (railAnchor == null) {
            entityData.set(syncRailDistance, -1.0f);
            return;
        }

        long gameTime = level().getGameTime();
        if (syncedTravelTick != gameTime) {
            if (syncedTravelTick != gameTime - 1 || Math.abs(syncedTickDistance) <= 0.005) {
                syncedMovementDistance = 0.0;
            } else {
                if (syncedMovementDistance * syncedTickDistance < 0.0) {
                    syncedMovementDistance = 0.0;
                }

                syncedMovementDistance += syncedTickDistance;
            }

            syncedTravelTick = gameTime;
            syncedTickDistance = 0.0;
        }

        syncedTickDistance += distanceDelta;
        double movementDistance = syncedMovementDistance * syncedTickDistance < 0.0 ? syncedTickDistance : syncedMovementDistance + syncedTickDistance;
        entityData.set(syncRailStep, (float) (syncedTickDistance * railDirection));
        entityData.set(syncRailMovementDistance, (float) (movementDistance * railDirection));
        RailSegment anchorSegment = railAnchor.railSegment();
        long start = anchorSegment.startPos().asLong();
        long end = anchorSegment.endPos().asLong();
        float distance = (float) railAnchor.distanceAlong();
        if (entityData.get(syncRailStart) != start || entityData.get(syncRailEnd) != end || entityData.get(syncRailDistance) != distance) {
            entityData.set(syncRailStart, start);
            entityData.set(syncRailEnd, end);
            entityData.set(syncRailDistance, distance);
            entityData.set(syncRailGameTime, gameTime);
        }

        TrainEntity train = findTrain();
        boolean facesSegmentEnd = train == null || railDirection * train.control().getForwardSign() >= 0.0;
        entityData.set(syncRailDirection, facesSegmentEnd ? 1.0f : -1.0f);
    }

    public float getClientRenderYaw(float partialTicks) {
        return (float) (yRotO + Mth.wrapDegrees(getYRot() - yRotO) * partialTicks);
    }

    public float getClientRenderPitch(float partialTicks) {
        return Mth.lerp(partialTicks, xRotO, getXRot());
    }

    public float getRailRoll(float partialTicks) {
        return Mth.lerp(partialTicks, railRollO, railRoll);
    }

    void setRailRoll(float railRoll) {
        this.railRoll = railRoll;
    }

    long syncedRailStart() {
        return entityData.get(syncRailStart);
    }

    long syncedRailEnd() {
        return entityData.get(syncRailEnd);
    }

    float syncedRailDistance() {
        return entityData.get(syncRailDistance);
    }

    long syncedRailGameTime() {
        return entityData.get(syncRailGameTime);
    }

    float syncedRailStep() {
        return entityData.get(syncRailStep);
    }

    float syncedRailMovementDistance() {
        return entityData.get(syncRailMovementDistance);
    }

    public float syncedRailDirection() {
        return entityData.get(syncRailDirection);
    }

    public RailAnchor syncedRailAnchor() {
        long start = syncedRailStart();
        long end = syncedRailEnd();
        float distance = syncedRailDistance();
        if (start == end || !Float.isFinite(distance) || distance < 0.0f) {
            return null;
        }

        RailSegment railSegment = RailSegmentIndex.createSegment(level(), BlockPos.of(start), BlockPos.of(end));
        if (railSegment == null) {
            return null;
        }

        return new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distance);
    }

    private RailCursor createCursor(RailAnchor anchor) {
        if (anchor == null) {
            return null;
        }

        return new RailCursor(level(), anchor.railSegment(), anchor.distanceAlong(), railDirection);
    }

    private double normalizeDirectionSign(double direction) {
        return direction < 0.0 ? -1.0 : 1.0;
    }

    private void updateFromVector(Vec3 pos, Vec3 direction) {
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
        Vec3 pitchDir = direction;
        double pitchDirectionLength = pitchDir.length();
        double pitchX = pitchDir.x / pitchDirectionLength;
        double pitchY = pitchDir.y / pitchDirectionLength;
        double pitchZ = pitchDir.z / pitchDirectionLength;

        float railYaw = (float) (-Math.atan2(pitchX, pitchZ) * Mth.RAD_TO_DEG);
        float pitch = (float) (Math.atan2(pitchY, Math.hypot(pitchX, pitchZ)) * Mth.RAD_TO_DEG);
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

}
