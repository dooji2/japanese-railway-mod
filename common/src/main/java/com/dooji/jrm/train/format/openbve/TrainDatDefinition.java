package com.dooji.jrm.train.format.openbve;

import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainMotorTable;
import com.dooji.jrm.train.TrainMoveConfig;
import com.dooji.jrm.train.simulation.TrainPressureConfig;

import java.util.List;

public record TrainDatDefinition(
        TrainDatVersion version, List<TrainAccelCurve> accelCurves, double serviceDecelKmhPerSec, double rollingResistance,
        double aeroDrag, int powerNotches, int brakeNotches, double motorCarMass,
        int motorCars, double trailerCarMass, int trailerCars, TrainPressureConfig pressure,
        TrainMoveConfig move, TrainMotorTable motorTable
) {
    public double totalWeight() {
        double motor = motorCarMass * Math.max(0, motorCars);
        double trailer = trailerCarMass * Math.max(0, trailerCars);
        return motor + trailer;
    }
}
