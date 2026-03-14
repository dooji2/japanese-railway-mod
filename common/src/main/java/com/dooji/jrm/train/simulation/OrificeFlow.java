package com.dooji.jrm.train.simulation;

public class OrificeFlow {
    private static final double heatCapacityRatio = 1.4;
    private static final double criticalPressureRatio = Math.pow(2.0 / (heatCapacityRatio + 1.0), heatCapacityRatio / (heatCapacityRatio - 1.0));

    public static double massFlowKgPerS(double upstreamPa, double downstreamPa, double areaM2, double dischargeCoeff) {
        if (areaM2 <= 0.0 || dischargeCoeff <= 0.0) {
            return 0.0;
        }

        if (upstreamPa <= downstreamPa || upstreamPa <= 0.0) {
            return 0.0;
        }

        double pressureRatio = downstreamPa / upstreamPa;
        double dischargeArea = dischargeCoeff * areaM2;
        double gasConstantTimesTemperature = PneumaticReservoir.airGasConstant * PneumaticReservoir.airTemperatureKelvin;
        if (pressureRatio <= criticalPressureRatio) {
            double factor = Math.sqrt(heatCapacityRatio / gasConstantTimesTemperature) * Math.pow(2.0 / (heatCapacityRatio + 1.0), (heatCapacityRatio + 1.0) / (2.0 * (heatCapacityRatio - 1.0)));
            return dischargeArea * upstreamPa * factor;
        }

        double term = Math.pow(pressureRatio, 2.0 / heatCapacityRatio) - Math.pow(pressureRatio, (heatCapacityRatio + 1.0) / heatCapacityRatio);
        if (term <= 0.0) {
            return 0.0;
        }

        double factor = Math.sqrt((2.0 * heatCapacityRatio) / (gasConstantTimesTemperature * (heatCapacityRatio - 1.0)) * term);
        return dischargeArea * upstreamPa * factor;
    }
}
