package com.dooji.jrm.train.simulation;

import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;

public class TrainBrakeSystem {
    private static final double tickSeconds = 1.0 / 20.0;

    public static void updateBrakePressures(TrainEntity train, int notch) {
        TrainDefinition def = train.getDefinition();
        TrainPressureConfig pressure = def.pressure();
        TrainBrakeState brakes = train.brakes();
        TrainControlState control = train.control();

        ensureBrakePipe(train, def);
        ensureBrakeReservoirs(train, def);
        BrakePipeModel brakePipe = brakes.getBrakePipe();
        PneumaticReservoir brakeCylinderReservoir = brakes.getBrakeCylinderReservoir();
        PneumaticReservoir mainReservoir = brakes.getMainReservoirReservoir();

        double pipeNormalKpa = Math.max(1.0, pressure.brakePipeNormalKpa());
        boolean emergencyHandle = notch <= train.getEmergencyBrakeNotch();
        double targetPipeKpa = pipeNormalKpa;
        if (emergencyHandle) {
            targetPipeKpa = 0.0;
        } else if (def.brakeType() == 2 && notch < 0) {
            int maxBrake = Math.max(1, train.getMaxBrakeNotch());
            double ratio = Math.min(1.0, Math.abs(notch) / (double) maxBrake);
            double fullServicePipeKpa = Math.max(0.0, def.emergencyBpAbsoluteKpa() + 25.0);
            double servicePipeDropKpa = Math.max(1.0, pipeNormalKpa - fullServicePipeKpa);
            targetPipeKpa = pipeNormalKpa - servicePipeDropKpa * ratio;
        }

        if (brakePipe != null) {
            if (def.brakeType() == 2 && !emergencyHandle) {
                double headKpa = brakePipe.headKpa();
                double pipeRateKpaPerSec = targetPipeKpa < headKpa ? 45.0 : 60.0;
                double maxDeltaKpa = pipeRateKpaPerSec * tickSeconds;
                double deltaKpa = Math.max(-maxDeltaKpa, Math.min(maxDeltaKpa, targetPipeKpa - headKpa));
                targetPipeKpa = headKpa + deltaKpa;
            }

            brakePipe.step(tickSeconds, targetPipeKpa);
        }

        double localPipeKpa = brakePipe != null ? brakePipe.localKpa(def.bodyLength() * 0.5) : pipeNormalKpa;
        if (!Double.isFinite(localPipeKpa) || !Double.isFinite(pipeNormalKpa)) {
            double resetPipeKpa = Math.max(0.0, targetPipeKpa);
            if (brakePipe != null) {
                brakePipe.reset(resetPipeKpa);
            }

            localPipeKpa = resetPipeKpa;
            brakes.setLastBrakePipeKpa(resetPipeKpa);
        }

        brakes.setBrakePipeRefKpa(pipeNormalKpa);
        brakes.setBrakePipeKpa(localPipeKpa);
        if (Double.isNaN(brakes.getLastBrakePipeKpa())) {
            brakes.setLastBrakePipeKpa(localPipeKpa);
        }

        brakes.setBrakePipeDropRateKpaPerSec((brakes.getLastBrakePipeKpa() - localPipeKpa) / tickSeconds);
        brakes.setLastBrakePipeKpa(localPipeKpa);
        double serviceMax = pressure.brakeCylinderServiceMaxKpa();
        double emergencyMax = pressure.brakeCylinderEmergencyMaxKpa();
        boolean emergencyCommand = emergencyHandle || localPipeKpa <= def.emergencyBpAbsoluteKpa() || brakes.getBrakePipeDropRateKpaPerSec() >= def.emergencyBpDropRateKpaPerS();
        double speedKmh = Math.abs(train.getSpeed() * 72.0);
        boolean motorBrakeControl = def.motorized() && def.brakeType() != 2 && notch < 0 && !emergencyHandle;
        boolean motorBrakeCutsAir = motorBrakeControl && def.brakeControlSystem() == 1 && speedKmh >= def.brakeControlSpeedKmh();
        double targetBcKpa = 0.0;

        if (emergencyCommand) {
            targetBcKpa = emergencyMax;
        } else if (def.brakeType() == 2) {
            double fullServicePipeKpa = Math.max(0.0, def.emergencyBpAbsoluteKpa() + 25.0);
            double servicePipeDropKpa = Math.max(1.0, pipeNormalKpa - fullServicePipeKpa);
            double ratio = Math.min(1.0, Math.max(0.0, (pipeNormalKpa - localPipeKpa) / servicePipeDropKpa));
            targetBcKpa = serviceMax * ratio;
        } else if (notch < 0 && !motorBrakeCutsAir) {
            int maxBrake = Math.max(1, train.getMaxBrakeNotch());
            double ratio = Math.min(1.0, Math.abs(notch) / (double) maxBrake);
            if (motorBrakeControl && def.brakeControlSystem() == 2 && speedKmh >= def.brakeControlSpeedKmh()) {
                double dynamicDecel = 0.5 * (def.maxAccelKmhPerSec() + def.serviceBrakeDecelKmhPerSec());
                ratio *= Math.max(0.0, def.serviceBrakeDecelKmhPerSec() - dynamicDecel) / Math.max(1.0e-6, def.serviceBrakeDecelKmhPerSec());
            }

            targetBcKpa = serviceMax * ratio;
        }

        double currentKpa = brakeCylinderReservoir.gaugeKpa();
        if (emergencyCommand) {
            brakes.setBrakeCylinderMode(BrakeMode.EMERGENCY);
        } else if (Math.abs(currentKpa - targetBcKpa) <= def.lapDeadbandKpa()) {
            brakes.setBrakeCylinderMode(BrakeMode.LAP);
        } else if (currentKpa < targetBcKpa) {
            brakes.setBrakeCylinderMode(BrakeMode.APPLY);
        } else {
            brakes.setBrakeCylinderMode(BrakeMode.RELEASE);
        }

        if (brakes.getBrakeCylinderMode() == BrakeMode.APPLY || brakes.getBrakeCylinderMode() == BrakeMode.EMERGENCY) {
            double area = brakes.getBrakeCylinderMode() == BrakeMode.EMERGENCY ? def.emergencyPortAreaM2() : def.applyPortAreaM2();
            double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(mainReservoir.absPa(), brakeCylinderReservoir.absPa(), area, def.dischargeCoeff());
            double deltaMass = massFlowKgPerSec * tickSeconds;

            if (deltaMass > 0.0) {
                mainReservoir.addMassKg(-deltaMass);
                brakeCylinderReservoir.addMassKg(deltaMass);
            }
        } else if (brakes.getBrakeCylinderMode() == BrakeMode.RELEASE) {
            double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(brakeCylinderReservoir.absPa(), PneumaticReservoir.atmosphericPressurePa, def.releasePortAreaM2(), def.dischargeCoeff());
            double deltaMass = massFlowKgPerSec * tickSeconds;
            
            if (deltaMass > 0.0) {
                brakeCylinderReservoir.addMassKg(-deltaMass);
            }
        }

        brakes.setBrakeCylinderKpa(brakeCylinderReservoir.gaugeKpa());
        brakes.setMainReservoirKpa(mainReservoir.gaugeKpa());
        boolean compressorAvailable = train.getDefinition().hasCompressor() && control.isLinePowered();
        if (!compressorAvailable) {
            brakes.setCompressorActive(false);
        } else if (brakes.getMainReservoirKpa() < pressure.mainReservoirMinKpa()) {
            brakes.setCompressorActive(true);
        }

        if (brakes.isCompressorActive() && compressorAvailable) {
            mainReservoir.addGaugeKpa(TrainEntity.compressorRateKpaPerSec * tickSeconds, pressure.mainReservoirMaxKpa());
            brakes.setMainReservoirKpa(mainReservoir.gaugeKpa());
            if (brakes.getMainReservoirKpa() >= pressure.mainReservoirMaxKpa()) {
                brakes.setCompressorActive(false);
            }
        }

        if (!train.level().isClientSide) {
            syncBrakeData(train);
        }
    }

    public static void syncBrakeState(TrainEntity train) {
        TrainDefinition def = train.getDefinition();
        TrainBrakeState brakes = train.brakes();
        brakes.setMass(def.mass());
        if (brakes.getMainReservoirKpa() <= 0.0) {
            brakes.setMainReservoirKpa(def.pressure().mainReservoirMaxKpa());
        }

        if (brakes.getBrakeCylinderKpa() < 0.0) {
            brakes.setBrakeCylinderKpa(0.0);
        }

        brakes.setCompressorActive(def.hasCompressor() && brakes.getMainReservoirKpa() < def.pressure().mainReservoirMinKpa());
        ensureBrakeReservoirs(train, def);
        ensureBrakePipe(train, def);
        if (brakes.getMainReservoirReservoir() != null) {
            brakes.getMainReservoirReservoir().setGaugeKpa(brakes.getMainReservoirKpa());
        }

        if (brakes.getBrakeCylinderReservoir() != null) {
            brakes.getBrakeCylinderReservoir().setGaugeKpa(brakes.getBrakeCylinderKpa());
        }
    }

    public static void ensureBrakeReservoirs(TrainEntity train, TrainDefinition def) {
        TrainBrakeState brakes = train.brakes();
        if (brakes.getBrakeCylinderReservoir() == null || brakes.getMainReservoirReservoir() == null) {
            double bcInit = Math.max(0.0, brakes.getBrakeCylinderKpa());
            brakes.setBrakeCylinderReservoir(new PneumaticReservoir(def.bcVolumeM3(), bcInit));
            double mrInit = Math.max(0.0, brakes.getMainReservoirKpa());
            brakes.setMainReservoirReservoir(new PneumaticReservoir(def.mrVolumeM3(), mrInit));
        }
    }

    public static void ensureBrakePipe(TrainEntity train, TrainDefinition def) {
        TrainBrakeState brakes = train.brakes();
        double pipeNormalKpa = Math.max(1.0, def.pressure().brakePipeNormalKpa());
        if (brakes.getBrakePipe() == null || Math.abs(pipeNormalKpa - brakes.getBrakePipeNormalKpa()) > 1.0e-3) {
            brakes.setBrakePipeNormalKpa(pipeNormalKpa);
            int nodes = Math.max(5, (int) Math.ceil(def.bodyLength() / 2.0));
            brakes.setBrakePipe(new BrakePipeModel(def.bodyLength(), 0.032, nodes, pipeNormalKpa));
        }
    }

    private static void syncBrakeData(TrainEntity train) {
        TrainBrakeState brakes = train.brakes();
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) brakes.getBrakePipeKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) brakes.getBrakePipeRefKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) brakes.getBrakePipeDropRateKpaPerSec());
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) brakes.getMainReservoirKpa());
        train.data().set(TrainEntityDataKeys.dataBcMode, (byte) brakes.getBrakeCylinderMode().ordinal());
    }
}
