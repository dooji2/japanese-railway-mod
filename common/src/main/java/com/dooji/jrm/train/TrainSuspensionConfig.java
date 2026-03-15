package com.dooji.jrm.train;

public record TrainSuspensionConfig(double motionScale, double dampingScale, double rollResponse, double pitchResponse,
        double swayResponse, double heaveResponse, double huntingStartKmh, double huntingFullKmh,
        double huntingStrength, double comfortSoftLimitScale, double responsiveness) {
    public TrainSuspensionConfig {
        if (!Double.isFinite(motionScale) || motionScale < 0.50 || motionScale > 1.80) {
            motionScale = 1.0;
        }

        if (!Double.isFinite(dampingScale) || dampingScale < 0.50 || dampingScale > 2.00) {
            dampingScale = 1.0;
        }

        if (!Double.isFinite(rollResponse) || rollResponse < 0.30 || rollResponse > 2.50) {
            rollResponse = 1.0;
        }

        if (!Double.isFinite(pitchResponse) || pitchResponse < 0.30 || pitchResponse > 2.50) {
            pitchResponse = 1.0;
        }

        if (!Double.isFinite(swayResponse) || swayResponse < 0.30 || swayResponse > 2.50) {
            swayResponse = 1.0;
        }

        if (!Double.isFinite(heaveResponse) || heaveResponse < 0.30 || heaveResponse > 2.50) {
            heaveResponse = 1.0;
        }

        if (!Double.isFinite(huntingStartKmh) || huntingStartKmh < 0.0 || huntingStartKmh > 450.0) {
            huntingStartKmh = 65.0;
        }

        if (!Double.isFinite(huntingFullKmh) || huntingFullKmh < 1.0 || huntingFullKmh > 500.0) {
            huntingFullKmh = 95.0;
        }

        if (huntingFullKmh <= huntingStartKmh) {
            huntingFullKmh = huntingStartKmh + 1.0;
        }

        if (!Double.isFinite(huntingStrength) || huntingStrength < 0.0 || huntingStrength > 3.00) {
            huntingStrength = 1.0;
        }

        if (!Double.isFinite(comfortSoftLimitScale) || comfortSoftLimitScale < 0.50 || comfortSoftLimitScale > 2.00) {
            comfortSoftLimitScale = 1.0;
        }

        if (!Double.isFinite(responsiveness) || responsiveness < 0.0 || responsiveness > 1.0) {
            responsiveness = 1.0;
        }
    }

    public static TrainSuspensionConfig defaults() {
        return new TrainSuspensionConfig(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 65.0, 95.0, 1.0, 1.0, 1.0);
    }
}
