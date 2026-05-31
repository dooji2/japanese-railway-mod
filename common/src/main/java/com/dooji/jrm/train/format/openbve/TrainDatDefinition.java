package com.dooji.jrm.train.format.openbve;

import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainMotorTable;
import com.dooji.jrm.train.simulation.TrainPressureConfig;

import java.util.List;

public record TrainDatDefinition(
        List<TrainAccelCurve> accelCurves, double serviceDecelKmhPerSec, double rollingResistance,
        double aeroDrag, double staticFriction, int powerNotches, int brakeNotches, double motorCarMass,
        int motorCars, double trailerCarMass, int trailerCars, TrainPressureConfig pressure,
        TrainMotorTable motorTable, int brakeType, int brakeControlSystem, double brakeControlSpeedKmh
) {
    public double totalMass() {
        double motor = motorCarMass * Math.max(0, motorCars);
        double trailer = trailerCarMass * Math.max(0, trailerCars);
        return motor + trailer;
    }
}
