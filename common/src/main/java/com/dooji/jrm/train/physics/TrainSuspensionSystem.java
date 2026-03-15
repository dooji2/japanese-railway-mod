package com.dooji.jrm.train.physics;

import com.dooji.jrm.train.TrainSuspensionConfig;
import net.minecraft.util.Mth;

public class TrainSuspensionSystem {
    private final TrainSuspensionState roll = new TrainSuspensionState();
    private final TrainSuspensionState pitch = new TrainSuspensionState();
    private final TrainSuspensionState heave = new TrainSuspensionState();
    private final TrainSuspensionState sway = new TrainSuspensionState();
    private final TrainSuspensionState huntYaw = new TrainSuspensionState();

    private static final double omegaRoll = 2.0 * Math.PI * 0.80;
    private static final double zetaRoll = 0.78;

    private static final double omegaPitch = 2.0 * Math.PI * 1.00;
    private static final double zetaPitch = 0.82;

    private static final double omegaHeave = 2.0 * Math.PI * 1.15;
    private static final double zetaHeave = 0.85;

    private static final double omegaSway = 2.0 * Math.PI * 0.90;
    private static final double zetaSway = 0.80;

    private static final double omegaHuntLow = 2.0 * Math.PI * 1.60;
    private static final double omegaHuntHigh = 2.0 * Math.PI * 2.20;
    private static final double zetaHuntLow = 0.90;
    private static final double zetaHuntHigh = 0.45;

    private static final double rollGain = 0.0075;
    private static final double pitchGain = 0.0048;
    private static final double swayGain = 0.0030;
    private static final double heaveRoughnessGain = 0.018;
    private static final double heaveLoadGain = 0.0035;
    private static final double huntGeometryGain = 0.010;
    private static final double huntLateralRateGain = 0.004;

    private static final double rollComfortLimit = 2.0 * Mth.DEG_TO_RAD;
    private static final double rollHardLimit = 3.5 * Mth.DEG_TO_RAD;
    private static final double pitchHardLimit = 1.8 * Mth.DEG_TO_RAD;
    private static final double huntHardLimit = 1.2 * Mth.DEG_TO_RAD;
    private static final double swayHardLimitMeters = 0.05;
    private static final double heaveHardLimitMeters = 0.04;

    private static final double maxRollRate = 2.2 * Mth.DEG_TO_RAD;
    private static final double maxPitchRate = 2.0 * Mth.DEG_TO_RAD;
    private static final double maxSwayRate = 0.60;
    private static final double maxHeaveRate = 0.45;

    private double filteredLongAccel = 0.0;
    private double filteredLatAccel = 0.0;
    private double filteredGeometryExcitation = 0.0;
    private double filteredLateralAccelRate = 0.0;
    private double lastTargetRollSoft = 0.0;
    private double lastTargetPitch = 0.0;
    private double lastTargetSway = 0.0;
    private double lastTargetHeave = 0.0;

    public void tick(double speedKmh, double longAccel, double lateralAccel, double geometryExcitation, double lateralAccelRate, double deltaTimeSeconds) {
        tick(speedKmh, longAccel, lateralAccel, geometryExcitation, lateralAccelRate, deltaTimeSeconds, TrainSuspensionConfig.defaults());
    }

    public void tick(double speedKmh, double longAccel, double lateralAccel, double geometryExcitation, double lateralAccelRate, double deltaTimeSeconds, TrainSuspensionConfig suspensionConfig) {
        TrainSuspensionConfig resolvedConfig = suspensionConfig != null ? suspensionConfig : TrainSuspensionConfig.defaults();
        double motionScale = resolvedConfig.motionScale();
        double dampingScale = resolvedConfig.dampingScale();
        double rollResponse = resolvedConfig.rollResponse();
        double pitchResponse = resolvedConfig.pitchResponse();
        double swayResponse = resolvedConfig.swayResponse();
        double heaveResponse = resolvedConfig.heaveResponse();
        double huntingStartKmh = resolvedConfig.huntingStartKmh();
        double huntingFullKmh = resolvedConfig.huntingFullKmh();
        double huntingStrength = resolvedConfig.huntingStrength();
        double comfortSoftLimitScale = resolvedConfig.comfortSoftLimitScale();
        double responsiveness = resolvedConfig.responsiveness();

        double inputFilterScale = 0.55 + 0.45 * responsiveness;
        double rateScale = 0.55 + 0.45 * responsiveness;

        double rollZeta = Mth.clamp(zetaRoll * dampingScale, 0.10, 4.0);
        double pitchZeta = Mth.clamp(zetaPitch * dampingScale, 0.10, 4.0);
        double swayZeta = Mth.clamp(zetaSway * dampingScale, 0.10, 4.0);
        double heaveZeta = Mth.clamp(zetaHeave * dampingScale, 0.10, 4.0);
        double huntZetaMin = Mth.clamp(zetaHuntLow * dampingScale, 0.10, 4.0);
        double huntZetaMax = Mth.clamp(zetaHuntHigh * dampingScale, 0.10, 4.0);

        double rollComfort = rollComfortLimit * comfortSoftLimitScale;
        double pitchSoftLimit = pitchHardLimit * 0.80 * comfortSoftLimitScale;
        double swaySoftLimit = swayHardLimitMeters * 0.80 * comfortSoftLimitScale;
        double heaveSoftLimit = heaveHardLimitMeters * 0.80 * comfortSoftLimitScale;

        double rollRate = maxRollRate * rateScale;
        double pitchRate = maxPitchRate * rateScale;
        double swayRate = maxSwayRate * rateScale;
        double heaveRate = maxHeaveRate * rateScale;

        double absSpeedKmh = Math.abs(speedKmh);
        filteredLongAccel = Mth.lerp(0.10 * inputFilterScale, filteredLongAccel, longAccel);
        filteredLatAccel = Mth.lerp(0.10 * inputFilterScale, filteredLatAccel, lateralAccel);
        double excitationFilterAlpha = Mth.lerp((float) speedBlend(absSpeedKmh, 40.0, 120.0), 0.14f, 0.06f) * inputFilterScale;
        filteredGeometryExcitation = Mth.lerp(excitationFilterAlpha, filteredGeometryExcitation, geometryExcitation);
        filteredLateralAccelRate = Mth.lerp(excitationFilterAlpha, filteredLateralAccelRate, lateralAccelRate);
        double boundedGeometryExcitation = softLimit(filteredGeometryExcitation, 0.22);
        double boundedLateralAccelRate = softLimit(filteredLateralAccelRate, 3.0);

        double movingBlend = speedBlend(absSpeedKmh, 2.0, 12.0);
        double rollSpeedFactor = Mth.clamp((absSpeedKmh - 15.0) / 25.0, 0.0, 1.0);
        double targetRollRaw = rollGain * motionScale * rollResponse * filteredLatAccel * rollSpeedFactor;
        double targetRollSoft = softLimit(targetRollRaw, rollComfort);

        targetRollSoft = approach(lastTargetRollSoft, targetRollSoft, rollRate * deltaTimeSeconds);
        lastTargetRollSoft = targetRollSoft;

        roll.tick(targetRollSoft, omegaRoll, rollZeta, deltaTimeSeconds);
        clampState(roll, rollHardLimit);

        double targetPitch = softLimit(-filteredLongAccel * pitchGain * motionScale * pitchResponse * movingBlend, pitchSoftLimit);
        targetPitch = approach(lastTargetPitch, targetPitch, pitchRate * deltaTimeSeconds);
        lastTargetPitch = targetPitch;
        pitch.tick(targetPitch, omegaPitch, pitchZeta, deltaTimeSeconds);
        clampState(pitch, pitchHardLimit);

        double targetSway = (filteredLatAccel * swayGain * motionScale * swayResponse + boundedGeometryExcitation * 0.010 * motionScale * swayResponse) * movingBlend;
        targetSway = softLimit(targetSway, swaySoftLimit);
        targetSway = approach(lastTargetSway, targetSway, swayRate * deltaTimeSeconds);
        lastTargetSway = targetSway;
        sway.tick(targetSway, omegaSway, swayZeta, deltaTimeSeconds);
        clampState(sway, swayHardLimitMeters);

        double roughnessBlend = speedBlend(absSpeedKmh, 5.0, 80.0);
        double targetHeave = -Math.abs(filteredLongAccel) * heaveLoadGain * motionScale * heaveResponse + boundedGeometryExcitation * heaveRoughnessGain * roughnessBlend * motionScale * heaveResponse;
        targetHeave = softLimit(targetHeave, heaveSoftLimit);
        targetHeave = approach(lastTargetHeave, targetHeave, heaveRate * deltaTimeSeconds);
        lastTargetHeave = targetHeave;
        heave.tick(targetHeave, omegaHeave, heaveZeta, deltaTimeSeconds);
        clampState(heave, heaveHardLimitMeters);

        double huntBlend = speedBlend(absSpeedKmh, huntingStartKmh, huntingFullKmh);
        double huntInput = (boundedGeometryExcitation * huntGeometryGain + boundedLateralAccelRate * huntLateralRateGain) * motionScale * huntingStrength;
        double huntTarget = huntInput * huntBlend;
        double huntOmega = Mth.lerp((float) huntBlend, (float) omegaHuntLow, (float) omegaHuntHigh);
        double huntZeta = Mth.lerp((float) huntBlend, (float) huntZetaMin, (float) huntZetaMax);
        huntYaw.tick(huntTarget, huntOmega, huntZeta, deltaTimeSeconds);
        clampState(huntYaw, huntHardLimit);

        if (absSpeedKmh < 1.0 && Math.abs(filteredLongAccel) < 0.08 && Math.abs(filteredLatAccel) < 0.08) {
            filteredLongAccel = Mth.lerp(0.25, filteredLongAccel, 0.0);
            filteredLatAccel = Mth.lerp(0.25, filteredLatAccel, 0.0);
            filteredGeometryExcitation = Mth.lerp(0.25, filteredGeometryExcitation, 0.0);
            filteredLateralAccelRate = Mth.lerp(0.25, filteredLateralAccelRate, 0.0);
        }
    }

    public void reset() {
        roll.reset();
        pitch.reset();
        heave.reset();
        sway.reset();
        huntYaw.reset();
        filteredLongAccel = 0.0;
        filteredLatAccel = 0.0;
        filteredGeometryExcitation = 0.0;
        filteredLateralAccelRate = 0.0;
        lastTargetRollSoft = 0.0;
        lastTargetPitch = 0.0;
        lastTargetSway = 0.0;
        lastTargetHeave = 0.0;
    }

    private static double speedBlend(double speedKmh, double speedStart, double speedEnd) {
        double range = Math.max(1.0e-6, speedEnd - speedStart);
        double value = Mth.clamp((speedKmh - speedStart) / range, 0.0, 1.0);
        return value * value * (3.0 - 2.0 * value);
    }

    private static double softLimit(double value, double limit) {
        if (limit <= 0.0) {
            return 0.0;
        }
        
        return limit * Math.tanh(value / limit);
    }

    private static double approach(double currentValue, double targetValue, double maxDelta) {
        if (targetValue > currentValue) {
            return Math.min(targetValue, currentValue + maxDelta);
        }

        return Math.max(targetValue, currentValue - maxDelta);
    }

    private static void clampState(TrainSuspensionState state, double limit) {
        state.setDisplacement(Mth.clamp(state.displacement(), -limit, limit));
        if (Math.signum(state.velocity()) == Math.signum(state.displacement()) && Math.abs(state.displacement()) >= limit) {
            state.setVelocity(0.0);
        }
    }

    public double getRollDisplacement() {
        return roll.displacement();
    }

    public double getPitchDisplacement() {
        return pitch.displacement();
    }

    public double getHeaveDisplacement() {
        return heave.displacement();
    }

    public double getSwayDisplacement() {
        return sway.displacement();
    }

    public double getHuntYawDisplacement() {
        return huntYaw.displacement();
    }
}
