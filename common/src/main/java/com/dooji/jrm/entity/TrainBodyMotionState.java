package com.dooji.jrm.entity;

import com.dooji.jrm.train.physics.TrainSuspensionSystem;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class TrainBodyMotionState {
    private final TrainEntity train;
    private final TrainSuspensionSystem suspension = new TrainSuspensionSystem();

    private double lastAccelMs2;
    private double currentJerkMs3;
    private double lastTravelSpeedMs;
    private double lastLateralAccelMs2;
    private double lastCurvaturePerMeter;
    private double lastSlopeRadians;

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
    private float latAccelPrev;
    private float latAccelNow;
    private float longJerkPrev;
    private float longJerkNow;
    private Float scriptBodyRoll;
    private Float scriptBodyPitch;
    private Float scriptBodyHeave;
    private Float scriptBodySway;
    private Float scriptBodyHuntYaw;

    TrainBodyMotionState(TrainEntity train) {
        this.train = train;
    }

    void reset() {
        lastAccelMs2 = 0.0;
        currentJerkMs3 = 0.0;
        lastTravelSpeedMs = 0.0;
        lastLateralAccelMs2 = 0.0;
        lastCurvaturePerMeter = 0.0;
        lastSlopeRadians = 0.0;
        clearScriptBodyMotionOverride();
        suspension.reset();
        syncToData(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    void capturePreviousClientState() {
        bodyRollPrev = bodyRollNow;
        bodyPitchPrev = bodyPitchNow;
        bodyHeavePrev = bodyHeaveNow;
        bodySwayPrev = bodySwayNow;
        bodyHuntYawPrev = bodyHuntYawNow;
        longAccelPrev = longAccelNow;
        latAccelPrev = latAccelNow;
        longJerkPrev = longJerkNow;
    }

    void pullClientStateFromData() {
        bodyRollNow = train.getEntityData().get(TrainEntityDataKeys.dataBodyRoll);
        bodyPitchNow = train.getEntityData().get(TrainEntityDataKeys.dataBodyPitch);
        bodyHeaveNow = train.getEntityData().get(TrainEntityDataKeys.dataBodyHeave);
        bodySwayNow = train.getEntityData().get(TrainEntityDataKeys.dataBodySway);
        bodyHuntYawNow = train.getEntityData().get(TrainEntityDataKeys.dataBodyHuntYaw);
        longAccelNow = train.getEntityData().get(TrainEntityDataKeys.dataLongAccel);
        latAccelNow = train.getEntityData().get(TrainEntityDataKeys.dataLatAccel);
        longJerkNow = train.getEntityData().get(TrainEntityDataKeys.dataLongJerk);
    }

    void updateSuspension(TrainBogieEntity front, TrainBogieEntity rear) {
        double deltaTimeSeconds = 0.05;
        Vec3 bodyForward = front.position().subtract(rear.position());
        if (bodyForward.lengthSqr() <= 1.0e-9) {
            return;
        }

        bodyForward = bodyForward.normalize();
        if (train.isInvertedInConsist()) {
            bodyForward = bodyForward.scale(-1.0);
        }

        Vec3 travelTangent = front.getTangent().add(rear.getTangent());
        if (travelTangent.lengthSqr() <= 1.0e-9) {
            travelTangent = front.getTangent();
        }

        travelTangent = travelTangent.normalize();
        int directionSign = bodyForward.dot(travelTangent) >= 0.0 ? 1 : -1;

        double speedMetersPerSecond = train.getSpeed() * 20.0;
        double speedKmh = train.getSpeed() * 72.0;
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
        double railRoll = (front.getRailRoll(1.0f) + rear.getRailRoll(1.0f)) * 0.5;
        double lateralAccel = speedMetersPerSecond * speedMetersPerSecond * curvature * Math.cos(railRoll) - 9.80665 * Math.sin(railRoll);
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

        suspension.tick(speedKmh, accelMetersPerSecondSquared, lateralAccel, geometryExcitation, lateralAccelRate, deltaTimeSeconds, train.getDefinition().suspension());

        if (train.level() != null && !train.level().isClientSide) {
            float roll = scriptBodyRoll != null ? scriptBodyRoll : (float) suspension.getRollDisplacement();
            float pitch = scriptBodyPitch != null ? scriptBodyPitch : (float) suspension.getPitchDisplacement();
            float heave = scriptBodyHeave != null ? scriptBodyHeave : (float) suspension.getHeaveDisplacement();
            float sway = scriptBodySway != null ? scriptBodySway : (float) suspension.getSwayDisplacement();
            float huntYaw = scriptBodyHuntYaw != null ? scriptBodyHuntYaw : (float) suspension.getHuntYawDisplacement();
            syncToData(
                    roll,
                    pitch,
                    heave,
                    sway,
                    huntYaw,
                    (float) accelMetersPerSecondSquared,
                    (float) lateralAccel,
                    (float) currentJerkMs3
            );
        }
    }

    float bodyRoll(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataBodyRoll);
        }

        return Mth.lerp(partialTicks, bodyRollPrev, bodyRollNow);
    }

    float bodyPitch(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataBodyPitch);
        }

        return Mth.lerp(partialTicks, bodyPitchPrev, bodyPitchNow);
    }

    float bodyHeave(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataBodyHeave);
        }

        return Mth.lerp(partialTicks, bodyHeavePrev, bodyHeaveNow);
    }

    float bodySway(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataBodySway);
        }

        return Mth.lerp(partialTicks, bodySwayPrev, bodySwayNow);
    }

    float bodyHuntYaw(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataBodyHuntYaw);
        }

        return Mth.lerp(partialTicks, bodyHuntYawPrev, bodyHuntYawNow);
    }

    float longAccel(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataLongAccel);
        }

        return Mth.lerp(partialTicks, longAccelPrev, longAccelNow);
    }

    float longJerk(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataLongJerk);
        }

        return Mth.lerp(partialTicks, longJerkPrev, longJerkNow);
    }

    float latAccel(float partialTicks) {
        if (train.level() == null || !train.level().isClientSide) {
            return train.getEntityData().get(TrainEntityDataKeys.dataLatAccel);
        }

        return Mth.lerp(partialTicks, latAccelPrev, latAccelNow);
    }

    double accelMs2() {
        return lastAccelMs2;
    }

    void setScriptBodyMotion(Float roll, Float pitch, Float heave, Float sway, Float huntYaw) {
        scriptBodyRoll = roll;
        scriptBodyPitch = pitch;
        scriptBodyHeave = heave;
        scriptBodySway = sway;
        scriptBodyHuntYaw = huntYaw;
    }

    void clearScriptBodyMotionOverride() {
        scriptBodyRoll = null;
        scriptBodyPitch = null;
        scriptBodyHeave = null;
        scriptBodySway = null;
        scriptBodyHuntYaw = null;
    }

    private void syncToData(float roll, float pitch, float heave, float sway, float huntYaw, float longAccel, float latAccel, float longJerk) {
        train.getEntityData().set(TrainEntityDataKeys.dataBodyRoll, roll);
        train.getEntityData().set(TrainEntityDataKeys.dataBodyPitch, pitch);
        train.getEntityData().set(TrainEntityDataKeys.dataBodyHeave, heave);
        train.getEntityData().set(TrainEntityDataKeys.dataBodySway, sway);
        train.getEntityData().set(TrainEntityDataKeys.dataBodyHuntYaw, huntYaw);
        train.getEntityData().set(TrainEntityDataKeys.dataLongAccel, longAccel);
        train.getEntityData().set(TrainEntityDataKeys.dataLatAccel, latAccel);
        train.getEntityData().set(TrainEntityDataKeys.dataLongJerk, longJerk);
    }
}
