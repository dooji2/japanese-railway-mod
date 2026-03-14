package com.dooji.jrm.train.simulation;

import net.minecraft.util.Mth;
import java.util.Arrays;

public class BrakePipeModel {
    private static final double gasR = 287.05;
    private static final double airTempK = 293.15;
    private static final double airViscosity = 1.8e-5;
    private final int nodeCount;
    private final double pipeLengthMeters;
    private final double nodeSpacingMeters;
    private final double pipeDiameterMeters;
    private final double[] pressurePascalsByNode;
    private final double[] velocityMetersPerSecondByNode;

    public BrakePipeModel(double lengthMeters, double diameterMeters, int nodeCount, double initialKpa) {
        this.pipeLengthMeters = Math.max(0.5, lengthMeters);
        this.pipeDiameterMeters = Math.max(0.01, diameterMeters);
        this.nodeCount = Math.max(3, nodeCount);
        this.nodeSpacingMeters = this.pipeLengthMeters / (this.nodeCount - 1);
        this.pressurePascalsByNode = new double[this.nodeCount];
        this.velocityMetersPerSecondByNode = new double[this.nodeCount];
        reset(initialKpa);
    }

    public void reset(double initialKpa) {
        double initialPressurePascals = Math.max(1.0, initialKpa) * 1000.0;
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            pressurePascalsByNode[nodeIndex] = initialPressurePascals;
            velocityMetersPerSecondByNode[nodeIndex] = 0.0;
        }
    }

    public void step(double deltaTimeSeconds, double headTargetKpa) {
        double headTargetPascals = Math.max(1.0, headTargetKpa) * 1000.0;
        double safeDeltaTimeSeconds = Math.max(1.0e-4, deltaTimeSeconds);
        double speedOfSoundMetersPerSecond = Math.sqrt(gasR * airTempK);
        double maxFluidSpeedMetersPerSecond = 0.0;
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            maxFluidSpeedMetersPerSecond = Math.max(maxFluidSpeedMetersPerSecond, Math.abs(velocityMetersPerSecondByNode[nodeIndex]));
        }

        double waveSpeedMetersPerSecond = maxFluidSpeedMetersPerSecond + speedOfSoundMetersPerSecond;
        double maxStepSeconds = nodeSpacingMeters / Math.max(1.0e-4, 2.0 * waveSpeedMetersPerSecond);
        int integrationStepCount = Math.max(1, (int) Math.ceil(safeDeltaTimeSeconds / Math.max(1.0e-4, maxStepSeconds)));
        double integrationDeltaTimeSeconds = safeDeltaTimeSeconds / integrationStepCount;
        for (int stepIndex = 0; stepIndex < integrationStepCount; stepIndex++) {
            integrateStep(integrationDeltaTimeSeconds, headTargetPascals);
        }
    }

    private void integrateStep(double deltaTimeSeconds, double headTargetPascals) {
        double[] densityByNode = new double[nodeCount];
        double[] momentumByNode = new double[nodeCount];
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            densityByNode[nodeIndex] = pressurePascalsByNode[nodeIndex] / (gasR * airTempK);
            momentumByNode[nodeIndex] = densityByNode[nodeIndex] * velocityMetersPerSecondByNode[nodeIndex];
        }

        double[] nextDensityByNode = new double[nodeCount];
        double[] nextMomentumByNode = new double[nodeCount];
        nextDensityByNode[0] = headTargetPascals / (gasR * airTempK);
        nextMomentumByNode[0] = 0.0;
        nextDensityByNode[nodeCount - 1] = densityByNode[nodeCount - 1];
        nextMomentumByNode[nodeCount - 1] = momentumByNode[nodeCount - 1];

        for (int nodeIndex = 1; nodeIndex < nodeCount - 1; nodeIndex++) {
            double leftDensity = densityByNode[nodeIndex - 1];
            double centerDensity = densityByNode[nodeIndex];
            double rightDensity = densityByNode[nodeIndex + 1];

            double leftMomentum = momentumByNode[nodeIndex - 1];
            double centerMomentum = momentumByNode[nodeIndex];
            double rightMomentum = momentumByNode[nodeIndex + 1];

            double leftVelocity = leftDensity <= 1.0e-9 ? 0.0 : leftMomentum / leftDensity;
            double centerVelocity = centerDensity <= 1.0e-9 ? 0.0 : centerMomentum / centerDensity;
            double rightVelocity = rightDensity <= 1.0e-9 ? 0.0 : rightMomentum / rightDensity;

            double leftPressure = leftDensity * gasR * airTempK;
            double rightPressure = rightDensity * gasR * airTempK;

            double leftMassFlux = leftMomentum;
            double rightMassFlux = rightMomentum;
            double leftMomentumFlux = leftMomentum * leftVelocity + leftPressure;
            double rightMomentumFlux = rightMomentum * rightVelocity + rightPressure;

            double updatedDensity = 0.5 * (rightDensity + leftDensity) - (deltaTimeSeconds / (2.0 * nodeSpacingMeters)) * (rightMassFlux - leftMassFlux);
            double updatedMomentum = 0.5 * (rightMomentum + leftMomentum) - (deltaTimeSeconds / (2.0 * nodeSpacingMeters)) * (rightMomentumFlux - leftMomentumFlux);
            updatedDensity = Math.max(1.0e-6, updatedDensity);
            updatedMomentum -= frictionTerm(centerDensity, centerVelocity) * deltaTimeSeconds;

            nextDensityByNode[nodeIndex] = updatedDensity;
            nextMomentumByNode[nodeIndex] = updatedMomentum;
        }

        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            pressurePascalsByNode[nodeIndex] = Math.max(100.0, nextDensityByNode[nodeIndex] * gasR * airTempK);
            velocityMetersPerSecondByNode[nodeIndex] = nextDensityByNode[nodeIndex] <= 1.0e-9 ? 0.0 : nextMomentumByNode[nodeIndex] / nextDensityByNode[nodeIndex];
        }

        pressurePascalsByNode[0] = headTargetPascals;
        velocityMetersPerSecondByNode[0] = 0.0;
        pressurePascalsByNode[nodeCount - 1] = pressurePascalsByNode[nodeCount - 2];
        velocityMetersPerSecondByNode[nodeCount - 1] = velocityMetersPerSecondByNode[nodeCount - 2];
    }

    private double frictionTerm(double density, double flowVelocityMetersPerSecond) {
        double reynoldsNumber = Math.abs(density * flowVelocityMetersPerSecond * pipeDiameterMeters / airViscosity);
        if (reynoldsNumber < 1.0e-6) {
            return 0.0;
        }

        double frictionFactor;
        if (reynoldsNumber <= 2000.0) {
            frictionFactor = 64.0 / reynoldsNumber;
        } else if (reynoldsNumber <= 4000.0) {
            frictionFactor = 0.00276 * Math.pow(reynoldsNumber, 0.322);
        } else {
            frictionFactor = 0.316 / Math.pow(reynoldsNumber, 0.25);
        }

        double dragFactor = frictionFactor / 4.0;
        return 0.5 * dragFactor * density * flowVelocityMetersPerSecond * Math.abs(flowVelocityMetersPerSecond) / pipeDiameterMeters;
    }

    public double localKpa(double distanceMeters) {
        double progress = Mth.clamp(distanceMeters / pipeLengthMeters, 0.0, 1.0);
        double samplePosition = progress * (nodeCount - 1);
        int leftNodeIndex = Mth.clamp((int) Math.floor(samplePosition), 0, nodeCount - 2);
        double blend = samplePosition - leftNodeIndex;
        double leftPressurePascals = pressurePascalsByNode[leftNodeIndex];
        double rightPressurePascals = pressurePascalsByNode[leftNodeIndex + 1];
        return (leftPressurePascals + (rightPressurePascals - leftPressurePascals) * blend) / 1000.0;
    }

    public double headKpa() {
        return pressurePascalsByNode[0] / 1000.0;
    }

    public int nodes() {
        return nodeCount;
    }

    public double lengthMeters() {
        return pipeLengthMeters;
    }

    public double diameterMeters() {
        return pipeDiameterMeters;
    }

    public double[] pressurePaSnapshot() {
        return Arrays.copyOf(pressurePascalsByNode, pressurePascalsByNode.length);
    }

    public double[] velocitySnapshot() {
        return Arrays.copyOf(velocityMetersPerSecondByNode, velocityMetersPerSecondByNode.length);
    }

    public void applyState(double[] pressurePascalsByNodeIn, double[] velocityMetersPerSecondByNodeIn) {
        if (pressurePascalsByNodeIn == null || pressurePascalsByNodeIn.length != nodeCount) {
            return;
        }

        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            pressurePascalsByNode[nodeIndex] = Math.max(100.0, pressurePascalsByNodeIn[nodeIndex]);
        }

        if (velocityMetersPerSecondByNodeIn != null && velocityMetersPerSecondByNodeIn.length == nodeCount) {
            System.arraycopy(velocityMetersPerSecondByNodeIn, 0, velocityMetersPerSecondByNode, 0, nodeCount);
        } else {
            Arrays.fill(velocityMetersPerSecondByNode, 0.0);
        }
    }

    public static BrakePipeModel fromState(double lengthMeters, double diameterMeters, double[] pressurePascalsByNodeIn, double[] velocityMetersPerSecondByNodeIn) {
        if (pressurePascalsByNodeIn == null || pressurePascalsByNodeIn.length < 3) {
            return null;
        }

        double initialKpa = pressurePascalsByNodeIn[0] / 1000.0;
        BrakePipeModel model = new BrakePipeModel(lengthMeters, diameterMeters, pressurePascalsByNodeIn.length, initialKpa);
        model.applyState(pressurePascalsByNodeIn, velocityMetersPerSecondByNodeIn);
        return model;
    }
}
