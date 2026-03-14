package com.dooji.jrm.train.simulation;

public record TrainBrakeCylinderConfig(
        double bcVolumeM3, double serviceApplyTauS, double serviceReleaseTauS, double emergencyMultiplier,
        double applyDeadbandKPa, double releaseDeadbandKPa, double emergencyDropRateKPaPerS, double fullServiceReductionKPa,
        double bcMaxKPa
) {
    public TrainBrakeCylinderConfig {
        if (!Double.isFinite(bcVolumeM3) || bcVolumeM3 <= 0.0) {
            bcVolumeM3 = 0.02;
        }

        if (!Double.isFinite(serviceApplyTauS) || serviceApplyTauS <= 0.0) {
            serviceApplyTauS = 1.2;
        }

        if (!Double.isFinite(serviceReleaseTauS) || serviceReleaseTauS <= 0.0) {
            serviceReleaseTauS = 1.0;
        }

        if (!Double.isFinite(emergencyMultiplier) || emergencyMultiplier <= 0.0) {
            emergencyMultiplier = 3.0;
        }

        if (!Double.isFinite(applyDeadbandKPa) || applyDeadbandKPa < 0.0) {
            applyDeadbandKPa = 5.0;
        }

        if (!Double.isFinite(releaseDeadbandKPa) || releaseDeadbandKPa < 0.0) {
            releaseDeadbandKPa = 5.0;
        }

        if (!Double.isFinite(emergencyDropRateKPaPerS) || emergencyDropRateKPaPerS <= 0.0) {
            emergencyDropRateKPaPerS = 70.0;
        }

        if (!Double.isFinite(fullServiceReductionKPa) || fullServiceReductionKPa <= 0.0) {
            fullServiceReductionKPa = 50.0;
        }

        if (!Double.isFinite(bcMaxKPa) || bcMaxKPa <= 0.0) {
            bcMaxKPa = 500.0;
        }
    }
}
