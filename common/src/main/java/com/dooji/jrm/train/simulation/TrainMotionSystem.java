package com.dooji.jrm.train.simulation;

import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainPowerSystem;
import com.dooji.jrm.entity.TrainAtsState;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class TrainMotionSystem {
    private static final double tickSeconds = 1.0 / 20.0;
    private static final double stopHoldSpeedMs = 0.15;

    public static void updateSpeed(TrainEntity train) {
        ServerTrainScriptRegistry.tickScripts(train, tickSeconds);
        if (ServerTrainScriptRegistry.tickSimulation(train, tickSeconds)) {
            syncMotionData(train);
            return;
        }

        TrainControlState control = train.control();
        TrainBrakeState brakes = train.brakes();
        int notch = resolveCommandNotch(train);
        TrainPowerSystem.updateSolo(train, notch, tickSeconds);
        TrainBrakeSystem.updateBrakePressures(train, notch);
        double massKg = brakes.getMass() * 1000.0;
        double speedMs = train.getSpeed() * 20.0;

        TrainDefinition def = train.getDefinition();
        if (!def.decelCurves().isEmpty() && brakes.getBrakeCylinderMode() == BrakeMode.EMERGENCY) {
            notch = train.getEmergencyBrakeNotch();
        }

        double netForce = TrainPhysics.computeNetForce(def, speedMs, brakes.getBrakeCylinderKpa(), notch, massKg, brakes.getMass(), control.getReverser(), train.getRailDirection(), control.getTractionCurrentA(), train.getEmergencyBrakeNotch(), control.getDriveSign(), control.getForwardSign());

        double tractiveForceAtStop = TrainPhysics.computeTractionForce(def, notch, 0.0, massKg, brakes.getMass(), control.getReverser(), train.getRailDirection(), control.getTractionCurrentA());
        int speedAxisSign = control.getDriveSign() * control.getForwardSign();
        double gradeForce = TrainPhysics.computeGradeForce(massKg, train.getRailDirection().y * speedAxisSign);
        double brakeForceCurrent = TrainPhysics.computeBrakeForce(
                def, brakes.getBrakeCylinderKpa(), speedMs, notch, massKg,
                brakes.getMass(), train.getEmergencyBrakeNotch(), def.brakeForcePerKpaN(), def.brakeEfficiency(),
                def.maxBrakeForcePerCarN(), train.getRailDirection()
        );

        brakeForceCurrent += TrainPhysics.computeMotorBrakeForce(def, notch, speedMs, massKg, train.getEmergencyBrakeNotch(), train.getRailDirection(), brakeForceCurrent);

        if (shouldHoldAtZero(train, speedMs, tractiveForceAtStop, gradeForce, brakeForceCurrent, massKg)) {
            train.setSpeed(0.0);
            control.setMotorAccelKmhPerSec(0.0);
        } else {
            double accelerationMs2 = netForce / massKg;
            double nextSpeedMs = speedMs + accelerationMs2 * tickSeconds;
            if (speedMs * nextSpeedMs < 0.0 && shouldHoldAtZero(train, 0.0, tractiveForceAtStop, gradeForce, brakeForceCurrent, massKg)) {
                train.setSpeed(0.0);
                control.setMotorAccelKmhPerSec(0.0);
            } else {
                speedMs = nextSpeedMs;
                double maxSpeedMs = def.maxSpeedKmh() / 3.6;
                speedMs = Mth.clamp(speedMs, -maxSpeedMs, maxSpeedMs);
                train.setSpeed(speedMs / 20.0);

                if (notch > 0) {
                    double tractionForce = TrainPhysics.computeTractionForce(def, notch, speedMs, massKg, brakes.getMass(), control.getReverser(), train.getRailDirection(), control.getTractionCurrentA());
                    control.setMotorAccelKmhPerSec((tractionForce / massKg) * 3.6);
                } else {
                    control.setMotorAccelKmhPerSec(0.0);
                }
            }
        }

        double lineSpeedMs = train.getSpeed() * 20.0;
        double tractiveForceForLine = TrainPhysics.computeTractionForce(def, notch, lineSpeedMs, massKg, brakes.getMass(), control.getReverser(), train.getRailDirection(), control.getTractionCurrentA());
        control.setLineCurrentA(TrainPhysics.estimateLineCurrent(def, lineSpeedMs, tractiveForceForLine));
        syncMotionData(train);
    }

    public static void updateSpeedWithConsist(TrainEntity train, TrainConsist consist) {
        TrainControlState control = train.control();
        int notch = resolveCommandNotch(train);
        if (consist.updatePhysics(train, notch, tickSeconds)) {
            syncMotionData(train);
            return;
        }

        double totalMassKg = Math.max(1.0, consist.totalMassKg());
        double motorAccelKmhPerSec = notch > 0 && control.getReverser() != 0 ? (consist.lastTractiveForceN() / totalMassKg) * 3.6 : 0.0;
        control.setMotorAccelKmhPerSec(motorAccelKmhPerSec);

        control.setLineCurrentA(consist.totalLineCurrentA());
        syncMotionData(train);
    }

    private static int resolveCommandNotch(TrainEntity train) {
        TrainControlState control = train.control();
        TrainAtsState ats = train.ats();
        int notch = control.getThrottleNotch();
        if (train.safety().isEmergencyBrakeActive() && notch > train.getEmergencyBrakeNotch()) {
            return train.getEmergencyBrakeNotch();
        }

        if (ats.isAtsServiceBrakeActiveFlag()) {
            return Math.min(notch, -train.getMaxBrakeNotch());
        }

        return notch;
    }

    private static void syncMotionData(TrainEntity train) {
        TrainBrakeState brakes = train.brakes();
        train.data().set(TrainEntityDataKeys.dataSpeed, (float) train.getSpeed());
        train.data().set(TrainEntityDataKeys.dataBrakeCylinder, (float) brakes.getBrakeCylinderKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) brakes.getBrakePipeKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) brakes.getBrakePipeRefKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) brakes.getBrakePipeDropRateKpaPerSec());
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) brakes.getMainReservoirKpa());
        train.data().set(TrainEntityDataKeys.dataCompressorActive, brakes.isCompressorActive());
    }

    private static boolean shouldHoldAtZero(TrainEntity train, double speedMs, double tractiveForceN, double gradeForceN, double brakeForceN, double massKg) {
        if (Math.abs(speedMs) >= stopHoldSpeedMs) {
            return false;
        }
        
        Vec3 railDir = train.getRailDirection();
        double maxAdhesionForce = train.getDefinition().staticFriction() * TrainPhysics.normalForce(massKg, railDir);
        double maxHoldForce = Math.min(Math.max(0.0, brakeForceN), maxAdhesionForce);
        double unbalancedAtStop = tractiveForceN - gradeForceN;
        return Math.abs(unbalancedAtStop) <= maxHoldForce;
    }
}
