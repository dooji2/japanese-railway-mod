package com.dooji.jrm.entity;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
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
    private static final double clientReversalLogThreshold = 0.005;
    private static final double clientMinLerpStepLimit = 1.5;
    private static final double clientLerpStepLimitMultiplier = 1.5;
    private static final int clientMaxRepeatedTargetPredictionTicks = 3;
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
    private long lastClientLerpGameTime = Long.MIN_VALUE;
    private long clientRailStart = Long.MIN_VALUE;
    private long clientRailEnd = Long.MIN_VALUE;
    private RailTrace clientRailTrace;
    private boolean clientRailPoseInitialized;
    private boolean clientRailPredictionAhead;
    private long clientRailPredictionSourceStart = Long.MIN_VALUE;
    private long clientRailPredictionSourceEnd = Long.MIN_VALUE;
    private double clientLerpDistance;
    private float lastClientSyncedRailDistance = Float.NaN;
    private long lastClientSyncedRailStart = Long.MIN_VALUE;
    private long lastClientSyncedRailEnd = Long.MIN_VALUE;
    private int repeatedClientSyncedRailTicks;
    private float lastClientAppliedYaw = Float.NaN;
    private Vec3 lastClientAppliedTangent;
    private double lastClientSyncedDelta = Double.NaN;
    private double lastClientSyncedStepMagnitude = Double.NaN;
    private double lastClientDistanceStep = Double.NaN;
    private long clientSeatSampledGameTime = Long.MIN_VALUE;
    private double clientSeatSampledXo;
    private double clientSeatSampledYo;
    private double clientSeatSampledZo;
    private double clientSeatSampledXOld;
    private double clientSeatSampledYOld;
    private double clientSeatSampledZOld;
    private float clientSeatSampledYRotO;
    private float clientSeatSampledXRotO;
    private int cachedTrainEntityId = -1;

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
            updateClientRailLerp();
            restoreClientSeatSampledOldPose();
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

        if (cachedTrainEntityId != -1) {
            Entity cached = level().getEntity(cachedTrainEntityId);
            if (cached instanceof TrainEntity train && !train.isRemoved()) {
                return train;
            }

            cachedTrainEntityId = -1;
        }

        List<TrainEntity> candidates = this.level().getEntitiesOfClass(TrainEntity.class, getBoundingBox().inflate(96.0));
        if (trainId != null) {
            for (TrainEntity train : candidates) {
                if (trainId.equals(train.getUUID())) {
                    cachedTrainEntityId = train.getId();
                    return train;
                }
            }

            return null;
        }

        int selfId = getId();
        for (TrainEntity train : candidates) {
            if (train.getFrontBogieEntityId() == selfId || train.getRearBogieEntityId() == selfId) {
                cachedTrainEntityId = train.getId();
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
        RailSegment nextSegment = railAnchor.railSegment();
        if (railSegment == null || !railSegment.equals(nextSegment)) {
            railTrace = null;
        }

        railSegment = nextSegment;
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
    }

    public void updateClientRailPoseForSeatSampling() {
        if (level() == null || !level().isClientSide) {
            return;
        }

        long gameTime = level().getGameTime();
        if (lastClientLerpGameTime == gameTime) {
            return;
        }

        setOldPosAndRot();
        clientSeatSampledXo = xo;
        clientSeatSampledYo = yo;
        clientSeatSampledZo = zo;
        clientSeatSampledXOld = xOld;
        clientSeatSampledYOld = yOld;
        clientSeatSampledZOld = zOld;
        clientSeatSampledYRotO = yRotO;
        clientSeatSampledXRotO = xRotO;
        clientSeatSampledGameTime = gameTime;
        updateClientRailLerp();
    }

    private void restoreClientSeatSampledOldPose() {
        if (clientSeatSampledGameTime != level().getGameTime()) {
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
        clientSeatSampledGameTime = Long.MIN_VALUE;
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

    private void updateClientRailLerp() {
        long gameTime = level().getGameTime();
        if (lastClientLerpGameTime == gameTime) {
            return;
        }

        lastClientLerpGameTime = gameTime;
        float syncedDistance = entityData.get(syncRailDistance);
        if (syncedDistance < 0.0f) {
            return;
        }

        long start = entityData.get(syncRailStart);
        long end = entityData.get(syncRailEnd);
        if (start == 0L && end == 0L) {
            return;
        }

        boolean sameSyncedRailTarget = lastClientSyncedRailStart == start
                && lastClientSyncedRailEnd == end
                && !Float.isNaN(lastClientSyncedRailDistance)
                && Math.abs(syncedDistance - lastClientSyncedRailDistance) <= 1.0e-6f;
        if (sameSyncedRailTarget) {
            repeatedClientSyncedRailTicks++;
        } else {
            repeatedClientSyncedRailTicks = 0;
        }

        if (clientRailPredictionAhead) {
            if (clientRailStart == start && clientRailEnd == end) {
                clientRailPredictionAhead = false;
            } else if (clientRailPredictionSourceStart == start && clientRailPredictionSourceEnd == end) {
                double clientStep = predictedClientRailStep();
                if (Math.abs(clientStep) <= 1.0e-9 && !Double.isNaN(lastClientDistanceStep)) {
                    clientStep = lastClientDistanceStep;
                }

                if (Math.abs(clientStep) > 1.0e-9) {
                    clientStep = limitClientLerpStep(clientStep);
                    advanceClientRailLocally(clientStep, start, end);
                    applyClientDistanceSample();
                    lastClientDistanceStep = clientStep;
                    return;
                }
            } else {
                clientRailPredictionAhead = false;
            }
        }

        boolean segmentChanged = clientRailStart != start || clientRailEnd != end;
        if (segmentChanged || clientRailTrace == null) {
            RailSegment segment = RailSegmentIndex.createSegment(level(), BlockPos.of(start), BlockPos.of(end));
            if (segment == null) {
                return;
            }

            RailTrace newTrace = RailTrace.build(segment, RailTrace.sampleCount(segment));

            if (!clientRailPoseInitialized) {
                clientLerpDistance = syncedDistance;
                clientRailTrace = newTrace;
                clientRailStart = start;
                clientRailEnd = end;
                clientRailPredictionAhead = false;
                clientRailPoseInitialized = true;
                applyClientDistanceSample();
                rememberClientSyncedRail(start, end, syncedDistance);
                return;
            }

            if (segmentChanged) {
                if (applyClientSegmentChange(segment, newTrace, start, end, syncedDistance)) {
                    rememberClientSyncedRail(start, end, syncedDistance);
                    return;
                }

                Vec3 physicalPos = position();
                RailHit hit = newTrace.nearest(physicalPos);
                clientLerpDistance = hit.bestDistanceAlong();
                lastClientDistanceStep = Double.NaN;
                lastClientSyncedDelta = Double.NaN;
                clientRailPredictionAhead = false;
            }

            clientRailTrace = newTrace;
            clientRailStart = start;
            clientRailEnd = end;
        }

        double desiredClientStep = (syncedDistance - clientLerpDistance) / 3.0;
        if (sameSyncedRailTarget && repeatedClientSyncedRailTicks <= clientMaxRepeatedTargetPredictionTicks) {
            double predictedClientStep = predictedClientRailStep();
            if (Math.abs(predictedClientStep) > 1.0e-9) {
                desiredClientStep = predictedClientStep;
            } else if (!Double.isNaN(lastClientDistanceStep)) {
                desiredClientStep = lastClientDistanceStep;
            }
        }

        double clientStep = limitClientLerpStep(desiredClientStep);
        advanceClientRailLocally(clientStep, start, end);

        if (!clientRailPredictionAhead
                && clientRailStart == start && clientRailEnd == end
                && Math.abs(clientLerpDistance - syncedDistance) < 0.001) {
            clientLerpDistance = syncedDistance;
        }

        applyClientDistanceSample();
        lastClientDistanceStep = clientStep;
        rememberClientSyncedRail(start, end, syncedDistance);
    }

    private boolean applyClientSegmentChange(RailSegment nextSegment, RailTrace nextTrace, long nextStart, long nextEnd, double syncedDistance) {
        if (clientRailTrace == null) {
            return false;
        }

        RailSegment previousSegment = clientRailTrace.railSegment();
        double previousLength = clientRailTrace.length();
        double nextLength = nextTrace.length();
        double previousBoundary = sharedBoundaryDistance(previousSegment, nextSegment, previousLength);
        double nextBoundary = sharedBoundaryDistance(nextSegment, previousSegment, nextLength);
        if (Double.isNaN(previousBoundary) || Double.isNaN(nextBoundary)) {
            return false;
        }

        double previousClientDistance = clientLerpDistance;
        double previousOffset = previousOffsetFromBoundary(previousClientDistance, previousBoundary, previousLength);
        double targetOffset = nextOffsetFromBoundary(syncedDistance, nextBoundary, nextLength);
        double nextOffset = previousOffset + limitClientLerpStep((targetOffset - previousOffset) / 3.0);
        if (nextOffset < 0.0) {
            clientLerpDistance = distanceOnPreviousSegment(nextOffset, previousBoundary, previousLength);
            applyClientDistanceSample();
            lastClientDistanceStep = clientLerpDistance - previousClientDistance;
            return true;
        }

        clientRailTrace = nextTrace;
        clientRailStart = nextStart;
        clientRailEnd = nextEnd;
        clientLerpDistance = distanceOnNextSegment(nextOffset, nextBoundary, nextLength);
        applyClientDistanceSample();
        lastClientDistanceStep = Double.NaN;
        lastClientSyncedDelta = Double.NaN;
        clientRailPredictionAhead = false;
        return true;
    }

    private void advanceClientRailLocally(double distanceStep, long sourceStart, long sourceEnd) {
        if (clientRailTrace == null || Math.abs(distanceStep) <= 1.0e-9) {
            return;
        }

        RailSegment previousSegment = clientRailTrace.railSegment();
        RailCursor predictionCursor = new RailCursor(level(), previousSegment, clientLerpDistance, 1.0);
        predictionCursor.move(distanceStep);
        RailSegment nextSegment = predictionCursor.segment();
        if (nextSegment == null) {
            clientLerpDistance += distanceStep;
            return;
        }

        if (!nextSegment.equals(previousSegment)) {
            clientRailTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            clientRailStart = nextSegment.startPos().asLong();
            clientRailEnd = nextSegment.endPos().asLong();
            clientRailPredictionAhead = clientRailStart != sourceStart || clientRailEnd != sourceEnd;
            if (clientRailPredictionAhead) {
                clientRailPredictionSourceStart = sourceStart;
                clientRailPredictionSourceEnd = sourceEnd;
            }
        }

        clientLerpDistance = predictionCursor.distanceAlong();
    }

    private void applyClientDistanceSample() {
        if (clientRailTrace == null) {
            return;
        }

        RailGeometry.RailSample sample = clientRailTrace.sampleAtDistance(clientLerpDistance);
        Vec3 pos = sample.position();
        Vec3 tangent = sample.tangent();
        if (tangent.lengthSqr() < 1e-9) {
            setPos(pos.x, pos.y, pos.z);
            return;
        }

        boolean carFacesForward = entityData.get(syncRailDirection) >= 0.0f;
        tangent = tangent.normalize();
        if (!carFacesForward) {
            tangent = tangent.scale(-1.0);
        }
        tangent = orientClientRenderTangent(tangent);

        double tx = Math.abs(tangent.x) < 1e-4 ? 0.0 : tangent.x;
        double tz = Math.abs(tangent.z) < 1e-4 ? 0.0 : tangent.z;
        float rawYaw = (float) (-Math.atan2(tx, tz) * Mth.RAD_TO_DEG);
        float yaw = continuousClientYaw(rawYaw);
        float pitch = (float) (Math.atan2(tangent.y, Math.sqrt(tx * tx + tz * tz)) * Mth.RAD_TO_DEG);

        setPos(pos.x, pos.y, pos.z);
        setYRot(yaw);
        setXRot(pitch);
        lastClientAppliedYaw = yaw;
        lastClientAppliedTangent = tangent;
    }

    private Vec3 orientClientRenderTangent(Vec3 sampledTangent) {
        Vec3 movementTangent = lastClientAppliedTangent;
        if (movementTangent == null) {
            movementTangent = currentClientFacingTangent();
        }

        if (movementTangent != null && sampledTangent.dot(movementTangent) < 0.0) {
            return sampledTangent.scale(-1.0);
        }

        return sampledTangent;
    }

    private Vec3 currentClientFacingTangent() {
        float yawRadians = getYRot() * Mth.DEG_TO_RAD;
        float pitchRadians = getXRot() * Mth.DEG_TO_RAD;
        double horizontal = Math.cos(pitchRadians);
        Vec3 tangent = new Vec3(-Math.sin(yawRadians) * horizontal, Math.sin(pitchRadians), Math.cos(yawRadians) * horizontal);
        return tangent.lengthSqr() > 1.0e-9 ? tangent.normalize() : null;
    }

    private float continuousClientYaw(float rawYaw) {
        float baseYaw = Float.isNaN(lastClientAppliedYaw) ? getYRot() : lastClientAppliedYaw;
        return baseYaw + Mth.wrapDegrees(rawYaw - baseYaw);
    }

    public float getClientRenderYaw(float partialTicks) {
        return (float) (yRotO + Mth.wrapDegrees(getYRot() - yRotO) * partialTicks);
    }

    public float getClientRenderPitch(float partialTicks) {
        return Mth.lerp(partialTicks, xRotO, getXRot());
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

    private void rememberClientSyncedRail(long start, long end, float syncedDistance) {
        if (!Float.isNaN(lastClientSyncedRailDistance)
                && lastClientSyncedRailStart == start
                && lastClientSyncedRailEnd == end) {
            lastClientSyncedDelta = syncedDistance - lastClientSyncedRailDistance;
            double syncedStepMagnitude = Math.abs(lastClientSyncedDelta);
            if (syncedStepMagnitude > clientReversalLogThreshold) {
                lastClientSyncedStepMagnitude = syncedStepMagnitude;
            }
        } else {
            lastClientSyncedDelta = Double.NaN;
        }

        lastClientSyncedRailStart = start;
        lastClientSyncedRailEnd = end;
        lastClientSyncedRailDistance = syncedDistance;
    }

    private double limitClientLerpStep(double desiredStep) {
        return Mth.clamp(desiredStep, -maxClientLerpStep(), maxClientLerpStep());
    }

    private double predictedClientRailStep() {
        TrainEntity train = findTrain();
        double stepMagnitude = train == null ? 0.0 : Math.abs(train.getSpeed());
        if (stepMagnitude <= clientReversalLogThreshold && !Double.isNaN(lastClientSyncedStepMagnitude)) {
            stepMagnitude = lastClientSyncedStepMagnitude;
        }

        if (stepMagnitude <= clientReversalLogThreshold && !Double.isNaN(lastClientDistanceStep)) {
            stepMagnitude = Math.abs(lastClientDistanceStep);
        }

        if (stepMagnitude <= clientReversalLogThreshold) {
            return 0.0;
        }

        double direction = 1.0;
        if (!Double.isNaN(lastClientSyncedDelta) && Math.abs(lastClientSyncedDelta) > clientReversalLogThreshold) {
            direction = Math.signum(lastClientSyncedDelta);
        } else if (!Double.isNaN(lastClientDistanceStep) && Math.abs(lastClientDistanceStep) > clientReversalLogThreshold) {
            direction = Math.signum(lastClientDistanceStep);
        }

        return direction * stepMagnitude;
    }

    private double maxClientLerpStep() {
        double observedStep = Double.isNaN(lastClientSyncedStepMagnitude) ? 0.0 : lastClientSyncedStepMagnitude;
        if (!Double.isNaN(lastClientDistanceStep)) {
            observedStep = Math.max(observedStep, Math.abs(lastClientDistanceStep));
        }

        return Math.max(clientMinLerpStepLimit, observedStep * clientLerpStepLimitMultiplier);
    }

    private static double sharedBoundaryDistance(RailSegment segment, RailSegment otherSegment, double segmentLength) {
        if (sharesEndpoint(segment.startPos(), otherSegment)) {
            return 0.0;
        }

        if (sharesEndpoint(segment.endPos(), otherSegment)) {
            return segmentLength;
        }

        return Double.NaN;
    }

    private static boolean sharesEndpoint(BlockPos pos, RailSegment segment) {
        return pos.distManhattan(segment.startPos()) <= 1 || pos.distManhattan(segment.endPos()) <= 1;
    }

    private static double previousOffsetFromBoundary(double distance, double boundary, double traceLength) {
        return boundary >= traceLength * 0.5 ? distance - boundary : -distance;
    }

    private static double nextOffsetFromBoundary(double distance, double boundary, double traceLength) {
        return boundary <= traceLength * 0.5 ? distance : traceLength - distance;
    }

    private static double distanceOnPreviousSegment(double offset, double boundary, double traceLength) {
        double distance = boundary >= traceLength * 0.5 ? boundary + offset : -offset;
        return Mth.clamp(distance, 0.0, traceLength);
    }

    private static double distanceOnNextSegment(double offset, double boundary, double traceLength) {
        double distance = boundary <= traceLength * 0.5 ? offset : boundary - offset;
        return Mth.clamp(distance, 0.0, traceLength);
    }
}
