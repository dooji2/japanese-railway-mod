package com.dooji.jrm.train.simulation;

import net.minecraft.util.Mth;
import java.util.Arrays;

public class BrakePipeModel {
    private static final double gasR = 287.05;
    private static final double airTempK = 293.15;
    private static final double airViscosity = 1.8e-5;
    private static final double cfl = 0.45;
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
        double initialPressurePascals = Math.max(0.0, initialKpa) * 1000.0;
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            pressurePascalsByNode[nodeIndex] = initialPressurePascals;
            velocityMetersPerSecondByNode[nodeIndex] = 0.0;
        }
    }

    public void step(double deltaTimeSeconds, double headTargetKpa) {
        double headTargetPascals = Math.max(0.0, headTargetKpa) * 1000.0;
        double safeDeltaTimeSeconds = Math.max(1.0e-4, deltaTimeSeconds);
        double speedOfSoundMetersPerSecond = Math.sqrt(gasR * airTempK);
        double maxFluidSpeedMetersPerSecond = 0.0;
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            double velocity = velocityMetersPerSecondByNode[nodeIndex];
            if (Double.isFinite(velocity)) {
                maxFluidSpeedMetersPerSecond = Math.max(maxFluidSpeedMetersPerSecond, Math.abs(velocity));
            }
        }

        double waveSpeedMetersPerSecond = speedOfSoundMetersPerSecond + maxFluidSpeedMetersPerSecond;
        double maxStepSeconds = cfl * nodeSpacingMeters / Math.max(1.0e-4, waveSpeedMetersPerSecond);
        int integrationStepCount = Math.max(1, (int) Math.ceil(safeDeltaTimeSeconds / Math.max(1.0e-4, maxStepSeconds)));
        double integrationDeltaTimeSeconds = safeDeltaTimeSeconds / integrationStepCount;
        for (int stepIndex = 0; stepIndex < integrationStepCount; stepIndex++) {
            integrateStep(integrationDeltaTimeSeconds, headTargetPascals);
        }
    }

    private void integrateStep(double deltaTimeSeconds, double headTargetPascals) {
        double gasConstantTimesTemperature = gasR * airTempK;
        double speedOfSoundMetersPerSecond = Math.sqrt(gasConstantTimesTemperature);
        double atmosphericPressurePa = PneumaticReservoir.atmosphericPressurePa;
        double minimumDensity = atmosphericPressurePa / gasConstantTimesTemperature;
        double[] densityByNode = new double[nodeCount];
        double[] momentumByNode = new double[nodeCount];
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            double gaugePressurePa = pressurePascalsByNode[nodeIndex];
            if (!Double.isFinite(gaugePressurePa)) {
                gaugePressurePa = headTargetPascals;
            }

            double absolutePressurePa = atmosphericPressurePa + Math.max(0.0, gaugePressurePa);
            double density = Math.max(minimumDensity, absolutePressurePa / gasConstantTimesTemperature);
            double velocity = velocityMetersPerSecondByNode[nodeIndex];
            if (!Double.isFinite(velocity)) {
                velocity = 0.0;
            }

            densityByNode[nodeIndex] = density;
            momentumByNode[nodeIndex] = density * velocity;
        }

        densityByNode[0] = Math.max(minimumDensity, (atmosphericPressurePa + headTargetPascals) / gasConstantTimesTemperature);
        momentumByNode[0] = 0.0;

        double[] massFluxByFace = new double[nodeCount + 1];
        double[] momentumFluxByFace = new double[nodeCount + 1];
        for (int faceIndex = 0; faceIndex <= nodeCount; faceIndex++) {
            double leftDensity;
            double leftMomentum;
            double rightDensity;
            double rightMomentum;

            if (faceIndex == 0) {
                leftDensity = Math.max(minimumDensity, (atmosphericPressurePa + headTargetPascals) / gasConstantTimesTemperature);
                leftMomentum = 0.0;
                rightDensity = densityByNode[0];
                rightMomentum = momentumByNode[0];
            } else if (faceIndex == nodeCount) {
                leftDensity = densityByNode[nodeCount - 1];
                leftMomentum = momentumByNode[nodeCount - 1];
                rightDensity = leftDensity;
                rightMomentum = -leftMomentum;
            } else {
                leftDensity = densityByNode[faceIndex - 1];
                leftMomentum = momentumByNode[faceIndex - 1];
                rightDensity = densityByNode[faceIndex];
                rightMomentum = momentumByNode[faceIndex];
            }

            double leftVelocity = leftMomentum / leftDensity;
            double rightVelocity = rightMomentum / rightDensity;
            double leftPressurePa = leftDensity * gasConstantTimesTemperature;
            double rightPressurePa = rightDensity * gasConstantTimesTemperature;
            double leftMassFlux = leftMomentum;
            double rightMassFlux = rightMomentum;
            double leftMomentumFlux = leftMomentum * leftVelocity + leftPressurePa;
            double rightMomentumFlux = rightMomentum * rightVelocity + rightPressurePa;
            double signalSpeed = Math.max(Math.abs(leftVelocity), Math.abs(rightVelocity)) + speedOfSoundMetersPerSecond;

            massFluxByFace[faceIndex] = 0.5 * (leftMassFlux + rightMassFlux) - 0.5 * signalSpeed * (rightDensity - leftDensity);
            momentumFluxByFace[faceIndex] = 0.5 * (leftMomentumFlux + rightMomentumFlux) - 0.5 * signalSpeed * (rightMomentum - leftMomentum);
        }

        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            double nextDensity = densityByNode[nodeIndex] - (deltaTimeSeconds / nodeSpacingMeters) * (massFluxByFace[nodeIndex + 1] - massFluxByFace[nodeIndex]);
            double nextMomentum = momentumByNode[nodeIndex] - (deltaTimeSeconds / nodeSpacingMeters) * (momentumFluxByFace[nodeIndex + 1] - momentumFluxByFace[nodeIndex]);
            nextDensity = Math.max(minimumDensity, nextDensity);

            double velocity = nextMomentum / nextDensity;
            if (!Double.isFinite(velocity)) {
                velocity = 0.0;
            }

            double reynoldsNumber = Math.abs(nextDensity * velocity * pipeDiameterMeters / airViscosity);
            if (reynoldsNumber > 1.0e-6) {
                double frictionFactor;
                if (reynoldsNumber <= 2000.0) {
                    frictionFactor = 64.0 / reynoldsNumber;
                } else {
                    frictionFactor = 0.3164 / Math.pow(reynoldsNumber, 0.25);
                    if (reynoldsNumber < 4000.0) {
                        double laminar = 64.0 / reynoldsNumber;
                        double blend = (reynoldsNumber - 2000.0) / 2000.0;
                        frictionFactor = laminar + (frictionFactor - laminar) * blend;
                    }
                }

                nextMomentum -= frictionFactor * nextDensity * velocity * Math.abs(velocity) * deltaTimeSeconds / (2.0 * pipeDiameterMeters);
            }

            velocity = nextMomentum / nextDensity;
            if (!Double.isFinite(velocity)) {
                velocity = 0.0;
            }

            velocity = Mth.clamp(velocity, -speedOfSoundMetersPerSecond, speedOfSoundMetersPerSecond);
            double absolutePressurePa = nextDensity * gasConstantTimesTemperature;
            pressurePascalsByNode[nodeIndex] = Math.max(0.0, absolutePressurePa - atmosphericPressurePa);
            velocityMetersPerSecondByNode[nodeIndex] = velocity;
        }

        pressurePascalsByNode[0] = headTargetPascals;
        velocityMetersPerSecondByNode[0] = 0.0;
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

    public void applyState(double[] pressurePa, double[] velocityMps) {
        if (pressurePa == null || pressurePa.length != nodeCount) {
            return;
        }

        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
            pressurePascalsByNode[nodeIndex] = Math.max(0.0, pressurePa[nodeIndex]);
        }

        if (velocityMps != null && velocityMps.length == nodeCount) {
            System.arraycopy(velocityMps, 0, velocityMetersPerSecondByNode, 0, nodeCount);
        } else {
            Arrays.fill(velocityMetersPerSecondByNode, 0.0);
        }
    }

    public static BrakePipeModel fromState(double lengthMeters, double diameterMeters, double[] pressurePa, double[] velocityMps) {
        if (pressurePa == null || pressurePa.length < 3) {
            return null;
        }

        double initialKpa = pressurePa[0] / 1000.0;
        BrakePipeModel model = new BrakePipeModel(lengthMeters, diameterMeters, pressurePa.length, initialKpa);
        model.applyState(pressurePa, velocityMps);
        return model;
    }
}
