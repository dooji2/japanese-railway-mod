package com.dooji.jrm.train.simulation;

import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainEntityDataKeys;

public class TrainBrakeSystem {
    private static final double tickSeconds = 1.0 / 20.0;

    public static void updateBrakePressures(TrainEntity train, int notch) {
        TrainDefinition trainDefinition = train.getDefinition();
        TrainPressureConfig pressure = trainDefinition.pressure();

        ensureBrakePipe(train, trainDefinition);
        ensureBrakeReservoirs(train, trainDefinition);
        BrakePipeModel brakePipe = train.getBrakePipe();
        PneumaticReservoir brakeCylinderReservoir = train.getBrakeCylinderReservoir();
        PneumaticReservoir mainReservoirReservoir = train.getMainReservoirReservoir();

        double brakePipeNormalKpa = Math.max(1.0, pressure.brakePipeNormalKpa());
        boolean emergencyHandle = notch <= train.getEmergencyBrakeNotch();
        if (brakePipe != null) {
            double targetBrakePipeKpa = emergencyHandle ? 0.0 : brakePipeNormalKpa;
            brakePipe.step(tickSeconds, targetBrakePipeKpa);
        }

        double localBrakePipeKpa = brakePipe != null ? brakePipe.localKpa(trainDefinition.bodyLength() * 0.5) : brakePipeNormalKpa;
        if (!Double.isFinite(localBrakePipeKpa) || !Double.isFinite(brakePipeNormalKpa)) {
            if (brakePipe != null) {
                brakePipe.reset(brakePipeNormalKpa);
            }

            localBrakePipeKpa = brakePipeNormalKpa;
            train.setLastBrakePipeKpa(brakePipeNormalKpa);
        }

        train.setBrakePipeRefKpa(brakePipeNormalKpa);
        train.setBrakePipeKpa(localBrakePipeKpa);
        if (Double.isNaN(train.getLastBrakePipeKpa())) {
            train.setLastBrakePipeKpa(localBrakePipeKpa);
        }

        train.setBrakePipeDropRateKpaPerSec((train.getLastBrakePipeKpa() - localBrakePipeKpa) / tickSeconds);
        train.setLastBrakePipeKpa(localBrakePipeKpa);
        double serviceMax = pressure.brakeCylinderServiceMaxKpa();
        double emergencyMax = pressure.brakeCylinderEmergencyMaxKpa();
        boolean emergencyCommand = emergencyHandle || localBrakePipeKpa <= trainDefinition.emergencyBpAbsoluteKpa() || train.getBrakePipeDropRateKpaPerSec() >= trainDefinition.emergencyBpDropRateKpaPerS();
        double commandedBrakeCylinderKpa = 0.0;

        if (emergencyCommand) {
            commandedBrakeCylinderKpa = emergencyMax;
        } else if (notch < 0) {
            int maxBrake = Math.max(1, train.getMaxBrakeNotch());
            double ratio = Math.min(1.0, Math.abs(notch) / (double) maxBrake);
            commandedBrakeCylinderKpa = serviceMax * ratio;
        }

        double currentKpa = brakeCylinderReservoir.gaugeKpa();
        if (emergencyCommand) {
            train.setBrakeCylinderMode(BrakeMode.EMERGENCY);
        } else if (Math.abs(currentKpa - commandedBrakeCylinderKpa) <= trainDefinition.lapDeadbandKpa()) {
            train.setBrakeCylinderMode(BrakeMode.LAP);
        } else if (currentKpa < commandedBrakeCylinderKpa) {
            train.setBrakeCylinderMode(BrakeMode.APPLY);
        } else {
            train.setBrakeCylinderMode(BrakeMode.RELEASE);
        }

        if (train.getBrakeCylinderMode() == BrakeMode.APPLY || train.getBrakeCylinderMode() == BrakeMode.EMERGENCY) {
            double area = train.getBrakeCylinderMode() == BrakeMode.EMERGENCY ? trainDefinition.emergencyPortAreaM2() : trainDefinition.applyPortAreaM2();
            double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(mainReservoirReservoir.absPa(), brakeCylinderReservoir.absPa(), area, trainDefinition.dischargeCoeff());
            double deltaMass = massFlowKgPerSec * tickSeconds;

            if (deltaMass > 0.0) {
                mainReservoirReservoir.addMassKg(-deltaMass);
                brakeCylinderReservoir.addMassKg(deltaMass);
            }
        } else if (train.getBrakeCylinderMode() == BrakeMode.RELEASE) {
            double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(brakeCylinderReservoir.absPa(), PneumaticReservoir.atmosphericPressurePa, trainDefinition.releasePortAreaM2(), trainDefinition.dischargeCoeff());
            double deltaMass = massFlowKgPerSec * tickSeconds;
            
            if (deltaMass > 0.0) {
                brakeCylinderReservoir.addMassKg(-deltaMass);
            }
        }

        train.setBrakeCylinderKpa(brakeCylinderReservoir.gaugeKpa());
        train.setMainReservoirKpa(mainReservoirReservoir.gaugeKpa());
        boolean compressorAvailable = train.getDefinition().hasCompressor() && train.isLinePowered();
        if (!compressorAvailable) {
            train.setCompressorActive(false);
        } else if (train.getMainReservoirKpa() < pressure.mainReservoirMinKpa()) {
            train.setCompressorActive(true);
        }

        if (train.isCompressorActive() && compressorAvailable) {
            mainReservoirReservoir.addGaugeKpa(TrainEntity.compressorRateKpaPerSec * tickSeconds, pressure.mainReservoirMaxKpa());
            train.setMainReservoirKpa(mainReservoirReservoir.gaugeKpa());
            if (train.getMainReservoirKpa() >= pressure.mainReservoirMaxKpa()) {
                train.setCompressorActive(false);
            }
        }

        if (!train.level().isClientSide) {
            syncBrakeData(train);
        }
    }

    public static void updateSpeedSettings(TrainEntity train) {
        TrainDefinition trainDefinition = train.getDefinition();
        train.setWeight(trainDefinition.weight());
        if (train.getMainReservoirKpa() <= 0.0) {
            train.setMainReservoirKpa(trainDefinition.pressure().mainReservoirMaxKpa());
        }

        if (train.getBrakeCylinderKpa() < 0.0) {
            train.setBrakeCylinderKpa(0.0);
        }

        train.setCompressorActive(trainDefinition.hasCompressor() && train.getMainReservoirKpa() < trainDefinition.pressure().mainReservoirMinKpa());
        ensureBrakeReservoirs(train, trainDefinition);
        ensureBrakePipe(train, trainDefinition);
        if (train.getMainReservoirReservoir() != null) {
            train.getMainReservoirReservoir().setGaugeKpa(train.getMainReservoirKpa());
        }

        if (train.getBrakeCylinderReservoir() != null) {
            train.getBrakeCylinderReservoir().setGaugeKpa(train.getBrakeCylinderKpa());
        }
    }

    public static void ensureBrakeReservoirs(TrainEntity train, TrainDefinition trainDefinition) {
        if (train.getBrakeCylinderReservoir() == null || train.getMainReservoirReservoir() == null) {
            double bcInit = Math.max(0.0, train.getBrakeCylinderKpa());
            train.setBrakeCylinderReservoir(new PneumaticReservoir(trainDefinition.bcVolumeM3(), bcInit));
            double mrInit = Math.max(0.0, train.getMainReservoirKpa());
            train.setMainReservoirReservoir(new PneumaticReservoir(trainDefinition.mrVolumeM3(), mrInit));
        }
    }

    public static void ensureBrakePipe(TrainEntity train, TrainDefinition trainDefinition) {
        double brakePipeNormalKpa = Math.max(1.0, trainDefinition.pressure().brakePipeNormalKpa());
        if (train.getBrakePipe() == null || Math.abs(brakePipeNormalKpa - train.getBrakePipeNormalKpa()) > 1.0e-3) {
            train.setBrakePipeNormalKpa(brakePipeNormalKpa);
            int nodes = Math.max(5, (int) Math.ceil(trainDefinition.bodyLength() / 2.0));
            train.setBrakePipe(new BrakePipeModel(trainDefinition.bodyLength(), 0.032, nodes, brakePipeNormalKpa));
        }
    }

    private static void syncBrakeData(TrainEntity train) {
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) train.getBrakePipeKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) train.getBrakePipeRefKpa());
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) train.getBrakePipeDropRateKpaPerSec());
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) train.getMainReservoirKpa());
        train.data().set(TrainEntityDataKeys.dataBcMode, (byte) train.getBrakeCylinderMode().ordinal());
    }
}
