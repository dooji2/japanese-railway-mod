package com.dooji.jrm.entity;

import com.dooji.jrm.Constants;
import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.train.physics.TrainSuspensionSystem;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailCursor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioTrainDriverController;
import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainConsistManager;
import com.dooji.jrm.train.TrainCouplerEnd;
import com.dooji.jrm.train.TrainCouplingManager;
import com.dooji.jrm.train.TrainChunkLoader;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainPersistence;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.door.TrainDoorSystem;
import com.dooji.jrm.train.safety.ats.TrainAtsSystem;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.simulation.BrakeMode;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import com.dooji.jrm.train.simulation.PneumaticReservoir;
import com.dooji.jrm.train.simulation.TrainBrakeSystem;
import com.dooji.jrm.train.simulation.TrainMotionSystem;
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
    private double mass = massRef;

    private double brakeCylinderKpa;
    private double mainReservoirKpa;
    private boolean compressorActive;

    private BrakePipeModel brakePipe;
    private double brakePipeNormalKpa;

    private PneumaticReservoir brakeCylinderReservoir;
    private PneumaticReservoir mainReservoirReservoir;

    private double brakePipeKpa;
    private double brakePipeRefKpa;
    private double brakePipeDropRateKpaPerSec;
    private double lastBrakePipeKpa = Double.NaN;

    private BrakeMode brakeCylinderMode = BrakeMode.RELEASE;

    private Vec3 lastRailDir = new Vec3(0.0, 0.0, 1.0);
    private int forwardSign = 1;
    private int driveSign = 1;
    private int reverser = 0;

    private boolean doorLeftTarget;
    private boolean doorRightTarget;
    private float doorLeftProgress;
    private float doorRightProgress;
    private float doorLeftProgressO;
    private float doorRightProgressO;
    private boolean doorLeftTargetO;
    private boolean doorRightTargetO;
    private int doorLeftDelayTicks;
    private int doorRightDelayTicks;

    private ResourceLocation trainType = TrainRegistry.defaultId;
    private TrainDefinition runtimeDefinition;
    private UUID frontBogieUuid;
    private UUID rearBogieUuid;
    private UUID consistId = UUID.randomUUID();
    private double railHeight;

    private int throttleNotch;
    private double lastSpeedSample;
    private double currentAccelKmhPerSec;
    private double motorAccelKmhPerSec;
    private double lastAccelMs2;
    private double currentJerkMs3;
    private double lastTravelSpeedMs;
    private double lastLateralAccelMs2;
    private double lastCurvaturePerMeter;
    private double lastSlopeRadians;
    private final TrainSuspensionSystem suspension = new TrainSuspensionSystem();
    
    private float bodyRollPrev;
    private float bodyRollNow;
    private float bodyPitchPrev;
    private float bodyPitchNow;
    private float bodyHeavePrev;
    private float bodyHeaveNow;
    private float bodySwayPrev;
    private float bodySwayNow;
    private float bodyHuntYawPrev;
    private float bodyHuntYawNow;
    private float longAccelPrev;
    private float longAccelNow;
    private float longJerkPrev;
    private float longJerkNow;

    private int currentSpeedLimit;
    private int atsState;
    private int atsOverspeedTicks;
    private boolean atsEmergencyActive;
    private boolean atsServiceBrakeActive;
    private boolean atsAcknowledged;
    private boolean atsResetRequested;
    private int atsAckTicks;
    private RailSegment atsPrevSegment;
    private double atsPrevRawDistance;
    private double atsPrevNormDistance;
    private boolean atsPrevValid;
    private RailSegment atsLastBeaconSegment;
    private double atsLastBeaconDistance;
    private boolean atsLastBeaconValid;
    private boolean atsPPatternActive;
    private double atsPPatternDistanceM;
    private double atsPPatternTargetSpeedKmh;
    private int atsPPatternSource;
    private double atsPSpeedFilteredKmh;
    private int atsPServiceOverspeedTicks;
    private int atsPEmergencyOverspeedTicks;
    private int atsPReleaseTicks;
    private int atsPEmergencyReleaseTicks;
    private boolean atsPWarningActive;

    private boolean interiorLightsOn;
    private boolean pantographRaised;
    private float pantographProgress;
    private boolean pantographInitialized;
    private boolean linePowered;
    private boolean seatsSpawned;
    private int seatSpawnDelay;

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
    private int missingBogieRecoveryTicks;
    private double couplerFrontOffsetOverride = Double.NaN;
    private double couplerRearOffsetOverride = Double.NaN;

    private double lineCurrentA;
    private double tractionCurrentA;
    private double scenarioRemainingDistance = Double.POSITIVE_INFINITY;
    private int scenarioDwellTicksRemaining;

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

    private void syncBogieEntityIds(TrainBogieEntity front, TrainBogieEntity rear) {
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
        this.setLineCurrentA(0.0);
        this.lastSpeedSample = 0.0;
        this.currentAccelKmhPerSec = 0.0;
        this.lastAccelMs2 = 0.0;
        this.currentJerkMs3 = 0.0;
        this.lastTravelSpeedMs = 0.0;
        this.lastLateralAccelMs2 = 0.0;
        this.lastCurvaturePerMeter = 0.0;
        this.lastSlopeRadians = 0.0;
        this.suspension.reset();
        this.entityData.set(TrainEntityDataKeys.dataBodyRoll, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataBodyPitch, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataBodyHeave, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataBodySway, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataBodyHuntYaw, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataLongAccel, 0.0f);
        this.entityData.set(TrainEntityDataKeys.dataLongJerk, 0.0f);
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
        tickPantograph();

        if (isServerSide()) {
            String syncedConsistId = entityData.get(TrainEntityDataKeys.dataConsistId);
            String expectedConsistId = consistId == null ? "" : consistId.toString();
            if (!expectedConsistId.equals(syncedConsistId)) {
                syncConsistIdData();
            }
        }

        if (level().isClientSide) {
            tickDoors();
            bodyRollPrev = bodyRollNow;
            bodyPitchPrev = bodyPitchNow;
            bodyHeavePrev = bodyHeaveNow;
            bodySwayPrev = bodySwayNow;
            bodyHuntYawPrev = bodyHuntYawNow;
            longAccelPrev = longAccelNow;
            longJerkPrev = longJerkNow;

            bodyRollNow = entityData.get(TrainEntityDataKeys.dataBodyRoll);
            bodyPitchNow = entityData.get(TrainEntityDataKeys.dataBodyPitch);
            bodyHeaveNow = entityData.get(TrainEntityDataKeys.dataBodyHeave);
            bodySwayNow = entityData.get(TrainEntityDataKeys.dataBodySway);
            bodyHuntYawNow = entityData.get(TrainEntityDataKeys.dataBodyHuntYaw);
            longAccelNow = entityData.get(TrainEntityDataKeys.dataLongAccel);
            longJerkNow = entityData.get(TrainEntityDataKeys.dataLongJerk);

            double speedNow = getSpeed();
            currentAccelKmhPerSec = (speedNow - lastSpeedSample) * 72.0 * 20.0;
            lastSpeedSample = speedNow;
            Vec3 prev = position();
            runLerp();
            setDeltaMovement(position().subtract(prev));
            return;
        }

        TrainChunkLoader.update(this);
        if (railAnchor == null) {
            return;
        }

        TrainConsist consist = getConsist();
        if (consist == null && pendingConsistLead != null) {
            boolean rebuilt = TrainConsistManager.registerPending(this, pendingConsistLead, pendingConsistIndex, pendingConsistSize, pendingConsistInverted);
            if (rebuilt) {
                pendingConsistLead = null;
                pendingConsistIndex = -1;
                pendingConsistSize = 1;
                pendingConsistInverted = false;
                consist = getConsist();
            }
        }

        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        syncBogieEntityIds(front, rear);

        if (front == null || rear == null) {
            missingBogieRecoveryTicks++;
            boolean waitingForKnownBogies = frontBogieUuid != null || rearBogieUuid != null;
            if (!waitingForKnownBogies) {
                RailTrace railTrace = ensureRailTrace();
                if (railTrace != null && !Double.isNaN(frontDistance) && !Double.isNaN(rearDistance)) {
                    initializePlacement(railTrace, frontDistance, rearDistance);
                }
            }

            if (missingBogieRecoveryTicks >= 40) {
                recoverBogies();
            }

            return;
        }

        missingBogieRecoveryTicks = 0;

        TrainCouplingManager.tick(level());
        ScenarioTrainDriverController.tick(this);
        consist = getConsist();
        if (consist != null) {
            if (consist.isLead(this)) {
                updateSpeedLimitAndAts(front);
                updateSpeedWithConsist(consist);
            } else if (consist.lead() != null) {
                speed = consist.lead().getSpeed();
                syncSpeedData();
            }
        } else {
            updateSpeedLimitAndAts(front);
            TrainMotionSystem.updateSpeed(this);
        }

        tickDoors();

        int consistSign = driveSign;
        if (consist != null && consist.lead() != null) {
            consistSign = consist.lead().getDriveSign();
        }

        Vec3 previousPosition = position();
        Vec3 previousRailDirection = getRailDirection();
        double travelDelta = speed * consistSign;
        if (consist != null) {
            if (consist.isLead(this)) {
                TrainConsistManager.advanceConsist(consist, travelDelta);
                for (TrainConsist.CarState car : consist.cars()) {
                    if (car.train().hasBlockedBogies()) {
                        for (TrainConsist.CarState blockedCar : consist.cars()) {
                            blockedCar.train().resetMotionState();
                        }

                        break;
                    }
                }
            } else {
                updateFromBogies(front, rear);
            }
        } else {
            front.advance(travelDelta);
            rear.advance(travelDelta);

            if (front.isBlocked() || rear.isBlocked()) {
                this.resetMotionState();
            }

            updateFromBogies(front, rear);
        }

        setDeltaMovement(position().subtract(previousPosition));
        Vec3 currentRailDirection = getRailDirection();
        if (Math.abs(getX() - previousPosition.x) > 1.0e-4
                || Math.abs(getZ() - previousPosition.z) > 1.0e-4
                || Math.abs(currentRailDirection.x - previousRailDirection.x) > 1.0e-4
                || Math.abs(currentRailDirection.z - previousRailDirection.z) > 1.0e-4) {
            ScenarioMapPushManager.markDirty(level());
        }

        tickSeatSpawn();
        updateSuspension(front, rear);
        
        currentAccelKmhPerSec = (speed - lastSpeedSample) * 72.0 * 20.0;
        lastSpeedSample = speed;
    }

    private void updateSuspension(TrainBogieEntity front, TrainBogieEntity rear) {
        double deltaTimeSeconds = 0.05;
        Vec3 bodyForward = front.position().subtract(rear.position());
        if (bodyForward.lengthSqr() <= 1.0e-9) {
            return;
        }

        bodyForward = bodyForward.normalize();
        if (isInvertedInConsist()) {
            bodyForward = bodyForward.scale(-1.0);
        }
        Vec3 travelTangent = front.getTangent().add(rear.getTangent());
        if (travelTangent.lengthSqr() <= 1.0e-9) {
            travelTangent = front.getTangent();
        }

        travelTangent = travelTangent.normalize();
        int directionSign = bodyForward.dot(travelTangent) >= 0.0 ? 1 : -1;

        double speedMetersPerSecond = speed * 20.0;
        double speedKmh = speed * 72.0;
        double travelSpeedMetersPerSecond = speedMetersPerSecond * directionSign;

        double accelRaw = (travelSpeedMetersPerSecond - lastTravelSpeedMs) / deltaTimeSeconds;
        lastTravelSpeedMs = travelSpeedMetersPerSecond;
        double accelMetersPerSecondSquared = Mth.clamp(accelRaw, -2.4, 1.8);
        double jerkRaw = (accelMetersPerSecondSquared - lastAccelMs2) / deltaTimeSeconds;
        double jerkLimited = Mth.clamp(jerkRaw, -3.5, 3.5);
        currentJerkMs3 = Mth.lerp(0.18, currentJerkMs3, jerkLimited);
        lastAccelMs2 = accelMetersPerSecondSquared;

        double curvature = 0.0;
        double bogieSpacing = front.position().distanceTo(rear.position());
        if (bogieSpacing > 1.0) {
            Vec3 frontTangent = front.getTangent();
            Vec3 rearTangent = rear.getTangent();
            double frontYawRadians = Math.atan2(frontTangent.x, frontTangent.z);
            double rearYawRadians = Math.atan2(rearTangent.x, rearTangent.z);
            double deltaYaw = Mth.wrapDegrees(Mth.RAD_TO_DEG * (frontYawRadians - rearYawRadians)) * Mth.DEG_TO_RAD;
            curvature = deltaYaw / bogieSpacing;
        }

        curvature *= directionSign;
        double lateralAccel = speedMetersPerSecond * speedMetersPerSecond * curvature;
        double lateralAccelRateRaw = (lateralAccel - lastLateralAccelMs2) / deltaTimeSeconds;
        double lateralAccelRate = Mth.clamp(lateralAccelRateRaw, -4.0, 4.0);
        lastLateralAccelMs2 = lateralAccel;

        Vec3 frontTangent = front.getTangent();
        Vec3 rearTangent = rear.getTangent();
        double frontSlopeRadians = Math.atan2(frontTangent.y, frontTangent.horizontalDistance());
        double rearSlopeRadians = Math.atan2(rearTangent.y, rearTangent.horizontalDistance());
        double trackSlopeRadians = (frontSlopeRadians + rearSlopeRadians) * 0.5;
        double slopeRateRaw = (trackSlopeRadians - lastSlopeRadians) / deltaTimeSeconds;
        double slopeRate = Mth.clamp(slopeRateRaw, -0.40, 0.40);
        lastSlopeRadians = trackSlopeRadians;

        double curvatureRateRaw = (curvature - lastCurvaturePerMeter) / deltaTimeSeconds;
        double curvatureRate = Mth.clamp(curvatureRateRaw, -0.50, 0.50);
        lastCurvaturePerMeter = curvature;

        double geometryExcitation = curvatureRate * 0.18 + slopeRate * 0.85;
        geometryExcitation = Mth.clamp(geometryExcitation, -0.20, 0.20);

        if (Math.abs(speedKmh) < 0.5 && Math.abs(accelMetersPerSecondSquared) < 0.08) {
            accelMetersPerSecondSquared = 0.0;
            currentJerkMs3 = Mth.lerp(0.30, currentJerkMs3, 0.0);
            lateralAccelRate = Mth.lerp(0.30, lateralAccelRate, 0.0);
        }

        suspension.tick(speedKmh, accelMetersPerSecondSquared, lateralAccel, geometryExcitation, lateralAccelRate, deltaTimeSeconds, getDefinition().suspension());

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataBodyRoll, (float) suspension.getRollDisplacement());
            entityData.set(TrainEntityDataKeys.dataBodyPitch, (float) suspension.getPitchDisplacement());
            entityData.set(TrainEntityDataKeys.dataBodyHeave, (float) suspension.getHeaveDisplacement());
            entityData.set(TrainEntityDataKeys.dataBodySway, (float) suspension.getSwayDisplacement());
            entityData.set(TrainEntityDataKeys.dataBodyHuntYaw, (float) suspension.getHuntYawDisplacement());
            entityData.set(TrainEntityDataKeys.dataLongAccel, (float) accelMetersPerSecondSquared);
            entityData.set(TrainEntityDataKeys.dataLongJerk, (float) currentJerkMs3);
        }
    }

    private void updateSpeedWithConsist(TrainConsist consist) {
        TrainMotionSystem.updateSpeedWithConsist(this, consist);
    }

    private TrainConsist getConsist() {
        return TrainConsistManager.getConsist(this);
    }

    private boolean isInvertedInConsist() {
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

    public void setLineCurrentA(double currentA) {
        lineCurrentA = Math.max(0.0, currentA);
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataLineCurrent, (float) lineCurrentA);
        }
    }

    public boolean isLinePowered() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataLinePowered) : linePowered;
    }

    public void setLinePowered(boolean powered) {
        linePowered = powered;
        if (!linePowered && interiorLightsOn) {
            setInteriorLightsOn(false);
        }

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataLinePowered, linePowered);
        }
    }

    public void setTractionCurrentA(double currentA) {
        tractionCurrentA = Math.max(0.0, currentA);
    }

    private void tickDoors() {
        TrainDoorSystem.tickDoors(this);
    }

    private void updateSpeedLimitAndAts(TrainBogieEntity front) {
        TrainAtsSystem.updateSpeedLimitAndAts(this, front);
    }

    public float getDoorLeftProgress() {
        return doorLeftProgress;
    }

    public float getDoorRightProgress() {
        return doorRightProgress;
    }

    public float getDoorLeftProgressO() {
        return doorLeftProgressO;
    }

    public float getDoorRightProgressO() {
        return doorRightProgressO;
    }

    public void setDoorLeftProgressO(float progress) {
        doorLeftProgressO = progress;
    }

    public void setDoorRightProgressO(float progress) {
        doorRightProgressO = progress;
    }

    public boolean isDoorLeftTargetPreviousOpen() {
        return doorLeftTargetO;
    }

    public boolean isDoorRightTargetPreviousOpen() {
        return doorRightTargetO;
    }

    public void setDoorLeftTargetPreviousOpen(boolean open) {
        doorLeftTargetO = open;
    }

    public void setDoorRightTargetPreviousOpen(boolean open) {
        doorRightTargetO = open;
    }

    public int getDoorLeftDelayTicks() {
        return doorLeftDelayTicks;
    }

    public int getDoorRightDelayTicks() {
        return doorRightDelayTicks;
    }

    public void setDoorLeftDelayTicks(int delayTicks) {
        doorLeftDelayTicks = delayTicks;
    }

    public void setDoorRightDelayTicks(int delayTicks) {
        doorRightDelayTicks = delayTicks;
    }

    public void decrementDoorLeftDelayTicks() {
        if (doorLeftDelayTicks > 0) {
            doorLeftDelayTicks--;
        }
    }

    public void decrementDoorRightDelayTicks() {
        if (doorRightDelayTicks > 0) {
            doorRightDelayTicks--;
        }
    }

    public void acknowledgeAts() {
        TrainAtsSystem.acknowledgeAts(this);
    }

    public boolean isDoorLeftTargetOpen() {
        return doorLeftTarget;
    }

    public boolean isDoorRightTargetOpen() {
        return doorRightTarget;
    }

    public void setDoorLeftTargetLocal(boolean open) {
        doorLeftTarget = open;
    }

    public void setDoorRightTargetLocal(boolean open) {
        doorRightTarget = open;
    }

    public void setDoorLeftProgress(float progress) {
        doorLeftProgress = progress;
    }

    public void setDoorRightProgress(float progress) {
        doorRightProgress = progress;
    }

    public void syncDoorTargetsToData() {
        entityData.set(TrainEntityDataKeys.dataDoorLeftTarget, doorLeftTarget);
        entityData.set(TrainEntityDataKeys.dataDoorRightTarget, doorRightTarget);
    }

    public void syncDoorProgressToData() {
        entityData.set(TrainEntityDataKeys.dataDoorLeftProgress, doorLeftProgress);
        entityData.set(TrainEntityDataKeys.dataDoorRightProgress, doorRightProgress);
    }

    public void toggleDoor(TrainDoorSide side) {
        if (!isLinePowered()) {
            return;
        }

        if (side == TrainDoorSide.LEFT) {
            setDoorLeftTarget(!doorLeftTarget);
        } else if (side == TrainDoorSide.RIGHT) {
            setDoorRightTarget(!doorRightTarget);
        } else if (side == TrainDoorSide.BOTH) {
            boolean nextDoorStateOpen = !(doorLeftTarget || doorRightTarget);
            setDoorLeftTarget(nextDoorStateOpen);
            setDoorRightTarget(nextDoorStateOpen);
        }
    }

    public void setDoorLeftTarget(boolean open) {
        doorLeftTarget = open;
        syncDoorTargetsToData();
    }

    public void setDoorRightTarget(boolean open) {
        doorRightTarget = open;
        syncDoorTargetsToData();
    }

    public boolean areInteriorLightsOn() {
        return entityData.get(TrainEntityDataKeys.dataInteriorLights);
    }

    public void toggleInteriorLights() {
        if (!isLinePowered()) {
            return;
        }

        setInteriorLightsOn(!interiorLightsOn);
    }

    public void setInteriorLightsOn(boolean enabled) {
        interiorLightsOn = enabled;
        entityData.set(TrainEntityDataKeys.dataInteriorLights, interiorLightsOn);
    }

    public boolean isPantographRaised() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataPantographRaised) : pantographRaised;
    }

    public void setPantographRaised(boolean raised) {
        boolean wasInitialized = pantographInitialized;
        pantographRaised = raised && getDefinition().hasPantograph();
        if (!wasInitialized) {
            pantographProgress = pantographRaised ? 1.0f : 0.0f;
        }
        pantographInitialized = true;
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataPantographRaised, pantographRaised);
            if (!wasInitialized) {
                entityData.set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
            }
        }
    }

    public void togglePantograph() {
        if (!getDefinition().hasPantograph()) {
            return;
        }

        setPantographRaised(!pantographRaised);
    }

    public float getPantographProgress() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataPantographProgress) : pantographProgress;
    }

    public void setPantographProgress(float progress) {
        pantographProgress = Mth.clamp(progress, 0.0f, 1.0f);
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    public boolean isMotorized() {
        return getDefinition().motorized();
    }

    public boolean hasCompressorCapability() {
        return getDefinition().hasCompressor();
    }

    public int getFrontBogieEntityId() {
        return entityData.get(TrainEntityDataKeys.frontBogieId);
    }

    public int getRearBogieEntityId() {
        return entityData.get(TrainEntityDataKeys.rearBogieId);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() != null && !level().isClientSide) {
            ScenarioMapPushManager.markDirty(level());
            TrainChunkLoader.clear(this);
            TrainConsistManager.onTrainRemoved(this);
        }

        super.remove(reason);
        if (level() == null || level().isClientSide) {
            return;
        }

        removeBogie(frontBogieUuid);
        removeBogie(rearBogieUuid);
        discardSeats();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        TrainDefinition trainDefinition = getDefinition();
        return EntityDimensions.scalable(trainDefinition.bodyWidth(), trainDefinition.bodyHeight());
    }

    public float getBodyRoll(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataBodyRoll);
        }
        return Mth.lerp(partialTicks, bodyRollPrev, bodyRollNow);
    }

    public float getBodyPitch(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataBodyPitch);
        }

        return Mth.lerp(partialTicks, bodyPitchPrev, bodyPitchNow);
    }

    public float getBodyHeave(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataBodyHeave);
        }

        return Mth.lerp(partialTicks, bodyHeavePrev, bodyHeaveNow);
    }

    public float getBodySway(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataBodySway);
        }

        return Mth.lerp(partialTicks, bodySwayPrev, bodySwayNow);
    }

    public float getBodyHuntYaw(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataBodyHuntYaw);
        }

        return Mth.lerp(partialTicks, bodyHuntYawPrev, bodyHuntYawNow);
    }

    public float getLongAccel(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataLongAccel);
        }

        return Mth.lerp(partialTicks, longAccelPrev, longAccelNow);
    }

    public float getLongJerk(float partialTicks) {
        if (level() == null || !level().isClientSide) {
            return entityData.get(TrainEntityDataKeys.dataLongJerk);
        }
        
        return Mth.lerp(partialTicks, longJerkPrev, longJerkNow);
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

    public TrainDefinition getDefinition() {
        if (runtimeDefinition != null) {
            return runtimeDefinition;
        }

        return TrainRegistry.get(getTrainType());
    }

    public TrainDefinition getRuntimeDefinition() {
        return runtimeDefinition;
    }

    public void setRuntimeDefinition(TrainDefinition trainDefinition) {
        runtimeDefinition = trainDefinition;
        ensurePantographInitialized();
    }

    public void clearRuntimeDefinition() {
        runtimeDefinition = null;
        ensurePantographInitialized();
    }

    public void setPendingConsist(UUID consistLead, int consistIndex, int consistSize, boolean consistInverted) {
        pendingConsistLead = consistLead;
        pendingConsistIndex = consistIndex;
        pendingConsistSize = Math.max(1, consistSize);
        pendingConsistInverted = consistInverted;
    }

    public void setTrainType(ResourceLocation trainTypeId) {
        if (runtimeDefinition != null && trainTypeId != null && !runtimeDefinition.id().equals(trainTypeId)) {
            runtimeDefinition = null;
        }

        TrainDefinition previousDefinition = getDefinition();
        TrainBogieEntity front = null;
        TrainBogieEntity rear = null;
        RailAnchor frontAnchor = null;
        RailAnchor rearAnchor = null;
        RailSegment sourceSegment = null;
        double centerDistance = Double.NaN;
        int orientationSign = forwardSign >= 0 ? 1 : -1;

        if (isServerSide()) {
            front = findBogie(frontBogieUuid);
            rear = findBogie(rearBogieUuid);
            frontAnchor = front != null ? front.getAnchor() : null;
            rearAnchor = rear != null ? rear.getAnchor() : null;
            if (frontAnchor != null) {
                sourceSegment = frontAnchor.railSegment();
            } else if (rearAnchor != null) {
                sourceSegment = rearAnchor.railSegment();
            } else if (railAnchor != null) {
                sourceSegment = railAnchor.railSegment();
            }

            if (frontAnchor != null && rearAnchor != null) {
                frontDistance = frontAnchor.distanceAlong();
                rearDistance = rearAnchor.distanceAlong();
            } else if (Double.isNaN(frontDistance) || Double.isNaN(rearDistance)) {
                ensureDistances();
            }

            if (!Double.isNaN(frontDistance) && !Double.isNaN(rearDistance)) {
                centerDistance = (frontDistance + rearDistance) * 0.5;
            }
        }

        trainType = trainTypeId;

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataTrainType, trainType.toString());
        }

        syncBrakeState();
        refreshDimensions();

        if (isServerSide()) {
            RailTrace railTrace = null;
            if (sourceSegment != null) {
                railTrace = RailTrace.build(sourceSegment, RailTrace.sampleCount(sourceSegment));
            }

            if (railTrace == null) {
                railTrace = ensureRailTrace();
            }

            if (!Double.isNaN(centerDistance) && railTrace != null && front != null && rear != null) {
                TrainDefinition trainDefinition = getDefinition();
                frontDistance = centerDistance + trainDefinition.resolvedFrontOffset() * orientationSign;
                rearDistance = centerDistance + trainDefinition.resolvedRearOffset() * orientationSign;
                clampDistances(railTrace);

                RailSegment railSegment = railTrace.railSegment();
                front.setTrainType(trainType);
                rear.setTrainType(trainType);
                front.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), frontDistance));
                rear.setAnchor(new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), rearDistance));

                initializePlacement(railTrace, frontDistance, rearDistance);
                double nextCenterDistance = (frontDistance + rearDistance) * 0.5;
                railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                        railSegment.endFacing(), nextCenterDistance);
            } else {
                frontDistance = Double.NaN;
                rearDistance = Double.NaN;
                ensureDistances();

                if (front != null) {
                    front.setTrainType(trainType);
                }

                if (rear != null) {
                    rear.setTrainType(trainType);
                }
            }

            if (front != null || rear != null || seatsSpawned) {
                double range = Math.max(previousDefinition.bodyLength(), getDefinition().bodyLength());
                discardSeats(range);
            }
        } else {
            frontDistance = Double.NaN;
            rearDistance = Double.NaN;
            ensureDistances();
        }

        scheduleSeatSpawn();
    }

    public void setTrainTypeLocal(ResourceLocation trainTypeId) {
        trainType = trainTypeId != null ? trainTypeId : TrainRegistry.defaultId;
        ensurePantographInitialized();
    }

    public void setRailHeight(double height) {
        railHeight = height;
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
        return railHeight;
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

    public int getCurrentSpeedLimit() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataSpeedLimit) : currentSpeedLimit;
    }

    public int getAtsState() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataAtsState) : atsState;
    }

    public double getAtsPPatternTargetSpeedKmh() {
        return entityData.get(TrainEntityDataKeys.dataAtsPPatternTargetSpeed);
    }

    public double getAtsPPatternDistanceM() {
        return entityData.get(TrainEntityDataKeys.dataAtsPPatternDistance);
    }

    public double getAtsPServicePatternSpeedKmh() {
        return entityData.get(TrainEntityDataKeys.dataAtsPServicePatternSpeed);
    }

    public double getAtsPEmergencyPatternSpeedKmh() {
        return entityData.get(TrainEntityDataKeys.dataAtsPEmergencyPatternSpeed);
    }

    public int getAtsPPatternSource() {
        return entityData.get(TrainEntityDataKeys.dataAtsPPatternSource);
    }

    public int getCurrentSpeedLimitValue() {
        return currentSpeedLimit;
    }

    public void setCurrentSpeedLimit(int speedLimit) {
        currentSpeedLimit = speedLimit;
    }

    public int getAtsStateValue() {
        return atsState;
    }

    public void setAtsStateValue(int state) {
        atsState = state;
    }

    public int getAtsOverspeedTicks() {
        return atsOverspeedTicks;
    }

    public void setAtsOverspeedTicks(int ticks) {
        atsOverspeedTicks = ticks;
    }

    public boolean isAtsEmergencyActiveFlag() {
        return atsEmergencyActive;
    }

    public void setAtsEmergencyActiveFlag(boolean active) {
        atsEmergencyActive = active;
    }

    public boolean isAtsServiceBrakeActiveFlag() {
        return atsServiceBrakeActive;
    }

    public void setAtsServiceBrakeActiveFlag(boolean active) {
        atsServiceBrakeActive = active;
    }

    public boolean isAtsAcknowledgedFlag() {
        return atsAcknowledged;
    }

    public void setAtsAcknowledgedFlag(boolean acknowledged) {
        atsAcknowledged = acknowledged;
    }

    public boolean isAtsResetRequestedFlag() {
        return atsResetRequested;
    }

    public void setAtsResetRequestedFlag(boolean resetRequested) {
        atsResetRequested = resetRequested;
    }

    public int getAtsAckTicksValue() {
        return atsAckTicks;
    }

    public void setAtsAckTicksValue(int ticks) {
        atsAckTicks = ticks;
    }

    public RailSegment getAtsPrevSegment() {
        return atsPrevSegment;
    }

    public void setAtsPrevSegment(RailSegment railSegment) {
        atsPrevSegment = railSegment;
    }

    public double getAtsPrevRawDistance() {
        return atsPrevRawDistance;
    }

    public void setAtsPrevRawDistance(double distance) {
        atsPrevRawDistance = distance;
    }

    public double getAtsPrevNormDistance() {
        return atsPrevNormDistance;
    }

    public void setAtsPrevNormDistance(double distance) {
        atsPrevNormDistance = distance;
    }

    public boolean isAtsPrevValid() {
        return atsPrevValid;
    }

    public void setAtsPrevValid(boolean valid) {
        atsPrevValid = valid;
    }

    public RailSegment getAtsLastBeaconSegment() {
        return atsLastBeaconSegment;
    }

    public void setAtsLastBeaconSegment(RailSegment railSegment) {
        atsLastBeaconSegment = railSegment;
    }

    public double getAtsLastBeaconDistance() {
        return atsLastBeaconDistance;
    }

    public void setAtsLastBeaconDistance(double distance) {
        atsLastBeaconDistance = distance;
    }

    public boolean isAtsLastBeaconValid() {
        return atsLastBeaconValid;
    }

    public void setAtsLastBeaconValid(boolean valid) {
        atsLastBeaconValid = valid;
    }

    public boolean isAtsPPatternActiveFlag() {
        return atsPPatternActive;
    }

    public void setAtsPPatternActiveFlag(boolean active) {
        atsPPatternActive = active;
    }

    public double getAtsPPatternDistanceMValue() {
        return atsPPatternDistanceM;
    }

    public void setAtsPPatternDistanceMValue(double distanceMeters) {
        atsPPatternDistanceM = distanceMeters;
    }

    public double getAtsPPatternTargetSpeedKmhValue() {
        return atsPPatternTargetSpeedKmh;
    }

    public void setAtsPPatternTargetSpeedKmhValue(double speedKmh) {
        atsPPatternTargetSpeedKmh = speedKmh;
    }

    public int getAtsPPatternSourceValue() {
        return atsPPatternSource;
    }

    public void setAtsPPatternSourceValue(int source) {
        atsPPatternSource = source;
    }

    public double getAtsPSpeedFilteredKmh() {
        return atsPSpeedFilteredKmh;
    }

    public void setAtsPSpeedFilteredKmh(double speedKmh) {
        atsPSpeedFilteredKmh = speedKmh;
    }

    public int getAtsPServiceOverspeedTicks() {
        return atsPServiceOverspeedTicks;
    }

    public void setAtsPServiceOverspeedTicks(int ticks) {
        atsPServiceOverspeedTicks = ticks;
    }

    public int getAtsPEmergencyOverspeedTicks() {
        return atsPEmergencyOverspeedTicks;
    }

    public void setAtsPEmergencyOverspeedTicks(int ticks) {
        atsPEmergencyOverspeedTicks = ticks;
    }

    public int getAtsPReleaseTicks() {
        return atsPReleaseTicks;
    }

    public void setAtsPReleaseTicks(int ticks) {
        atsPReleaseTicks = ticks;
    }

    public int getAtsPEmergencyReleaseTicks() {
        return atsPEmergencyReleaseTicks;
    }

    public void setAtsPEmergencyReleaseTicks(int ticks) {
        atsPEmergencyReleaseTicks = ticks;
    }

    public boolean isAtsPWarningActiveFlag() {
        return atsPWarningActive;
    }

    public void setAtsPWarningActiveFlag(boolean active) {
        atsPWarningActive = active;
    }

    public boolean isAtsPServiceBrakeActive() {
        return entityData.get(TrainEntityDataKeys.dataAtsPServiceActive);
    }

    public boolean isAtsPEmergencyActive() {
        return entityData.get(TrainEntityDataKeys.dataAtsPEmergencyActive);
    }

    public double getAtsAcknowledgeRemainingSec() {
        int ticks = level().isClientSide ? entityData.get(TrainEntityDataKeys.dataAtsAckTicks) : atsAckTicks;
        return Math.max(0, ticks) / 20.0;
    }

    public int getThrottleNotch() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataThrottle) : throttleNotch;
    }

    public void setThrottleNotch(int notch) {
        throttleNotch = notch;
    }

    public double getCurrentAccelKmhPerSec() {
        return currentAccelKmhPerSec;
    }

    public double getMotorAccelKmhPerSec() {
        return motorAccelKmhPerSec;
    }

    public void setMotorAccelKmhPerSec(double accelKmhPerSec) {
        motorAccelKmhPerSec = accelKmhPerSec;
    }

    public double getBrakeCylinderKpa() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataBrakeCylinder) : brakeCylinderKpa;
    }

    public void setBrakeCylinderKpa(double pressureKpa) {
        brakeCylinderKpa = pressureKpa;
    }

    public double getMainReservoirKpa() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataMainReservoir) : mainReservoirKpa;
    }

    public void setMainReservoirKpa(double pressureKpa) {
        mainReservoirKpa = pressureKpa;
    }

    public double getBrakePipeKpa() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataBrakePipe) : brakePipeKpa;
    }

    public void setBrakePipeKpa(double pressureKpa) {
        brakePipeKpa = pressureKpa;
    }

    public double getBrakePipeRefKpa() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataBrakePipeRef) : brakePipeRefKpa;
    }

    public void setBrakePipeRefKpa(double pressureKpa) {
        brakePipeRefKpa = pressureKpa;
    }

    public double getBrakePipeDropRateKpaPerSec() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataBrakePipeDropRate)
                : brakePipeDropRateKpaPerSec;
    }

    public void setBrakePipeDropRateKpaPerSec(double dropRateKpaPerSec) {
        brakePipeDropRateKpaPerSec = dropRateKpaPerSec;
    }

    public double getBrakePipeNormalKpa() {
        return brakePipeNormalKpa;
    }

    public void setBrakePipeNormalKpa(double pressureKpa) {
        brakePipeNormalKpa = pressureKpa;
    }

    public double getLastBrakePipeKpa() {
        return lastBrakePipeKpa;
    }

    public void setLastBrakePipeKpa(double pressureKpa) {
        lastBrakePipeKpa = pressureKpa;
    }

    public BrakePipeModel getBrakePipe() {
        return brakePipe;
    }

    public void setBrakePipe(BrakePipeModel model) {
        brakePipe = model;
    }

    public PneumaticReservoir getBrakeCylinderReservoir() {
        return brakeCylinderReservoir;
    }

    public void setBrakeCylinderReservoir(PneumaticReservoir reservoir) {
        brakeCylinderReservoir = reservoir;
    }

    public PneumaticReservoir getMainReservoirReservoir() {
        return mainReservoirReservoir;
    }

    public void setMainReservoirReservoir(PneumaticReservoir reservoir) {
        mainReservoirReservoir = reservoir;
    }

    public double getMass() {
        return mass;
    }

    public void setMass(double massTons) {
        mass = massTons;
    }

    public double getLineCurrentA() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataLineCurrent) : lineCurrentA;
    }

    public double getTractionCurrentA() {
        return tractionCurrentA;
    }

    public BrakeMode getBrakeCylinderMode() {
        if (level().isClientSide) {
            byte modeIndex = entityData.get(TrainEntityDataKeys.dataBcMode);
            BrakeMode[] values = BrakeMode.values();
            if (modeIndex < 0 || modeIndex >= values.length) {
                return BrakeMode.RELEASE;
            }

            return values[modeIndex];
        }

        return brakeCylinderMode;
    }

    public void setBrakeCylinderMode(BrakeMode mode) {
        brakeCylinderMode = mode;
    }

    public boolean isCompressorActive() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataCompressorActive) : compressorActive;
    }

    public void setCompressorActive(boolean active) {
        compressorActive = active;
    }

    public double getScenarioRemainingDistance() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataScenarioRemainingDistance) : scenarioRemainingDistance;
    }

    public void setScenarioRemainingDistance(double remainingDistance) {
        scenarioRemainingDistance = remainingDistance;
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataScenarioRemainingDistance, (float) remainingDistance);
        }
    }

    public int getScenarioDwellTicksRemaining() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataScenarioDwellTicksRemaining) : scenarioDwellTicksRemaining;
    }

    public void setScenarioDwellTicksRemaining(int dwellTicksRemaining) {
        scenarioDwellTicksRemaining = Math.max(dwellTicksRemaining, 0);
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataScenarioDwellTicksRemaining, scenarioDwellTicksRemaining);
        }
    }

    public void setAnchor(RailAnchor railAnchor) {
        this.railAnchor = railAnchor;
        ensureDistances();
        if (!level().isClientSide) {
            updateFromBogies();
            scheduleSeatSpawn();
        }
    }

    public void setAnchorLocal(RailAnchor railAnchor) {
        this.railAnchor = railAnchor;
    }

    public RailAnchor getAnchor() {
        return railAnchor;
    }

    public void setForwardSign(int sign) {
        int nextForwardSign = sign >= 0 ? 1 : -1;
        if (forwardSign == nextForwardSign) {
            return;
        }

        forwardSign = nextForwardSign;
        if (reverser != 0) {
            driveSign = forwardSign * reverser;
        } else {
            driveSign = forwardSign;
        }

        frontDistance = Double.NaN;
        rearDistance = Double.NaN;
        ensureDistances();
        if (isServerSide()) {
            updateFromBogies();
        }
    }

    public void setForwardSignLocal(int sign) {
        forwardSign = sign >= 0 ? 1 : -1;
    }

    public int getForwardSign() {
        return forwardSign;
    }

    public void addThrottleNotch(int throttleDelta, TrainSeatFacing facing) {
        addThrottleNotch(throttleDelta);
    }

    public void addThrottleNotch(int throttleDelta) {
        throttleNotch = Mth.clamp(throttleNotch + throttleDelta, getEmergencyBrakeNotch(), getMaxNotch());
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataThrottle, throttleNotch);
        }
    }

    public int getReverser() {
        return level().isClientSide ? entityData.get(TrainEntityDataKeys.dataReverser) : reverser;
    }

    public int getDriveSign() {
        return driveSign;
    }

    private void tickPantograph() {
        if (!isServerSide()) {
            return;
        }

        ensurePantographInitialized();
        float target = pantographRaised ? 1.0f : 0.0f;
        float next = Mth.approach(pantographProgress, target, 0.08f);
        if (Math.abs(next - pantographProgress) > 1.0e-4f) {
            setPantographProgress(next);
        } else if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    private void ensurePantographInitialized() {
        if (level() != null && level().isClientSide) {
            return;
        }

        if (pantographInitialized) {
            return;
        }

        pantographRaised = getDefinition().hasPantograph();
        pantographProgress = pantographRaised ? 1.0f : 0.0f;
        pantographInitialized = true;
        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataPantographRaised, pantographRaised);
            entityData.set(TrainEntityDataKeys.dataPantographProgress, pantographProgress);
        }
    }

    public void setDriveSignLocal(int sign) {
        driveSign = sign >= 0 ? 1 : -1;
    }

    public RailAnchor getFrontBogieAnchor() {
        TrainBogieEntity front = findBogie(frontBogieUuid);
        return front != null ? front.getAnchor() : null;
    }

    public boolean setReverser(int reverserDirection) {
        int nextReverser = Mth.clamp(reverserDirection, -1, 1);
        double speedKmh = Math.abs(speed * 72.0);
        if (speedKmh > 0.5) {
            return false;
        }

        reverser = nextReverser;

        if (nextReverser != 0) {
            driveSign = forwardSign * nextReverser;
        }

        if (driveSign == 0) {
            driveSign = forwardSign;
        }

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataReverser, reverser);
        }

        return true;
    }

    public void setReverserLocal(int reverserDirection) {
        reverser = Mth.clamp(reverserDirection, -1, 1);
        if (reverser != 0) {
            driveSign = forwardSign * reverser;
        }

        if (driveSign == 0) {
            driveSign = forwardSign;
        }
    }

    public boolean spawnBogies() {
        if (level() == null || railAnchor == null) {
            return false;
        }

        ensureDistances();
        double frontDist = frontDistance;
        double rearDist = rearDistance;

        if (Double.isNaN(frontDist) || Double.isNaN(rearDist)) {
            return false;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return false;
        }

        double length = railTrace.length();
        if (frontDist > length || rearDist < 0.0) {
            return false;
        }

        RailSegment railSegment = railTrace.railSegment();
        RailAnchor frontAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), frontDist);
        RailAnchor rearAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), rearDist);

        TrainBogieEntity front = new TrainBogieEntity(JRMEntities.trainBogie, level());
        front.setTrainType(trainType);
        front.setTrainId(getUUID());
        front.setRailHeight(railHeight);
        front.setIsFront(true);
        front.setAnchor(frontAnchor);

        TrainBogieEntity rear = new TrainBogieEntity(JRMEntities.trainBogie, level());
        rear.setTrainType(trainType);
        rear.setTrainId(getUUID());
        rear.setRailHeight(railHeight);
        rear.setIsFront(false);
        rear.setAnchor(rearAnchor);

        boolean okFront = level().addFreshEntity(front);
        boolean okRear = level().addFreshEntity(rear);

        if (!okFront || !okRear) {
            if (okFront) {
                front.discard();
            }

            if (okRear) {
                rear.discard();
            }

            return false;
        }

        frontBogieUuid = front.getUUID();
        rearBogieUuid = rear.getUUID();
        missingBogieRecoveryTicks = 0;
        syncBogieEntityIds(front, rear);
        updateFromBogies();

        return true;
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

    public void ensureDistances() {
        if (railAnchor == null) {
            return;
        }

        RailTrace railTrace = ensureRailTrace();
        if (railTrace == null) {
            return;
        }

        TrainDefinition trainDefinition = getDefinition();
        if (Double.isNaN(frontDistance) || Double.isNaN(rearDistance)) {
            double length = railTrace.length();
            double center = Mth.clamp(railAnchor.distanceAlong(), 0.0, length);
            double frontOffset = trainDefinition.resolvedFrontOffset();
            double rearOffset = trainDefinition.resolvedRearOffset();
            frontDistance = center + frontOffset * forwardSign;
            rearDistance = center + rearOffset * forwardSign;
        }

        clampDistances(railTrace);
    }

    private void clampDistances(RailTrace railTrace) {
        double length = railTrace.length();
        double min = Math.min(frontDistance, rearDistance);
        double max = Math.max(frontDistance, rearDistance);
        double shift = 0.0;
        if (min < 0.0) {
            shift = -min;
        }

        if (max + shift > length) {
            shift += length - (max + shift);
        }

        frontDistance = Mth.clamp(frontDistance + shift, 0.0, length);
        rearDistance = Mth.clamp(rearDistance + shift, 0.0, length);
    }

    public void updateFromBogies() {
        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        if (front != null && rear != null) {
            updateFromBogies(front, rear);
        }
    }

    private void updateFromBogies(TrainBogieEntity front, TrainBogieEntity rear) {
        Vec3 frontPos = front.position();
        Vec3 rearPos = rear.position();
        Vec3 directionVector = frontPos.subtract(rearPos);
        if (directionVector.lengthSqr() < 1e-9) {
            directionVector = front.getTangent();
        }

        Vec3 middlePosition = frontPos.add(rearPos).scale(0.5);
        Vec3 averageTangent = front.getTangent().add(rear.getTangent()).scale(0.5);
        applyPose(middlePosition, directionVector, averageTangent);

        if (!level().isClientSide) {
            updateAnchorFromBogies(front, rear, middlePosition);
        }
    }

    private void updateAnchorFromBogies(TrainBogieEntity front, TrainBogieEntity rear, Vec3 middlePosition) {
        RailHit centerHit = RailSegmentIndex.get(level()).findNearest(level(), middlePosition, 16.0);
        if (centerHit == null) {
            return;
        }

        RailSegment railSegment = centerHit.railSegment();
        railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(),
                railSegment.endFacing(), centerHit.bestDistanceAlong());
        RailAnchor frontAnchor = front.getAnchor();
        RailAnchor rearAnchor = rear.getAnchor();
        if (frontAnchor != null) {
            frontDistance = frontAnchor.distanceAlong();
        }

        if (rearAnchor != null) {
            rearDistance = rearAnchor.distanceAlong();
        }
    }

    public void initializePlacement(RailTrace railTrace, double frontDist, double rearDist) {
        if (railTrace == null) {
            return;
        }

        frontDistance = frontDist;
        rearDistance = rearDist;
        clampDistances(railTrace);
        RailGeometry.RailSample frontSample = railTrace.sampleAtDistance(frontDistance);
        RailGeometry.RailSample rearSample = railTrace.sampleAtDistance(rearDistance);
        Vec3 frontPos = frontSample.position();
        Vec3 rearPos = rearSample.position();

        Vec3 directionVector = frontPos.subtract(rearPos);
        Vec3 averageTangent = frontSample.tangent().add(rearSample.tangent()).scale(0.5);
        Vec3 middlePosition = frontPos.add(rearPos).scale(0.5);
        applyPose(middlePosition, directionVector, averageTangent);
    }

    private void applyPose(Vec3 railPosition, Vec3 directionVector, Vec3 railDirection) {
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
        CouplerPose couplerPose = couplerPose(position(), getRailDirection(), couplerEnd);
        return couplerPose.position();
    }

    public Vec3 getCouplerAxis(TrainCouplerEnd couplerEnd) {
        CouplerPose couplerPose = couplerPose(position(), getRailDirection(), couplerEnd);
        return couplerPose.axis();
    }

    public void applyConsistBrakeState(TrainConsist.CarState state) {
        if (state == null) {
            return;
        }

        brakeCylinderKpa = state.brakeCylinderKpa();
        brakePipeKpa = state.brakePipeKpa();
        brakePipeRefKpa = state.brakePipeRefKpa();
        brakePipeDropRateKpaPerSec = state.brakePipeDropRateKpaPerSec();
        mainReservoirKpa = state.mainReservoirKpa();
        brakeCylinderMode = state.brakeCylinderMode();
        compressorActive = state.compressorActive();

        if (brakeCylinderReservoir != null) {
            brakeCylinderReservoir.setGaugeKpa(brakeCylinderKpa);
        }

        if (mainReservoirReservoir != null) {
            mainReservoirReservoir.setGaugeKpa(mainReservoirKpa);
        }

        if (isServerSide()) {
            entityData.set(TrainEntityDataKeys.dataBrakeCylinder, (float) brakeCylinderKpa);
            entityData.set(TrainEntityDataKeys.dataBrakePipe, (float) brakePipeKpa);
            entityData.set(TrainEntityDataKeys.dataBrakePipeRef, (float) brakePipeRefKpa);
            entityData.set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) brakePipeDropRateKpaPerSec);
            entityData.set(TrainEntityDataKeys.dataMainReservoir, (float) mainReservoirKpa);
            entityData.set(TrainEntityDataKeys.dataBcMode, (byte) brakeCylinderMode.ordinal());
            entityData.set(TrainEntityDataKeys.dataCompressorActive, compressorActive);
        }
    }

    public double getConsistTotalMassKg() {
        return getConsist() != null ? getConsist().totalMassKg() : mass * 1000.0;
    }

    public double getConsistTotalBrakeForceN() {
        return getConsist() != null ? getConsist().totalBrakeForceN() : 0.0;
    }

    public double getConsistHeadPipeKpa() {
        return getConsist() != null ? getConsist().headPipeKpa() : brakePipeKpa;
    }

    public double getConsistTailPipeKpa() {
        return getConsist() != null ? getConsist().tailPipeKpa() : brakePipeKpa;
    }

    public double getConsistHeadBrakeCylinderKpa() {
        return getConsist() != null ? getConsist().headBrakeCylinderKpa() : brakeCylinderKpa;
    }

    public double getConsistTailBrakeCylinderKpa() {
        return getConsist() != null ? getConsist().tailBrakeCylinderKpa() : brakeCylinderKpa;
    }

    public double getConsistMainReservoirKpa() {
        return getConsist() != null ? getConsist().mainReservoirKpa() : mainReservoirKpa;
    }

    public boolean isConsistCompressorActive() {
        return getConsist() != null ? getConsist().isCompressorActive() : compressorActive;
    }

    public TrainSeatEntity findDriverSeat(TrainSeatFacing facing) {
        TrainDefinition trainDefinition = getDefinition();
        double searchRange = seatSearchRange(trainDefinition);
        List<TrainSeatEntity> seats = findNearbySeatEntities(searchRange);
        for (TrainSeatEntity seat : seats) {
            if (seat.getTrain() != this) {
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

    private TrainBogieEntity findBogie(UUID bogieId) {
        if (bogieId == null || level() == null) {
            return null;
        }

        TrainDefinition trainDefinition = getDefinition();
        Vec3 trainPosition = position();
        double range = Math.max(32.0, trainDefinition.bodyLength() * 4.0);
        AABB aabb = new AABB(trainPosition.x - range, trainPosition.y - range, trainPosition.z - range, trainPosition.x + range, trainPosition.y + range, trainPosition.z + range);
        List<TrainBogieEntity> bogies = level().getEntitiesOfClass(TrainBogieEntity.class, aabb);
        for (TrainBogieEntity bogie : bogies) {
            if (bogieId.equals(bogie.getUUID())) {
                return bogie;
            }
        }

        return null;
    }

    private void removeBogie(UUID bogieId) {
        TrainBogieEntity bogie = findBogie(bogieId);
        if (bogie != null) {
            bogie.discard();
        }
    }

    public void discardBogies() {
        removeBogie(frontBogieUuid);
        removeBogie(rearBogieUuid);
        frontBogieUuid = null;
        rearBogieUuid = null;
        missingBogieRecoveryTicks = 0;
    }

    public void shiftAlongRail(double distanceDelta) {
        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        if (front == null || rear == null) {
            return;
        }

        front.advance(distanceDelta);
        rear.advance(distanceDelta);
        updateFromBogies(front, rear);
    }

    public void shiftAlongRailProjected(double projectedDistance, TrainCouplerEnd couplerEnd, Vec3 worldDirection) {
        if (Math.abs(projectedDistance) <= 1.0e-6 || worldDirection == null || worldDirection.lengthSqr() <= 1.0e-9) {
            return;
        }

        Vec3 axis = worldDirection.normalize();
        double magnitude = Math.abs(projectedDistance);
        double sampleStep = Math.min(0.25, magnitude);
        double plusProjection = projectedShiftAfter(sampleStep, couplerEnd, axis);
        double minusProjection = projectedShiftAfter(-sampleStep, couplerEnd, axis);
        double targetSign = Math.signum(projectedDistance);

        double chosenDelta;
        if (Math.signum(plusProjection) == targetSign && Math.signum(minusProjection) != targetSign) {
            chosenDelta = magnitude;
        } else if (Math.signum(minusProjection) == targetSign && Math.signum(plusProjection) != targetSign) {
            chosenDelta = -magnitude;
        } else if (Math.abs(plusProjection) >= Math.abs(minusProjection)) {
            chosenDelta = Math.copySign(magnitude, plusProjection);
        } else {
            chosenDelta = Math.copySign(magnitude, minusProjection);
        }

        if (Math.abs(chosenDelta) <= 1.0e-6) {
            return;
        }

        shiftAlongRail(chosenDelta);
    }

    public int driveSignTowardPoint(TrainCouplerEnd couplerEnd, Vec3 targetPoint) {
        if (couplerEnd == null || targetPoint == null) {
            return 0;
        }

        Vec3 couplerPosition = getCouplerPosition(couplerEnd);
        Vec3 toTarget = targetPoint.subtract(couplerPosition);
        if (toTarget.lengthSqr() <= 1.0e-9) {
            return 0;
        }

        Vec3 axis = toTarget.normalize();
        double sampleStep = 0.25;
        double plusProjection = projectedShiftAfter(sampleStep, couplerEnd, axis);
        double minusProjection = projectedShiftAfter(-sampleStep, couplerEnd, axis);
        if (Math.abs(plusProjection) <= 1.0e-9 && Math.abs(minusProjection) <= 1.0e-9) {
            return 0;
        }

        return plusProjection >= minusProjection ? 1 : -1;
    }

    private double projectedShiftAfter(double distanceDelta, TrainCouplerEnd couplerEnd, Vec3 axis) {
        CouplerPose shiftedCoupler = sampleCouplerAfterShift(distanceDelta, couplerEnd);
        if (shiftedCoupler == null) {
            return 0.0;
        }

        return shiftedCoupler.position().subtract(getCouplerPosition(couplerEnd)).dot(axis);
    }

    private CouplerPose sampleCouplerAfterShift(double distanceDelta, TrainCouplerEnd couplerEnd) {
        if (level() == null) {
            return null;
        }

        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        if (front == null || rear == null) {
            return null;
        }

        RailAnchor frontAnchor = front.getAnchor();
        RailAnchor rearAnchor = rear.getAnchor();
        if (frontAnchor == null || rearAnchor == null) {
            return null;
        }

        RailCursor frontCursor = new RailCursor(level(), frontAnchor.railSegment(), frontAnchor.distanceAlong(), front.getRailMotionDirection());
        RailCursor rearCursor = new RailCursor(level(), rearAnchor.railSegment(), rearAnchor.distanceAlong(), rear.getRailMotionDirection());
        frontCursor.move(distanceDelta);
        rearCursor.move(distanceDelta);

        Vec3 frontPosition = sampleAnchorPosition(frontCursor.toAnchor());
        Vec3 rearPosition = sampleAnchorPosition(rearCursor.toAnchor());
        if (frontPosition == null || rearPosition == null) {
            return null;
        }

        Vec3 centerPosition = frontPosition.add(rearPosition).scale(0.5);
        Vec3 bodyAxis = frontPosition.subtract(rearPosition);
        if (bodyAxis.lengthSqr() <= 1.0e-9) {
            bodyAxis = getRailDirection();
        }

        return couplerPose(centerPosition, bodyAxis, couplerEnd);
    }

    private Vec3 sampleAnchorPosition(RailAnchor anchor) {
        if (anchor == null) {
            return null;
        }

        RailSegment segment = anchor.railSegment();
        RailTrace trace = RailTrace.build(segment, RailTrace.sampleCount(segment));
        return trace.sampleAtDistance(anchor.distanceAlong()).position();
    }

    private boolean hasBlockedBogies() {
        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        return (front != null && front.isBlocked()) || (rear != null && rear.isBlocked());
    }

    private void recoverBogies() {
        if (level() == null || level().isClientSide || railAnchor == null) {
            return;
        }

        TrainBogieEntity front = findBogie(frontBogieUuid);
        TrainBogieEntity rear = findBogie(rearBogieUuid);
        if (front != null && rear != null) {
            missingBogieRecoveryTicks = 0;
            return;
        }

        discardBogies();
        spawnBogies();
    }

    private CouplerPose couplerPose(Vec3 centerPosition, Vec3 bodyAxis, TrainCouplerEnd couplerEnd) {
        if (centerPosition == null) {
            return new CouplerPose(Vec3.ZERO, new Vec3(0.0, 0.0, 1.0));
        }

        Vec3 axis = bodyAxis;
        if (axis == null || axis.lengthSqr() <= 1.0e-9) {
            axis = new Vec3(0.0, 0.0, 1.0);
        }

        axis = axis.normalize();
        double offset = couplerOffset(couplerEnd);
        Vec3 endAxis = offset >= 0.0 ? axis : axis.scale(-1.0);
        return new CouplerPose(centerPosition.add(axis.scale(offset)), endAxis);
    }

    private double couplerOffset(TrainCouplerEnd couplerEnd) {
        TrainDefinition trainDefinition = getDefinition();
        double definitionOffset = couplerEnd == TrainCouplerEnd.FRONT ? trainDefinition.couplerFrontOffset() : trainDefinition.couplerRearOffset();
        double overrideOffset = couplerEnd == TrainCouplerEnd.FRONT ? couplerFrontOffsetOverride : couplerRearOffsetOverride;
        return Double.isFinite(overrideOffset) ? overrideOffset : definitionOffset;
    }

    public void scheduleSeatSpawn() {
        if (level() != null && isServerSide()) {
            seatsSpawned = false;
            seatSpawnDelay = 8;
        }
    }

    private void tickSeatSpawn() {
        if (seatsSpawned || level() == null || level().isClientSide) {
            return;
        }

        if (seatSpawnDelay > 0) {
            seatSpawnDelay--;
            return;
        }

        spawnSeats();
    }

    private void spawnSeats() {
        TrainDefinition trainDefinition = getDefinition();
        List<TrainSeatDefinition> seats = trainDefinition.seats();
        if (seats.isEmpty()) {
            seatsSpawned = true;
            return;
        }

        if (hasSeatEntities(trainDefinition)) {
            seatsSpawned = true;
            return;
        }

        for (TrainSeatDefinition seat : seats) {
            TrainSeatEntity seatEntity = new TrainSeatEntity(JRMEntities.trainSeat, level());
            seatEntity.setTrain(this);
            seatEntity.setSeatDefinition(seat);
            if (!level().addFreshEntity(seatEntity)) {
                seatEntity.discard();
            }
        }

        seatsSpawned = true;
    }

    private boolean hasSeatEntities(TrainDefinition trainDefinition) {
        double searchRange = seatSearchRange(trainDefinition);
        List<TrainSeatEntity> seats = findNearbySeatEntities(searchRange);
        for (TrainSeatEntity seat : seats) {
            TrainEntity owner = seat.getTrain();
            if (owner != null && owner.getUUID().equals(getUUID())) {
                return true;
            }
        }

        return false;
    }

    private void discardSeats() {
        TrainDefinition trainDefinition = getDefinition();
        double range = seatSearchRange(trainDefinition);
        discardSeats(range);
    }

    private void discardSeats(double bodyLengthRange) {
        double searchRange = Math.max(8.0, bodyLengthRange * 0.75);
        List<TrainSeatEntity> seats = findNearbySeatEntities(searchRange);
        for (TrainSeatEntity seat : seats) {
            TrainEntity owner = seat.getTrain();
            if (owner != null && owner.getUUID().equals(getUUID())) {
                seat.discard();
            }
        }
    }

    private double seatSearchRange(TrainDefinition trainDefinition) {
        return Math.max(8.0, trainDefinition.bodyLength() * 0.75);
    }

    private List<TrainSeatEntity> findNearbySeatEntities(double searchRange) {
        Vec3 trainPosition = position();
        AABB aabb = new AABB(trainPosition.x - searchRange, trainPosition.y - searchRange, trainPosition.z - searchRange, trainPosition.x + searchRange, trainPosition.y + searchRange, trainPosition.z + searchRange);
        return level().getEntitiesOfClass(TrainSeatEntity.class, aabb);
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
        TrainDefinition trainDefinition = getDefinition();
        return Math.max(1, trainDefinition.powerNotches());
    }

    public int getMaxNotchForSounds() {
        return getMaxNotch();
    }

    public int getMaxBrakeNotchForSounds() {
        return getMaxBrakeNotch();
    }

    public int getMaxBrakeNotch() {
        TrainDefinition trainDefinition = getDefinition();
        return Math.max(1, trainDefinition.brakeNotches());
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
        return motorAccelKmhPerSec / 3.6;
    }

    public double getAccelMs2() {
        return lastAccelMs2;
    }

    private record CouplerPose(Vec3 position, Vec3 axis) {}
}
