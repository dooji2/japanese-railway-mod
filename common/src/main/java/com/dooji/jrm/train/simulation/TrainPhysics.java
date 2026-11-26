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
        double brakeForce = computeBrakeForce(def, brakePressureKpa, speedMs, notch, massKg, massTons, emergencyNotch, def.brakeForcePerKpaN(), def.brakeEfficiency(), def.maxBrakeForcePerCarN(), railDir);
        brakeForce += computeMotorBrakeForce(def, notch, speedMs, massKg, emergencyNotch, railDir, brakeForce);

        if (Math.abs(speedMs) > 1.0e-4) {
            brakeForce = Math.copySign(brakeForce, speedMs);
        } else {
            brakeForce = 0.0;
        }

        int speedAxisSign = driveSign * forwardSign;
        double gradeForce = computeGradeForce(massKg, railDir.y * speedAxisSign);
        double rollingResistanceForce = computeRollingResistance(def, speedMs, massKg, railDir);
        double aerodynamicDragForce = computeAeroDrag(def, speedMs, 2);
        return tractionForce - brakeForce - gradeForce - rollingResistanceForce - aerodynamicDragForce;
    }

    public static double updateTractionCurrent(TrainDefinition def, int notch, int reverser, double massKg, double currentA, double deltaTimeSeconds) {
        if (!def.motorized()) {
            return 0.0;
        }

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
        if (!def.motorized() || notch <= 0 || reverser == 0) {
            return 0.0;
        }

        double tractionSpeedMs = Math.abs(speedMs);
        double tractionForce;
        TrainElectricConfig electric = def.electric();
        if (electric != null && electric.isValid()) {
            double clampedCurrentA = Math.max(0.0, currentA);
            if (electric.useAccelCurves() && !def.accelCurves().isEmpty()) {
                double targetA = electric.targetCurrentA(notch, def.powerNotches(), def.carMassKg(), massKg);
                double force = def.carMassKg() * (def.accelForNotch(notch, tractionSpeedMs * 3.6) / 3.6);
                tractionForce = targetA > 0.0 ? force * Math.min(1.0, clampedCurrentA / targetA) : 0.0;
            } else {
                tractionForce = electric.maxForceN(tractionSpeedMs, clampedCurrentA);
            }
        } else {
            double accelKmhPerSec = def.accelForNotch(notch, tractionSpeedMs * 3.6);
            if (def.accelCurves().isEmpty()) {
                double massScale = TrainEntity.massRef / Math.max(1.0, massTons);
                accelKmhPerSec *= massScale;
            }

            double accelMs2 = accelKmhPerSec / 3.6;
            tractionForce = massKg * accelMs2;
        }

        double maxAdhesionForce = def.staticFriction() * normalForce(massKg, railDir);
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
        if ((!electric.useAccelCurves() || def.accelCurves().isEmpty()) && absSpeedMs < transitionSpeedMs) {
            return absForceN / forcePerAmp;
        }
        
        double power = absForceN * absSpeedMs;
        double denominator = electric.lineVoltageV() * electric.efficiency();
        return denominator > 0.0 ? power / denominator : 0.0;
    }

    public static double computeBrakeForce(TrainDefinition def, double pressureKpa, double speedMs, int notch, double massKg,
            double massTons, int emergencyNotch, double brakeForcePerKpaN, double brakeEfficiency,
            double maxBrakeForceN, Vec3 railDir) {
        double force;
        boolean emergency = notch <= emergencyNotch;
        double maxDecelKmhPerSec = emergency ? def.emergencyBrakeDecel(Math.abs(speedMs) * 3.6) : def.serviceBrakeDecelKmhPerSec();
        if (brakeForcePerKpaN > 0.0) {
            force = brakeForcePerKpaN * pressureKpa * Math.max(0.0, brakeEfficiency);
            if (maxBrakeForceN > 0.0) {
                force = Math.min(force, maxBrakeForceN);
            }

            if (emergency && !def.decelCurves().isEmpty()) {
                force = Math.min(force, massKg * (maxDecelKmhPerSec / 3.6));
            }

            return Math.min(force, def.staticFriction() * normalForce(massKg, railDir));
        }

        TrainPressureConfig pressure = def.pressure();
        double maxPressureKpa = emergency ? pressure.brakeCylinderEmergencyMaxKpa() : pressure.brakeCylinderServiceMaxKpa();
        if (maxPressureKpa <= 0.0) {
            return 0.0;
        }

        if (def.accelCurves().isEmpty() && def.decelCurves().isEmpty()) {
            double massScale = TrainEntity.massRef / Math.max(1.0, massTons);
            maxDecelKmhPerSec *= massScale;
        }

        double maxDecelMs2 = maxDecelKmhPerSec / 3.6;
        double kBrake = (massKg * maxDecelMs2) / maxPressureKpa;
        force = kBrake * (emergency && !def.decelCurves().isEmpty() ? Math.min(pressureKpa, maxPressureKpa) : pressureKpa);
        return Math.min(force, def.staticFriction() * normalForce(massKg, railDir));
    }

    public static double computeMotorBrakeForce(TrainDefinition def, int notch, double speedMs, double massKg, int emergencyNotch, Vec3 railDir, double physicalBrakeForce) {
        if (!def.motorized() || def.brakeType() == 2 || notch >= 0 || notch <= emergencyNotch) {
            return 0.0;
        }

        int brakeControlSystem = def.brakeControlSystem();
        double speedKmh = Math.abs(speedMs) * 3.6;
        if (brakeControlSystem == 1 && speedKmh < def.brakeControlSpeedKmh()) {
            return 0.0;
        }

        double ratio = def.brakeRatioForNotch(notch, speedKmh);
        double decelKmhPerSec = 0.5 * (def.maxAccelKmhPerSec() + def.serviceBrakeDecelKmhPerSec());
        double force = massKg * (decelKmhPerSec / 3.6) * ratio;
        if (brakeControlSystem == 2) {
            double requestedForce = massKg * ((def.serviceBrakeDecelKmhPerSec() * ratio) / 3.6);
            force = Math.min(force, Math.max(0.0, requestedForce - physicalBrakeForce));
        }

        double adhesionLeft = Math.max(0.0, def.staticFriction() * normalForce(massKg, railDir) - physicalBrakeForce);
        return Math.min(force, adhesionLeft);
    }

    public static double computeGradeForce(double massKg, double slopeY) {
        return massKg * gravity * slopeY;
    }

    public static double computeRollingResistance(TrainDefinition def, double speedMs, double massKg, Vec3 railDir) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double rollingCoef = def.rollingResistance() + def.rollingResistancePerKmh() * (Math.abs(speedMs) * 3.6);
        double rollingForce = rollingCoef * normalForce(massKg, railDir);
        return Math.copySign(rollingForce, speedMs);
    }

    public static double computeAeroDrag(TrainDefinition def, double speedMs, int exposedEnds) {
        if (Math.abs(speedMs) < 1e-3) {
            return 0.0;
        }

        double frontalArea = def.bodyWidth() * def.bodyHeight();
        double aeroDrag = def.aeroDrag();
        if (!Double.isFinite(aeroDrag) || aeroDrag < 0.0 || (aeroDrag == 0.0 && def.dragAreaPerMeter() < 0.0)) {
            aeroDrag = defaultAeroDrag;
        }

        double dragArea = aeroDrag * frontalArea;
        if (def.dragAreaPerMeter() >= 0.0) {
            dragArea = dragArea * exposedEnds * 0.5 + def.dragAreaPerMeter() * def.carLengthMeters();
        }

        double dragForce = 0.5 * airDensity * dragArea * speedMs * speedMs;
        return Math.copySign(dragForce, speedMs);
    }

    public static double normalForce(double massKg, Vec3 railDir) {
        double sinTheta = railDir.y;
        double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
        return massKg * gravity * cosTheta;
    }
}
