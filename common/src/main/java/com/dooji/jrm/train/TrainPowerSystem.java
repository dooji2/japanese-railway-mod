package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;

public final class TrainPowerSystem {
    private static final float pantographContactProgress = 1.0f;

    private TrainPowerSystem() {
    }

    public static void updateSolo(TrainEntity train, int notch, double deltaTimeSeconds) {
        TrainDefinition trainDefinition = train.getDefinition();
        boolean linePowered = hasPantographContact(train, trainDefinition);
        train.setLinePowered(linePowered);
        double targetCurrentA = linePowered ? commandedCurrentTargetA(trainDefinition, notch, train.getReverser(), trainDefinition.carMassKg(), trainDefinition.carMassKg()) : 0.0;
        train.setTractionCurrentA(rampCurrentA(trainDefinition, train.getTractionCurrentA(), targetCurrentA, deltaTimeSeconds));
    }

    public static void updateConsist(TrainConsist consist, TrainEntity lead, int notch, double deltaTimeSeconds) {
        if (consist == null || lead == null) {
            return;
        }

        double availableSourceCurrentA = 0.0;
        for (TrainConsist.CarState car : consist.mutableCars()) {
            boolean collecting = hasPantographContact(car.train(), car.trainDefinition());
            if (collecting) {
                availableSourceCurrentA += Math.max(0.0, car.trainDefinition().collectorCurrentLimitA());
            }
        }

        // TODO should add a HV thing in config for other configs
        boolean linePowered = availableSourceCurrentA > 0.0;
        double totalCommandedCurrentA = 0.0;
        double[] commandedTargetsA = new double[consist.mutableCars().size()];
        for (int carIndex = 0; carIndex < consist.mutableCars().size(); carIndex++) {
            TrainConsist.CarState car = consist.mutableCars().get(carIndex);
            car.setLinePowered(linePowered);
            double targetCurrentA = linePowered ? commandedCurrentTargetA(car.trainDefinition(), notch, lead.getReverser(), car.massKg(), car.massKg()) : 0.0;
            commandedTargetsA[carIndex] = targetCurrentA;
            totalCommandedCurrentA += targetCurrentA;
        }

        double scale = totalCommandedCurrentA > availableSourceCurrentA && totalCommandedCurrentA > 1.0e-6 ? availableSourceCurrentA / totalCommandedCurrentA : 1.0;
        for (int carIndex = 0; carIndex < consist.mutableCars().size(); carIndex++) {
            TrainConsist.CarState car = consist.mutableCars().get(carIndex);
            double suppliedTargetA = commandedTargetsA[carIndex] * scale;
            car.setTractionCurrentA(rampCurrentA(car.trainDefinition(), car.tractionCurrentA(), suppliedTargetA, deltaTimeSeconds));
        }
    }

    private static double commandedCurrentTargetA(TrainDefinition trainDefinition, int notch, int reverser, double emptyMassKg, double actualMassKg) {
        if (!trainDefinition.motorized() || notch <= 0 || reverser == 0) {
            return 0.0;
        }

        TrainElectricConfig trainElectricConfig = trainDefinition.electric();
        if (trainElectricConfig == null || !trainElectricConfig.isValid()) {
            return 0.0;
        }

        return Math.max(0.0, trainElectricConfig.targetCurrentA(notch, trainDefinition.powerNotches(), emptyMassKg, actualMassKg));
    }

    private static double rampCurrentA(TrainDefinition trainDefinition, double currentA, double targetA, double deltaTimeSeconds) {
        TrainElectricConfig trainElectricConfig = trainDefinition.electric();
        if (trainElectricConfig == null || !trainElectricConfig.isValid()) {
            return 0.0;
        }

        return Math.max(0.0, trainElectricConfig.rampCurrentA(currentA, targetA, deltaTimeSeconds));
    }

    private static boolean hasPantographContact(TrainEntity train, TrainDefinition trainDefinition) {
        return trainDefinition.hasPantograph() && train.getPantographProgress() >= pantographContactProgress;
    }
}
