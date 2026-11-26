package com.dooji.jrm.train;

import java.util.List;

public record TrainElectricConfig(
        double lineVoltageV, double motorRatedPowerKw, double motorRatedCurrentA, double motorRatedSpeedRpm,
        double gearRatio, double wheelRadiusM, int motorCount, double currentLimitA,
        double currentLimitEmptyA, double currentLimitFullA, double fullLoadMassKg, double efficiency,
        List<Double> notchCurrentA, double currentRiseRateAps, double currentFallRateAps, boolean useAccelCurves
) {
    public TrainElectricConfig {
        if (!Double.isFinite(lineVoltageV) || lineVoltageV <= 0.0) {
            lineVoltageV = 1500.0;
        }

        if (!Double.isFinite(motorRatedPowerKw) || motorRatedPowerKw <= 0.0) {
            motorRatedPowerKw = 0.0;
        }

        if (!Double.isFinite(motorRatedCurrentA) || motorRatedCurrentA <= 0.0) {
            motorRatedCurrentA = 0.0;
        }

        if (!Double.isFinite(motorRatedSpeedRpm) || motorRatedSpeedRpm <= 0.0) {
            motorRatedSpeedRpm = 0.0;
        }

        if (!Double.isFinite(gearRatio) || gearRatio <= 0.0) {
            gearRatio = 1.0;
        }

        if (!Double.isFinite(wheelRadiusM) || wheelRadiusM <= 0.0) {
            wheelRadiusM = 0.43;
        }

        if (motorCount <= 0) {
            motorCount = 4;
        }

        if (!Double.isFinite(currentLimitA) || currentLimitA <= 0.0) {
            currentLimitA = 0.0;
        }

        if (!Double.isFinite(currentLimitEmptyA) || currentLimitEmptyA <= 0.0) {
            currentLimitEmptyA = 0.0;
        }

        if (!Double.isFinite(currentLimitFullA) || currentLimitFullA <= 0.0) {
            currentLimitFullA = 0.0;
        }

        if (!Double.isFinite(fullLoadMassKg) || fullLoadMassKg <= 0.0) {
            fullLoadMassKg = 0.0;
        }

        if (!Double.isFinite(efficiency) || efficiency <= 0.0 || efficiency > 1.0) {
            efficiency = 0.9;
        }

        if (notchCurrentA == null) {
            notchCurrentA = List.of();
        }

        if (!Double.isFinite(currentRiseRateAps) || currentRiseRateAps < 0.0) {
            currentRiseRateAps = 0.0;
        }

        if (!Double.isFinite(currentFallRateAps) || currentFallRateAps < 0.0) {
            currentFallRateAps = 0.0;
        }
    }

    public boolean isValid() {
        return motorRatedPowerKw > 0.0
            && motorRatedCurrentA > 0.0
            && motorRatedSpeedRpm > 0.0
            && gearRatio > 0.0
            && wheelRadiusM > 0.0
            && motorCount > 0
            && (currentLimitA > 0.0 || (currentLimitEmptyA > 0.0 && currentLimitFullA > 0.0));
    }

    public double torquePerAmpNm() {
        double omega = motorRatedSpeedRpm * (Math.PI * 2.0) / 60.0;
        if (omega <= 0.0 || motorRatedCurrentA <= 0.0) {
            return 0.0;
        }

        double torque = (motorRatedPowerKw * 1000.0) / omega;
        return torque / motorRatedCurrentA;
    }

    public double forcePerAmpN() {
        double torquePerAmp = torquePerAmpNm();
        if (torquePerAmp <= 0.0 || wheelRadiusM <= 0.0) {
            return 0.0;
        }

        return torquePerAmp * gearRatio * motorCount / wheelRadiusM;
    }

    public double transitionSpeedMs() {
        double forcePerAmp = forcePerAmpN();
        if (forcePerAmp <= 0.0) {
            return 0.0;
        }

        return (lineVoltageV * efficiency) / forcePerAmp;
    }

    public double currentLimitA(double emptyMassKg, double actualMassKg) {
        if (currentLimitEmptyA > 0.0 && currentLimitFullA > 0.0 && fullLoadMassKg > 0.0 && Double.isFinite(emptyMassKg) && Double.isFinite(actualMassKg)) {
            double denominator = Math.max(1.0, fullLoadMassKg - emptyMassKg);
            double ratio = (actualMassKg - emptyMassKg) / denominator;
            ratio = Math.max(0.0, Math.min(1.0, ratio));
            return currentLimitEmptyA + (currentLimitFullA - currentLimitEmptyA) * ratio;
        }

        return currentLimitA;
    }

    public double targetCurrentA(int notch, int maxNotch, double emptyMassKg, double actualMassKg) {
        if (notch <= 0) {
            return 0.0;
        }

        if (!notchCurrentA.isEmpty()) {
            int index = Math.max(0, Math.min(notchCurrentA.size() - 1, notch - 1));
            double value = notchCurrentA.get(index);
            if (Double.isFinite(value) && value > 0.0) {
                double limit = currentLimitA(emptyMassKg, actualMassKg);
                return limit > 0.0 ? Math.min(value, limit) : value;
            }
        }

        int denominator = Math.max(1, maxNotch);
        double limit = currentLimitA(emptyMassKg, actualMassKg);
        double notchRatio = Math.min(1.0, notch / (double) denominator);
        return limit > 0.0 ? limit * notchRatio : 0.0;
    }

    public double rampCurrentA(double currentA, double targetA, double deltaTimeSeconds) {
        double rise = currentRiseRateAps;
        double fall = currentFallRateAps;
        if (rise <= 0.0 && fall <= 0.0) {
            return targetA;
        }

        double delta = targetA - currentA;
        double rate = delta >= 0.0 ? (rise > 0.0 ? rise : Double.POSITIVE_INFINITY) : (fall > 0.0 ? fall : Double.POSITIVE_INFINITY);
        if (!Double.isFinite(rate)) {
            return targetA;
        }

        double step = rate * Math.max(0.0, deltaTimeSeconds);
        if (Math.abs(delta) <= step) {
            return targetA;
        }

        return currentA + Math.copySign(step, delta);
    }

    public double maxForceN(double speedMs, double currentA) {
        if (currentA <= 0.0) {
            return 0.0;
        }

        double forcePerAmp = forcePerAmpN();
        if (forcePerAmp <= 0.0) {
            return 0.0;
        }

        double forceCurrent = forcePerAmp * currentA;
        double absSpeedMs = Math.abs(speedMs);
        if (absSpeedMs <= 0.05) {
            return forceCurrent;
        }
        
        double forcePower = (lineVoltageV * currentA * efficiency) / absSpeedMs;
        return Math.min(forceCurrent, forcePower);
    }
}
