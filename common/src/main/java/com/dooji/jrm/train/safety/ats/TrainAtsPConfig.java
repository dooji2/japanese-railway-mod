package com.dooji.jrm.train.safety.ats;

public record TrainAtsPConfig(
        double serviceDecelKmhPerSec, double emergencyDecelKmhPerSec, double patternMarginM, double warningSpeedMarginKmh,
        double brakeDelayS, double approachSpeedKmh, double serviceOverspeedTimeS, double emergencyOverspeedTimeS,
        double releaseHysteresisKmh, double speedFilterTauS, double emergencyOverspeedKmh, double serviceToEmergencyDelayS,
        double brakeReleaseDelayS, double stopPointWindowM, double stopPointSpeedKmh
) {
    public TrainAtsPConfig {
        if (!Double.isFinite(serviceDecelKmhPerSec) || serviceDecelKmhPerSec <= 0.0) {
            serviceDecelKmhPerSec = 3.0;
        }

        if (!Double.isFinite(emergencyDecelKmhPerSec) || emergencyDecelKmhPerSec <= 0.0) {
            emergencyDecelKmhPerSec = serviceDecelKmhPerSec;
        }

        if (!Double.isFinite(patternMarginM) || patternMarginM < 0.0) {
            patternMarginM = 30.0;
        }

        if (!Double.isFinite(warningSpeedMarginKmh) || warningSpeedMarginKmh < 0.0) {
            warningSpeedMarginKmh = 2.0;
        }

        if (!Double.isFinite(brakeDelayS) || brakeDelayS < 0.0) {
            brakeDelayS = 0.8;
        }

        if (!Double.isFinite(approachSpeedKmh) || approachSpeedKmh < 0.0) {
            approachSpeedKmh = 45.0;
        }

        if (!Double.isFinite(serviceOverspeedTimeS) || serviceOverspeedTimeS < 0.0) {
            serviceOverspeedTimeS = 0.0;
        }

        if (!Double.isFinite(emergencyOverspeedTimeS) || emergencyOverspeedTimeS < 0.0) {
            emergencyOverspeedTimeS = 0.5;
        }

        if (!Double.isFinite(releaseHysteresisKmh) || releaseHysteresisKmh < 0.0) {
            releaseHysteresisKmh = 1.0;
        }

        if (!Double.isFinite(speedFilterTauS) || speedFilterTauS < 0.0) {
            speedFilterTauS = 0.0;
        }

        if (!Double.isFinite(emergencyOverspeedKmh) || emergencyOverspeedKmh < 0.0) {
            emergencyOverspeedKmh = 8.0;
        }

        if (!Double.isFinite(serviceToEmergencyDelayS) || serviceToEmergencyDelayS < 0.0) {
            serviceToEmergencyDelayS = 2.0;
        }

        if (!Double.isFinite(brakeReleaseDelayS) || brakeReleaseDelayS < 0.0) {
            brakeReleaseDelayS = 0.5;
        }

        if (!Double.isFinite(stopPointWindowM) || stopPointWindowM < 0.0) {
            stopPointWindowM = 0.5;
        }

        if (!Double.isFinite(stopPointSpeedKmh) || stopPointSpeedKmh < 0.0) {
            stopPointSpeedKmh = 1.0;
        }
    }
}
