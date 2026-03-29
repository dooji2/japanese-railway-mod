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
        ensureBrakeCylinderState(train, trainDefinition);
        BrakePipeModel brakePipe = train.getBrakePipe();
        TrainBrakeCylinderConfig brakeCylinderConfig = train.getBrakeCylinderConfig();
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
        double maxAllowed = Math.max(pressure.brakeCylinderServiceMaxKpa(), pressure.brakeCylinderEmergencyMaxKpa());
        if (brakeCylinderConfig != null) {
            maxAllowed = Math.min(maxAllowed, brakeCylinderConfig.bcMaxKPa());
        }

        double serviceMax = Math.min(pressure.brakeCylinderServiceMaxKpa(), maxAllowed);
        double emergencyMax = Math.min(pressure.brakeCylinderEmergencyMaxKpa(), maxAllowed);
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
            train.setBrakeCylinderMode(BrakeCylinderState.Mode.EMERGENCY);
        } else if (Math.abs(currentKpa - commandedBrakeCylinderKpa) <= trainDefinition.lapDeadbandKpa()) {
            train.setBrakeCylinderMode(BrakeCylinderState.Mode.LAP);
        } else if (currentKpa < commandedBrakeCylinderKpa) {
            train.setBrakeCylinderMode(BrakeCylinderState.Mode.APPLY);
        } else {
            train.setBrakeCylinderMode(BrakeCylinderState.Mode.RELEASE);
        }

        if (train.getBrakeCylinderMode() == BrakeCylinderState.Mode.APPLY || train.getBrakeCylinderMode() == BrakeCylinderState.Mode.EMERGENCY) {
            double area = train.getBrakeCylinderMode() == BrakeCylinderState.Mode.EMERGENCY ? trainDefinition.emergencyPortAreaM2() : trainDefinition.applyPortAreaM2();
            double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(mainReservoirReservoir.absPa(), brakeCylinderReservoir.absPa(), area, trainDefinition.dischargeCoeff());
            double deltaMass = massFlowKgPerSec * tickSeconds;

            if (deltaMass > 0.0) {
                mainReservoirReservoir.addMassKg(-deltaMass);
                brakeCylinderReservoir.addMassKg(deltaMass);
            }
        } else if (train.getBrakeCylinderMode() == BrakeCylinderState.Mode.RELEASE) {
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
        ensureBrakeCylinderState(train, trainDefinition);
        ensureBrakePipe(train, trainDefinition);
        if (train.getMainReservoirReservoir() != null) {
            train.getMainReservoirReservoir().setGaugeKpa(train.getMainReservoirKpa());
        }

        if (train.getBrakeCylinderReservoir() != null) {
            train.getBrakeCylinderReservoir().setGaugeKpa(train.getBrakeCylinderKpa());
        }
    }

    public static void ensureBrakeCylinderState(TrainEntity train, TrainDefinition trainDefinition) {
        TrainBrakeCylinderConfig config = trainDefinition.brakeCylinder();
        if (config == null) {
            config = new TrainBrakeCylinderConfig(0.02, 1.2, 1.0, 3.0, 5.0, 5.0, 70.0, 50.0, 500.0);
        }

        if (train.getBrakeCylinderState() == null || train.getBrakeCylinderConfig() == null || !train.getBrakeCylinderConfig().equals(config)) {
            train.setBrakeCylinderConfig(config);
            train.setBrakeCylinderState(new BrakeCylinderState());
            train.getBrakeCylinderState().reset(train.getBrakeCylinderKpa());
        }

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
