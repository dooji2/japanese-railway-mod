package com.dooji.jrm.train.simulation;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainElectricConfig;

import net.minecraft.world.phys.Vec3;

public class TrainPhysics {
    private static final double gravity = 9.80665;
    private static final double defaultAeroDrag = 0.8;
    private static final double airDensity = 1.225;

    public static double computeNetForce(TrainDefinition def, double speedMs, double brakePressureKpa, int notch,
            double massKg, double massTons, int reverser, Vec3 railDir,
            double tractionCurrentA, int emergencyNotch, int driveSign, int forwardSign) {
        double tractionForce = computeTractionForce(def, notch, speedMs, massKg, massTons, reverser, railDir, tractionCurrentA);
        double brakeForce = computeBrakeForce(def, brakePressureKpa, notch, massKg, massTons, emergencyNotch, def.brakeForcePerKpaN(), def.brakeEfficiency(), def.maxBrakeForcePerCarN());

        if (Math.abs(speedMs) > 1.0e-4) {
            brakeForce = Math.copySign(brakeForce, speedMs);
        } else {
            brakeForce = 0.0;
        }

        int speedAxisSign = driveSign * forwardSign;
        double gradeForce = computeGradeForce(massKg, railDir) * speedAxisSign;
        double rollingResistanceForce = computeRollingResistance(def, speedMs, massKg, railDir);
        double aerodynamicDragForce = computeAeroDrag(def, speedMs);
        return tractionForce - brakeForce - gradeForce - rollingResistanceForce - aerodynamicDragForce;
    }

    public static double updateTractionCurrent(TrainDefinition def, int notch, int reverser, double massKg, double currentA, double deltaTimeSeconds) {
        TrainElectricConfig electric = def.electric();
        if (electric == null || !electric.isValid()) {
            return 0.0;
        }

        double emptyMassKg = def.carMassKg() > 0.0 ? def.carMassKg() : massKg;
        double targetA = 0.0;
        if (notch > 0 && reverser != 0) {
            targetA = electric.targetCurrentA(notch, def.powerNotches(), emptyMassKg, massKg);
        }

        return electric.rampCurrentA(currentA, targetA, deltaTimeSeconds);
    }

    public static double computeTractionForce(TrainDefinition def, int notch, double speedMs, double massKg,
            double massTons, int reverser, Vec3 railDir, double currentA) {
        if (notch <= 0 || reverser == 0) {
            return 0.0;
        }

        double tractionSpeedMs = Math.abs(speedMs);
        double tractionForce;
        TrainElectricConfig electric = def.electric();
        if (electric != null && electric.isValid()) {
            double clampedCurrentA = Math.max(0.0, currentA);
            tractionForce = electric.maxForceN(tractionSpeedMs, clampedCurrentA);
        } else {
            double accelKmhPerSec = def.accelForNotch(notch, tractionSpeedMs * 3.6);
            if (def.accelCurves().isEmpty()) {
                double massScale = TrainEntity.massRef / Math.max(1.0, massTons);
                accelKmhPerSec *= massScale;
            }

            double accelMs2 = accelKmhPerSec / 3.6;
            tractionForce = massKg * accelMs2;
        }

        double maxAdhesionForce = 0.25 * normalForce(massKg, railDir);
        return Math.min(tractionForce, maxAdhesionForce);
    }

    public static double estimateLineCurrent(TrainDefinition def, double speedMs, double forceN) {
        double absForceN = Math.abs(forceN);
        if (absForceN <= 0.0) {
            return 0.0;
        }

        TrainElectricConfig electric = def.electric();
        if (electric == null || !electric.isValid()) {
            return 0.0;
        }

        double forcePerAmp = electric.forcePerAmpN();
        if (forcePerAmp <= 0.0) {
            return 0.0;
        }

        double transitionSpeedMs = electric.transitionSpeedMs();
        double absSpeedMs = Math.abs(speedMs);
        if (absSpeedMs < transitionSpeedMs) {
            return absForceN / forcePerAmp;
        }
        
        double power = absForceN * absSpeedMs;
        double denominator = electric.lineVoltageV() * electric.efficiency();
        return denominator > 0.0 ? power / denominator : 0.0;
    }

    public static double computeBrakeForce(TrainDefinition def, double pressureKpa, int notch, double massKg,
            double massTons, int emergencyNotch, double brakeForcePerKpaN, double brakeEfficiency,
            double maxBrakeForceN) {
        if (brakeForcePerKpaN > 0.0) {
            double force = brakeForcePerKpaN * pressureKpa * Math.max(0.0, brakeEfficiency);
            if (maxBrakeForceN > 0.0) {
                force = Math.min(force, maxBrakeForceN);
            }

            return force;
        }

        TrainPressureConfig pressure = def.pressure();
        boolean emergency = notch <= emergencyNotch;
        double maxDecelKmhPerSec = emergency ? def.emergencyBrakeDecelKmhPerSec() : def.serviceBrakeDecelKmhPerSec();
        double maxPressureKpa = emergency ? pressure.brakeCylinderEmergencyMaxKpa() : pressure.brakeCylinderServiceMaxKpa();
        if (maxPressureKpa <= 0.0) {
            return 0.0;
        }

        if (def.accelCurves().isEmpty()) {
            double massScale = TrainEntity.massRef / Math.max(1.0, massTons);
            maxDecelKmhPerSec *= massScale;
        }

        double maxDecelMs2 = maxDecelKmhPerSec / 3.6;
        double kBrake = (massKg * maxDecelMs2) / maxPressureKpa;
        return kBrake * pressureKpa;
    }

    public static double computeGradeForce(double massKg, Vec3 railDir) {
        return massKg * gravity * railDir.y;
    }

    public static double computeRollingResistance(TrainDefinition def, double speedMs, double massKg, Vec3 railDir) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double rollingCoef = def.rollingResistance();
        double rollingForce = rollingCoef * normalForce(massKg, railDir);
        return Math.copySign(rollingForce, speedMs);
    }

    public static double computeAeroDrag(TrainDefinition def, double speedMs) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double frontalArea = def.bodyWidth() * def.bodyHeight();
        double aeroDrag = def.aeroDrag();
        if (!Double.isFinite(aeroDrag) || aeroDrag <= 0.0) {
            aeroDrag = defaultAeroDrag;
        }

        double dragArea = aeroDrag * frontalArea;
        double dragForce = 0.5 * airDensity * dragArea * speedMs * speedMs;
        return Math.copySign(dragForce, speedMs);
    }

    private static double normalForce(double massKg, Vec3 railDir) {
        double sinTheta = railDir.y;
        double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
        return massKg * gravity * cosTheta;
    }
}
