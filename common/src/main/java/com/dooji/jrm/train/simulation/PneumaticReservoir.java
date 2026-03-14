package com.dooji.jrm.train.simulation;

public class PneumaticReservoir {
    public static final double airGasConstant = 287.05;
    public static final double airTemperatureKelvin = 293.15;
    public static final double atmosphericPressureKpa = 101.325;
    public static final double atmosphericPressurePa = atmosphericPressureKpa * 1000.0;
    private final double volumeM3;
    private double massKg;
    private double pressurePa;

    public PneumaticReservoir(double volumeM3, double initialGaugeKpa) {
        this.volumeM3 = Math.max(1.0e-6, volumeM3);
        setGaugeKpa(initialGaugeKpa);
    }

    public double absPa() {
        return pressurePa;
    }

    public double absKpa() {
        return pressurePa / 1000.0;
    }

    public double gaugeKpa() {
        return Math.max(0.0, absKpa() - atmosphericPressureKpa);
    }

    public double massKg() {
        return massKg;
    }

    public void setGaugeKpa(double gaugeKpa) {
        setAbsKpa(atmosphericPressureKpa + Math.max(0.0, gaugeKpa));
    }

    public void setAbsKpa(double absKpa) {
        double clamped = Math.max(atmosphericPressureKpa, absKpa);
        pressurePa = clamped * 1000.0;
        massKg = (pressurePa * volumeM3) / (airGasConstant * airTemperatureKelvin);
    }

    public void addMassKg(double delta) {
        massKg = Math.max(0.0, massKg + delta);
        pressurePa = (massKg * airGasConstant * airTemperatureKelvin) / volumeM3;
        if (pressurePa < atmosphericPressurePa) {
            pressurePa = atmosphericPressurePa;
            massKg = (pressurePa * volumeM3) / (airGasConstant * airTemperatureKelvin);
        }
    }

    public void addGaugeKpa(double deltaGaugeKpa, double maxGaugeKpa) {
        double next = Math.min(maxGaugeKpa, gaugeKpa() + deltaGaugeKpa);
        setGaugeKpa(next);
    }
}
