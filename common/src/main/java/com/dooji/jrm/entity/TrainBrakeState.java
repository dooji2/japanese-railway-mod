package com.dooji.jrm.entity;

import com.dooji.jrm.train.TrainConsist;
import com.dooji.jrm.train.simulation.BrakeMode;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import com.dooji.jrm.train.simulation.PneumaticReservoir;

public final class TrainBrakeState {
    private final TrainEntity train;

    private double mass = TrainEntity.massRef;
    private double brakeCylinderKpa;
    private double mainReservoirKpa;
    private boolean compressorActive;
    private BrakePipeModel brakePipe;
    private double brakePipeNormalKpa;
    private PneumaticReservoir brakeCylinderReservoir;
    private PneumaticReservoir mainReservoirReservoir;
    private double brakePipeKpa;
    private double brakePipeRefKpa;
    private double brakePipeDropRateKpaPerSec;
    private double lastBrakePipeKpa = Double.NaN;
    private BrakeMode brakeCylinderMode = BrakeMode.RELEASE;

    public TrainBrakeState(TrainEntity train) {
        this.train = train;
    }

    private boolean isClientSide() {
        return train.level() != null && train.level().isClientSide;
    }

    private boolean isServerSide() {
        return train.level() != null && !train.level().isClientSide;
    }

    public double getBrakeCylinderKpa() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataBrakeCylinder) : brakeCylinderKpa;
    }

    public void setBrakeCylinderKpa(double pressureKpa) {
        brakeCylinderKpa = pressureKpa;
    }

    public double getMainReservoirKpa() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataMainReservoir) : mainReservoirKpa;
    }

    public void setMainReservoirKpa(double pressureKpa) {
        mainReservoirKpa = pressureKpa;
    }

    public double getBrakePipeKpa() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataBrakePipe) : brakePipeKpa;
    }

    public void setBrakePipeKpa(double pressureKpa) {
        brakePipeKpa = pressureKpa;
    }

    public double getBrakePipeRefKpa() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataBrakePipeRef) : brakePipeRefKpa;
    }

    public void setBrakePipeRefKpa(double pressureKpa) {
        brakePipeRefKpa = pressureKpa;
    }

    public double getBrakePipeDropRateKpaPerSec() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataBrakePipeDropRate) : brakePipeDropRateKpaPerSec;
    }

    public void setBrakePipeDropRateKpaPerSec(double dropRateKpaPerSec) {
        brakePipeDropRateKpaPerSec = dropRateKpaPerSec;
    }

    public double getBrakePipeNormalKpa() {
        return brakePipeNormalKpa;
    }

    public void setBrakePipeNormalKpa(double pressureKpa) {
        brakePipeNormalKpa = pressureKpa;
    }

    public double getLastBrakePipeKpa() {
        return lastBrakePipeKpa;
    }

    public void setLastBrakePipeKpa(double pressureKpa) {
        lastBrakePipeKpa = pressureKpa;
    }

    public BrakePipeModel getBrakePipe() {
        return brakePipe;
    }

    public void setBrakePipe(BrakePipeModel model) {
        brakePipe = model;
    }

    public PneumaticReservoir getBrakeCylinderReservoir() {
        return brakeCylinderReservoir;
    }

    public void setBrakeCylinderReservoir(PneumaticReservoir reservoir) {
        brakeCylinderReservoir = reservoir;
    }

    public PneumaticReservoir getMainReservoirReservoir() {
        return mainReservoirReservoir;
    }

    public void setMainReservoirReservoir(PneumaticReservoir reservoir) {
        mainReservoirReservoir = reservoir;
    }

    public double getMass() {
        return mass;
    }

    public void setMass(double massTons) {
        mass = massTons;
    }

    public BrakeMode getBrakeCylinderMode() {
        if (isClientSide()) {
            byte modeIndex = train.data().get(TrainEntityDataKeys.dataBcMode);
            BrakeMode[] values = BrakeMode.values();
            if (modeIndex < 0 || modeIndex >= values.length) {
                return BrakeMode.RELEASE;
            }

            return values[modeIndex];
        }

        return brakeCylinderMode;
    }

    public void setBrakeCylinderMode(BrakeMode mode) {
        brakeCylinderMode = mode;
    }

    public boolean isCompressorActive() {
        return isClientSide() ? train.data().get(TrainEntityDataKeys.dataCompressorActive) : compressorActive;
    }

    public void setCompressorActive(boolean active) {
        compressorActive = active;
    }

    public void applyConsistBrakeState(TrainConsist.CarState state) {
        if (state == null) {
            return;
        }

        brakeCylinderKpa = state.brakeCylinderKpa();
        brakePipeKpa = state.brakePipeKpa();
        brakePipeRefKpa = state.brakePipeRefKpa();
        brakePipeDropRateKpaPerSec = state.brakePipeDropRateKpaPerSec();
        mainReservoirKpa = state.mainReservoirKpa();
        brakeCylinderMode = state.brakeCylinderMode();
        compressorActive = state.compressorActive();

        if (brakeCylinderReservoir != null) {
            brakeCylinderReservoir.setGaugeKpa(brakeCylinderKpa);
        }

        if (mainReservoirReservoir != null) {
            mainReservoirReservoir.setGaugeKpa(mainReservoirKpa);
        }

        if (isServerSide()) {
            syncToData();
        }
    }

    private void syncToData() {
        train.data().set(TrainEntityDataKeys.dataBrakeCylinder, (float) brakeCylinderKpa);
        train.data().set(TrainEntityDataKeys.dataBrakePipe, (float) brakePipeKpa);
        train.data().set(TrainEntityDataKeys.dataBrakePipeRef, (float) brakePipeRefKpa);
        train.data().set(TrainEntityDataKeys.dataBrakePipeDropRate, (float) brakePipeDropRateKpaPerSec);
        train.data().set(TrainEntityDataKeys.dataMainReservoir, (float) mainReservoirKpa);
        train.data().set(TrainEntityDataKeys.dataBcMode, (byte) brakeCylinderMode.ordinal());
        train.data().set(TrainEntityDataKeys.dataCompressorActive, compressorActive);
    }
}
