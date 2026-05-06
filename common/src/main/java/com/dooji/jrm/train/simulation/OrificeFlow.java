package com.dooji.jrm.train.simulation;

public class OrificeFlow {
    private static final double airGamma = 1.4;
    private static final double criticalRatio = Math.pow(2.0 / (airGamma + 1.0), airGamma / (airGamma - 1.0));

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
        if (pressureRatio <= criticalRatio) {
            double factor = Math.sqrt(airGamma / gasConstantTimesTemperature) * Math.pow(2.0 / (airGamma + 1.0), (airGamma + 1.0) / (2.0 * (airGamma - 1.0)));
            return dischargeArea * upstreamPa * factor;
        }

        double term = Math.pow(pressureRatio, 2.0 / airGamma) - Math.pow(pressureRatio, (airGamma + 1.0) / airGamma);
        if (term <= 0.0) {
            return 0.0;
        }

        double factor = Math.sqrt((2.0 * airGamma) / (gasConstantTimesTemperature * (airGamma - 1.0)) * term);
        return dischargeArea * upstreamPa * factor;
    }
}
