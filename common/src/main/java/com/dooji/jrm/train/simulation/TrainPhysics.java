package com.dooji.jrm.train.simulation;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainElectricConfig;

import net.minecraft.world.phys.Vec3;

public class TrainPhysics {
    private static final double gravity = 9.80665;
    private static final double defaultAeroDrag = 0.8;
    private static final double airDensity = 1.225;

    public static double computeNetForce(TrainDefinition trainDefinition, double speedMs, double brakePressureKpa, int notch,
            double massKg, double massTons, int reverser, Vec3 railDir,
            double tractionCurrentA, int emergencyNotch, int driveSign, int forwardSign) {
        double tractionForce = computeTractionForce(trainDefinition, notch, speedMs, massKg, massTons, reverser, railDir, tractionCurrentA);
        double brakeForce = computeBrakeForce(trainDefinition, brakePressureKpa, notch, massKg, massTons, emergencyNotch, trainDefinition.brakeForcePerKpaN(), trainDefinition.brakeEfficiency(), trainDefinition.maxBrakeForcePerCarN());

        if (Math.abs(speedMs) > 1.0e-4) {
            brakeForce = Math.copySign(brakeForce, speedMs);
        } else {
            brakeForce = 0.0;
        }

        int speedAxisSign = driveSign * forwardSign;
        double gradeForce = computeGradeForce(massKg, railDir) * speedAxisSign;
        double rollingResistanceForce = computeRollingResistance(trainDefinition, speedMs, massKg, railDir);
        double aerodynamicDragForce = computeAeroDrag(trainDefinition, speedMs);
        return tractionForce - brakeForce - gradeForce - rollingResistanceForce - aerodynamicDragForce;
    }

    public static double updateTractionCurrent(TrainDefinition trainDefinition, int notch, int reverser, double massKg, double currentA, double deltaTimeSeconds) {
        TrainElectricConfig trainElectricConfig = trainDefinition.electric();
        if (trainElectricConfig == null || !trainElectricConfig.isValid()) {
            return 0.0;
        }

        double emptyMassKg = trainDefinition.carMassKg() > 0.0 ? trainDefinition.carMassKg() : massKg;
        double targetA = 0.0;
        if (notch > 0 && reverser != 0) {
            targetA = trainElectricConfig.targetCurrentA(notch, trainDefinition.powerNotches(), emptyMassKg, massKg);
        }

        return trainElectricConfig.rampCurrentA(currentA, targetA, deltaTimeSeconds);
    }

    public static double computeTractionForce(TrainDefinition trainDefinition, int notch, double speedMs, double massKg,
            double massTons, int reverser, Vec3 railDir, double currentA) {
        if (notch <= 0 || reverser == 0) {
            return 0.0;
        }

        double tractionSpeedMs = Math.abs(speedMs);
        double tractionForce;
        TrainElectricConfig trainElectricConfig = trainDefinition.electric();
        if (trainElectricConfig != null && trainElectricConfig.isValid()) {
            double clampedCurrentA = Math.max(0.0, currentA);
            tractionForce = trainElectricConfig.maxForceN(tractionSpeedMs, clampedCurrentA);
        } else {
            double accelKmhPerSec = trainDefinition.accelForNotch(notch, tractionSpeedMs * 3.6);
            if (trainDefinition.accelCurves().isEmpty()) {
                double massScale = TrainEntity.massRef / Math.max(1.0, massTons);
                accelKmhPerSec *= massScale;
            }

            double accelMs2 = accelKmhPerSec / 3.6;
            tractionForce = massKg * accelMs2;
        }

        double maxAdhesionForce = 0.25 * normalForce(massKg, railDir);
        return Math.min(tractionForce, maxAdhesionForce);
    }

    public static double estimateLineCurrent(TrainDefinition trainDefinition, double speedMs, double forceN) {
        double absForceN = Math.abs(forceN);
        if (absForceN <= 0.0) {
            return 0.0;
        }

        TrainElectricConfig trainElectricConfig = trainDefinition.electric();
        if (trainElectricConfig == null || !trainElectricConfig.isValid()) {
            return 0.0;
        }

        double forcePerAmp = trainElectricConfig.forcePerAmpN();
        if (forcePerAmp <= 0.0) {
            return 0.0;
        }

        double transitionSpeedMs = trainElectricConfig.transitionSpeedMs();
        double absSpeedMs = Math.abs(speedMs);
        if (absSpeedMs < transitionSpeedMs) {
            return absForceN / forcePerAmp;
        }
        
        double power = absForceN * absSpeedMs;
        double denominator = trainElectricConfig.lineVoltageV() * trainElectricConfig.efficiency();
        return denominator > 0.0 ? power / denominator : 0.0;
    }

    public static double computeBrakeForce(TrainDefinition trainDefinition, double pressureKpa, int notch, double massKg,
            double massTons, int emergencyNotch, double brakeForcePerKpaN, double brakeEfficiency,
            double maxBrakeForceN) {
        if (brakeForcePerKpaN > 0.0) {
            double force = brakeForcePerKpaN * pressureKpa * Math.max(0.0, brakeEfficiency);
            if (maxBrakeForceN > 0.0) {
                force = Math.min(force, maxBrakeForceN);
            }

            return force;
        }

        TrainPressureConfig pressure = trainDefinition.pressure();
        boolean emergency = notch <= emergencyNotch;
        double maxDecelKmhPerSec = emergency ? trainDefinition.emergencyBrakeDecelKmhPerSec() : trainDefinition.serviceBrakeDecelKmhPerSec();
        double maxPressureKpa = emergency ? pressure.brakeCylinderEmergencyMaxKpa() : pressure.brakeCylinderServiceMaxKpa();
        if (maxPressureKpa <= 0.0) {
            return 0.0;
        }

        if (trainDefinition.accelCurves().isEmpty()) {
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

    public static double computeRollingResistance(TrainDefinition trainDefinition, double speedMs, double massKg, Vec3 railDir) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double rollingResistanceCoefficient = trainDefinition.rollingResistance();
        double rollingResistanceForce = rollingResistanceCoefficient * normalForce(massKg, railDir);
        return Math.copySign(rollingResistanceForce, speedMs);
    }

    public static double computeAeroDrag(TrainDefinition trainDefinition, double speedMs) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double frontalArea = trainDefinition.bodyWidth() * trainDefinition.bodyHeight();
        double aeroDrag = trainDefinition.aeroDrag();
        if (!Double.isFinite(aeroDrag) || aeroDrag <= 0.0) {
            aeroDrag = defaultAeroDrag;
        }

        double dragArea = aeroDrag * frontalArea;
        double aerodynamicDragForce = 0.5 * airDensity * dragArea * speedMs * speedMs;
        return Math.copySign(aerodynamicDragForce, speedMs);
    }

    private static double normalForce(double massKg, Vec3 railDir) {
        double sinTheta = railDir.y;
        double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
        return massKg * gravity * cosTheta;
    }
}
