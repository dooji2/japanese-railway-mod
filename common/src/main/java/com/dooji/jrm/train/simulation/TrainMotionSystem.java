package com.dooji.jrm.train.simulation;

import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainPowerSystem;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class TrainMotionSystem {
    private static final double tickSeconds = 1.0 / 20.0;
    private static final double stopHoldSpeedMs = 0.15;

    public static void updateSpeed(TrainEntity train) {
        int notch = resolveCommandNotch(train);
        TrainPowerSystem.updateSolo(train, notch, tickSeconds);
        TrainBrakeSystem.updateBrakePressures(train, notch);
        double massKg = train.getMass() * 1000.0;
        double speedMs = train.getSpeed() * 20.0;

        TrainDefinition trainDefinition = train.getDefinition();
        double netForce = TrainPhysics.computeNetForce(trainDefinition, speedMs, train.getBrakeCylinderKpa(), notch, massKg, train.getMass(), train.getReverser(), train.getRailDirection(), train.getTractionCurrentA(), train.getEmergencyBrakeNotch(), train.getDriveSign(), train.getForwardSign());
        double tractiveForceAtStop = TrainPhysics.computeTractionForce(trainDefinition, notch, 0.0, massKg, train.getMass(), train.getReverser(), train.getRailDirection(), train.getTractionCurrentA());
        int speedAxisSign = train.getDriveSign() * train.getForwardSign();
        double gradeForce = TrainPhysics.computeGradeForce(massKg, train.getRailDirection()) * speedAxisSign;
        double brakeForceCurrent = TrainPhysics.computeBrakeForce(trainDefinition, train.getBrakeCylinderKpa(), notch, massKg, train.getMass(), train.getEmergencyBrakeNotch(), trainDefinition.brakeForcePerKpaN(), trainDefinition.brakeEfficiency(), trainDefinition.maxBrakeForcePerCarN());

        if (shouldHoldAtZero(train, speedMs, tractiveForceAtStop, gradeForce, brakeForceCurrent, massKg)) {
            train.setSpeed(0.0);
            train.setMotorAccelKmhPerSec(0.0);
        } else {
            double accelerationMs2 = netForce / massKg;
            double nextSpeedMs = speedMs + accelerationMs2 * tickSeconds;
            if (speedMs * nextSpeedMs < 0.0 && shouldHoldAtZero(train, 0.0, tractiveForceAtStop, gradeForce, brakeForceCurrent, massKg)) {
                train.setSpeed(0.0);
                train.setMotorAccelKmhPerSec(0.0);
            } else {
                speedMs = nextSpeedMs;
                double maxSpeedMs = trainDefinition.maxSpeedKmh() / 3.6;
                speedMs = Mth.clamp(speedMs, -maxSpeedMs, maxSpeedMs);
                train.setSpeed(speedMs / 20.0);

                if (notch > 0) {
                    double tractionForce = TrainPhysics.computeTractionForce(trainDefinition, notch, speedMs, massKg, train.getMass(), train.getReverser(), train.getRailDirection(), train.getTractionCurrentA());
                    train.setMotorAccelKmhPerSec((tractionForce / massKg) * 3.6);
                } else {
                    train.setMotorAccelKmhPerSec(0.0);
                }
            }
        }

        double lineSpeedMs = train.getSpeed() * 20.0;
        double tractiveForceForLine = TrainPhysics.computeTractionForce(trainDefinition, notch, lineSpeedMs, massKg, train.getMass(), train.getReverser(), train.getRailDirection(), train.getTractionCurrentA());
        train.setLineCurrentA(TrainPhysics.estimateLineCurrent(trainDefinition, lineSpeedMs, tractiveForceForLine));
        syncMotionData(train);
    }

    public static void updateSpeedWithConsist(TrainEntity train, TrainConsist consist) {
        int notch = resolveCommandNotch(train);
        consist.updatePhysics(train, notch, tickSeconds);
        double totalMassKg = Math.max(1.0, consist.totalMassKg());
        double motorAccelKmhPerSec = notch > 0 && train.getReverser() != 0 ? (consist.lastTractiveForceN() / totalMassKg) * 3.6 : 0.0;
        train.setMotorAccelKmhPerSec(motorAccelKmhPerSec);

        train.setLineCurrentA(consist.totalLineCurrentA());
        syncMotionData(train);
    }

    private static int resolveCommandNotch(TrainEntity train) {
        int notch = train.getThrottleNotch();
        if (train.isAtsEmergencyActiveFlag() && notch > train.getEmergencyBrakeNotch()) {
            return train.getEmergencyBrakeNotch();
        }

        if (train.isAtsServiceBrakeActiveFlag()) {
            return Math.min(notch, -train.getMaxBrakeNotch());
        }

        return notch;
    }

    private static void syncMotionData(TrainEntity train) {
        train.data().set(TrainEntityDataKeys.dataSpeed, (float) train.getSpeed());
        train.data().set(TrainEntityDataKeys.dataBrakeCylinder, (float) train.getBrakeCylinderKpa());
        train.data().set(TrainEntityDataKeys.dataCompressorActive, train.isCompressorActive());
    }

    private static boolean shouldHoldAtZero(TrainEntity train, double speedMs, double tractiveForceN, double gradeForceN, double brakeForceN, double massKg) {
        if (Math.abs(speedMs) >= stopHoldSpeedMs) {
            return false;
        }
        
        Vec3 railDir = train.getRailDirection();
        double sinTheta = railDir.y;
        double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
        double normalForce = massKg * 9.80665 * cosTheta;
        double maxAdhesionForce = 0.30 * normalForce;
        double maxHoldForce = Math.min(Math.max(0.0, brakeForceN), maxAdhesionForce);
        double unbalancedAtStop = tractiveForceN - gradeForceN;
        return Math.abs(unbalancedAtStop) <= maxHoldForce;
    }
}
