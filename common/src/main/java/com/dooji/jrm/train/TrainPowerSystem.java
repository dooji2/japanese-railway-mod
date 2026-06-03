package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainControlState;

public final class TrainPowerSystem {
    private static final float pantographContactProgress = 1.0f;

    private TrainPowerSystem() {
    }

    public static void updateSolo(TrainEntity train, int notch, double deltaTimeSeconds) {
        TrainDefinition def = train.getDefinition();
        TrainControlState control = train.control();
        boolean linePowered = hasPantographContact(train, def) || hasOnboardPower(def);
        control.setLinePowered(linePowered);
        boolean forward = control.getReverser() >= 0;
        control.setLightFaces(
                linePowered && control.areHeadLightsOn() && forward,
                linePowered && control.areHeadLightsOn() && !forward,
                linePowered && control.areTailLightsOn() && !forward,
                linePowered && control.areTailLightsOn() && forward
        );
        double targetCurrentA = linePowered ? commandedCurrentTargetA(def, notch, control.getReverser(), def.carMassKg(), def.carMassKg()) : 0.0;
        control.setTractionCurrentA(rampCurrentA(def, control.getTractionCurrentA(), targetCurrentA, deltaTimeSeconds));
    }

    public static void updateConsist(TrainConsist consist, TrainEntity lead, int notch, double deltaTimeSeconds) {
        double availableSourceCurrentA = 0.0;
        for (TrainConsist.CarState car : consist.mutableCars()) {
            boolean collecting = hasPantographContact(car.train(), car.definition());
            if (collecting) {
                availableSourceCurrentA += Math.max(0.0, car.definition().collectorCurrentLimitA());
            }
        }

        // TODO should add a HV thing in config for other configs
        boolean electricLinePowered = availableSourceCurrentA > 0.0;
        double totalCommandedCurrentA = 0.0;
        double[] commandedTargetsA = new double[consist.mutableCars().size()];
        for (int carIndex = 0; carIndex < consist.mutableCars().size(); carIndex++) {
            TrainConsist.CarState car = consist.mutableCars().get(carIndex);
            car.setLinePowered(electricLinePowered || hasOnboardPower(car.definition()));
            double targetCurrentA = electricLinePowered ? commandedCurrentTargetA(car.definition(), notch, lead.control().getReverser(), car.massKg(), car.massKg()) : 0.0;
            commandedTargetsA[carIndex] = targetCurrentA;
            totalCommandedCurrentA += targetCurrentA;
        }

        double scale = totalCommandedCurrentA > availableSourceCurrentA && totalCommandedCurrentA > 1.0e-6 ? availableSourceCurrentA / totalCommandedCurrentA : 1.0;
        for (int carIndex = 0; carIndex < consist.mutableCars().size(); carIndex++) {
            TrainConsist.CarState car = consist.mutableCars().get(carIndex);
            double suppliedTargetA = commandedTargetsA[carIndex] * scale;
            car.setTractionCurrentA(rampCurrentA(car.definition(), car.tractionCurrentA(), suppliedTargetA, deltaTimeSeconds));
        }
    }

    private static double commandedCurrentTargetA(TrainDefinition def, int notch, int reverser, double emptyMassKg, double actualMassKg) {
        if (!def.motorized() || notch <= 0 || reverser == 0) {
            return 0.0;
        }

        TrainElectricConfig electric = def.electric();
        if (electric == null || !electric.isValid()) {
            return 0.0;
        }

        return Math.max(0.0, electric.targetCurrentA(notch, def.powerNotches(), emptyMassKg, actualMassKg));
    }

    private static double rampCurrentA(TrainDefinition def, double currentA, double targetA, double deltaTimeSeconds) {
        TrainElectricConfig electric = def.electric();
        if (electric == null || !electric.isValid()) {
            return 0.0;
        }

        return Math.max(0.0, electric.rampCurrentA(currentA, targetA, deltaTimeSeconds));
    }

    private static boolean hasPantographContact(TrainEntity train, TrainDefinition def) {
        return def.hasPantograph() && train.control().getPantographProgress() >= pantographContactProgress;
    }

    private static boolean hasOnboardPower(TrainDefinition def) {
        TrainElectricConfig electric = def.electric();
        return def.motorized() && !def.hasPantograph() && (electric == null || !electric.isValid());
    }
}
