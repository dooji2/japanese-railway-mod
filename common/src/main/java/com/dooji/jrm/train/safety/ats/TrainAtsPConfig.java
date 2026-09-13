package com.dooji.jrm.train.safety.ats;

public record TrainAtsPConfig(
        double serviceDecelKmhPerSec, double patternMarginM, double warningSpeedMarginKmh,
        double brakeDelayS, double releaseHysteresisKmh, double brakeReleaseDelayS
) {
    public TrainAtsPConfig {
        if (!Double.isFinite(serviceDecelKmhPerSec) || serviceDecelKmhPerSec <= 0.0) {
            serviceDecelKmhPerSec = 3.0;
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

        if (!Double.isFinite(releaseHysteresisKmh) || releaseHysteresisKmh < 0.0) {
            releaseHysteresisKmh = 1.0;
        }

        if (!Double.isFinite(brakeReleaseDelayS) || brakeReleaseDelayS < 0.0) {
            brakeReleaseDelayS = 0.5;
        }
    }
}
