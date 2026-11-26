package com.dooji.jrm.train;

import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.script.TrainScriptDefinition;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.walk.TrainCollisionArea;
import net.minecraft.resources.ResourceLocation;
import java.util.List;

public record TrainDefinition(
        ResourceLocation id, String displayName, double bogieSpacing, double frontBogieOffset, double rearBogieOffset,
        float bodyLength, float bodyWidth, float bodyHeight, float bogieLength,
        float bogieWidth, float bogieHeight, float trackHeightOffset,
        double maxSpeedKmh, double accelerationKmhPerSec, double mass, double serviceBrakeDecelKmhPerSec,
        double emergencyBrakeDecelKmhPerSec, int powerNotches, int brakeNotches, int brakeType,
        int brakeControlSystem, double brakeControlSpeedKmh, double staticFriction, double rollingResistance, double rollingResistancePerKmh, double aeroDrag, double dragAreaPerMeter,
        TrainPressureConfig pressure,
        TrainMotorTable motorTable, List<TrainAccelCurve> accelCurves, List<TrainAccelCurve> decelCurves, ResourceLocation soundConfig, TrainDoorConfig doors,
        List<TrainSeatDefinition> seats, List<String> interiorLights, List<TrainScriptDefinition> scripts, double carLengthMeters,
        double carMassKg, double couplerFrontOffset, double couplerRearOffset, double brakeForcePerKpaN,
        double brakeEfficiency, double maxBrakeForcePerCarN, double bcVolumeM3,
        double mrVolumeM3, double applyPortAreaM2, double releasePortAreaM2, double emergencyPortAreaM2,
        double dischargeCoeff, double emergencyBpDropRateKpaPerS, double emergencyBpAbsoluteKpa, double lapDeadbandKpa,
        TrainAtsType atsType, TrainAtsPConfig atsPConfig, TrainElectricConfig electric,
        boolean motorized, boolean hasPantograph, double pantographZPos, double collectorCurrentLimitA,
        boolean hasCompressor, TrainSuspensionConfig suspension, double suspensionPivotY, double suspensionPivotZ,
        List<TrainCabCamera> cabCameras, TrainCollisionArea collisionArea
) {
    public TrainDefinition {
        if (seats == null) {
            seats = List.of();
        }

        if (accelCurves == null) {
            accelCurves = List.of();
        }

        if (motorTable == null) {
            motorTable = new TrainMotorTable(List.of(), List.of(), List.of(), List.of());
        }

        if (pressure == null) {
            pressure = new TrainPressureConfig(500.0, 500.0, 690.0, 780.0, 490.0);
        }

        if (brakeType < 0 || brakeType > 2) {
            brakeType = 0;
        }

        if (brakeControlSystem < 0 || brakeControlSystem > 2) {
            brakeControlSystem = 0;
        }

        if (!Double.isFinite(brakeControlSpeedKmh) || brakeControlSpeedKmh < 0.0) {
            brakeControlSpeedKmh = 0.0;
        }

        if (!Double.isFinite(staticFriction) || staticFriction <= 0.0) {
            staticFriction = 0.35;
        }

        if (doors == null) {
            doors = new TrainDoorConfig(0.0, 0.0, 0.0, 0.0, 0.0, List.of());
        }

        if (interiorLights == null) {
            interiorLights = List.of();
        }

        if (scripts == null) {
            scripts = List.of();
        }

        if (cabCameras == null) {
            cabCameras = List.of();
        }

        if (collisionArea == null) {
            collisionArea = TrainCollisionArea.EMPTY;
        }

        if (!Float.isFinite(trackHeightOffset)) {
            trackHeightOffset = bogieHeight;
        }

        if (!Double.isFinite(carLengthMeters) || carLengthMeters <= 0.0) {
            carLengthMeters = bodyLength;
        }

        if (!Double.isFinite(carMassKg) || carMassKg <= 0.0) {
            carMassKg = mass * 1000.0;
        }

        if (!Double.isFinite(couplerFrontOffset) || couplerFrontOffset == 0.0) {
            couplerFrontOffset = 10.02;
        }

        if (!Double.isFinite(couplerRearOffset) || couplerRearOffset == 0.0) {
            couplerRearOffset = -10.02;
        }

        if (!Double.isFinite(brakeForcePerKpaN)) {
            brakeForcePerKpaN = 0.0;
        }

        if (!Double.isFinite(brakeEfficiency) || brakeEfficiency <= 0.0) {
            brakeEfficiency = 1.0;
        }

        if (!Double.isFinite(maxBrakeForcePerCarN)) {
            maxBrakeForcePerCarN = 0.0;
        }

        if (!Double.isFinite(collectorCurrentLimitA) || collectorCurrentLimitA < 0.0) {
            collectorCurrentLimitA = 0.0;
        }

        if (collectorCurrentLimitA <= 0.0 && hasPantograph && electric != null && electric.isValid()) {
            collectorCurrentLimitA = electric.currentLimitA(carMassKg, carMassKg);
        }

        if (!Double.isFinite(bcVolumeM3) || bcVolumeM3 <= 0.0) {
            bcVolumeM3 = 0.03;
        }

        if (!Double.isFinite(mrVolumeM3) || mrVolumeM3 <= 0.0) {
            mrVolumeM3 = 0.25;
        }

        if (!Double.isFinite(applyPortAreaM2) || applyPortAreaM2 <= 0.0) {
            applyPortAreaM2 = 5.0e-4;
        }

        if (!Double.isFinite(releasePortAreaM2) || releasePortAreaM2 <= 0.0) {
            releasePortAreaM2 = 5.0e-4;
        }

        if (!Double.isFinite(emergencyPortAreaM2) || emergencyPortAreaM2 <= 0.0) {
            emergencyPortAreaM2 = 1.0e-3;
        }

        if (!Double.isFinite(dischargeCoeff) || dischargeCoeff <= 0.0) {
            dischargeCoeff = 0.7;
        }

        if (!Double.isFinite(emergencyBpDropRateKpaPerS) || emergencyBpDropRateKpaPerS <= 0.0) {
            emergencyBpDropRateKpaPerS = 50.0;
        }

        if (!Double.isFinite(emergencyBpAbsoluteKpa) || emergencyBpAbsoluteKpa <= 0.0) {
            emergencyBpAbsoluteKpa = 300.0;
        }

        if (!Double.isFinite(lapDeadbandKpa) || lapDeadbandKpa <= 0.0) {
            lapDeadbandKpa = 5.0;
        }

        if (atsType == null) {
            atsType = TrainAtsType.ATS_P;
        }

        if (atsPConfig == null) {
            atsPConfig = new TrainAtsPConfig(serviceBrakeDecelKmhPerSec, 30.0, 2.0, 0.8, 1.0, 0.5);
        }

        if (suspension == null) {
            suspension = TrainSuspensionConfig.defaults();
        }

        if (!Double.isFinite(suspensionPivotY)) {
            suspensionPivotY = bodyHeight * 0.45;
        }

        if (!Double.isFinite(suspensionPivotZ)) {
            suspensionPivotZ = 0.0;
        }
    }

    public double coupledLength() {
        return couplerFrontOffset - couplerRearOffset;
    }

    public double resolvedFrontOffset() {
        if (frontBogieOffset != 0.0 || rearBogieOffset != 0.0) {
            return bodyLength * 0.5 - frontBogieOffset;
        }

        double inset = Math.max(0.0, (bodyLength - bogieSpacing) * 0.5);
        return bodyLength * 0.5 - inset;
    }

    public double resolvedRearOffset() {
        if (frontBogieOffset != 0.0 || rearBogieOffset != 0.0) {
            return -bodyLength * 0.5 + rearBogieOffset;
        }

        double inset = Math.max(0.0, (bodyLength - bogieSpacing) * 0.5);
        return -bodyLength * 0.5 + inset;
    }

    public double bodyCenterProgress() {
        double rearOffset = resolvedRearOffset();
        double spacing = resolvedFrontOffset() - rearOffset;
        return spacing > 0.0 && Double.isFinite(spacing) ? -rearOffset / spacing : 0.5;
    }

    public double accelForNotch(int notch, double speedKmh) {
        if (notch <= 0) {
            return 0.0;
        }

        if (accelCurves.isEmpty()) {
            int maxNotch = Math.max(1, powerNotches);
            return accelerationKmhPerSec * Math.min(notch, maxNotch);
        }

        int index = Math.min(accelCurves.size() - 1, Math.max(0, notch - 1));
        return accelAtSpeed(accelCurves.get(index), speedKmh);
    }

    public double brakeRatioForNotch(int notch, double speedKmh) {
        if (decelCurves.isEmpty()) {
            return Math.min(1.0, Math.abs(notch) / (double) Math.max(1, brakeNotches));
        }

        int maxNotch = Math.min(decelCurves.size(), brakeNotches);
        int index = Math.min(maxNotch - 1, Math.abs(notch) - 1);
        return Math.clamp(accelAtSpeed(decelCurves.get(index), speedKmh) / serviceBrakeDecelKmhPerSec, 0.0, 1.0);
    }

    public double emergencyBrakeDecel(double speedKmh) {
        return decelCurves.size() > brakeNotches ? accelAtSpeed(decelCurves.get(brakeNotches), speedKmh) : emergencyBrakeDecelKmhPerSec;
    }

    private static double accelAtSpeed(TrainAccelCurve curve, double speedKmh) {
        double transitionSpeed1Kmh = Math.max(1.0e-6, curve.v1());
        double transitionSpeed2Kmh = Math.max(transitionSpeed1Kmh, curve.v2());
        double speed = Math.max(0.0, speedKmh);
        if (speed <= 0.0) {
            return curve.a0();
        }

        if (speed < transitionSpeed1Kmh) {
            return curve.a0() + (curve.a1() - curve.a0()) * (speed / transitionSpeed1Kmh);
        }

        if (speed < transitionSpeed2Kmh) {
            return transitionSpeed1Kmh * curve.a1() / speed;
        }

        double exponent = Math.max(0.1, curve.exponent());
        return transitionSpeed1Kmh * curve.a1() * Math.pow(transitionSpeed2Kmh, exponent - 1.0) / Math.pow(speed, exponent);
    }

    public double maxAccelKmhPerSec() {
        if (!motorized) {
            return 0.0;
        }

        if (electric != null && electric.isValid() && (!electric.useAccelCurves() || accelCurves.isEmpty())) {
            double massKg = carMassKg > 0.0 ? carMassKg : mass * 1000.0;
            double current = electric.currentLimitA(carMassKg, carMassKg);
            double force = electric.maxForceN(0.0, current);
            return massKg > 0.0 ? (force / massKg) * 3.6 : 0.0;
        }

        if (accelCurves.isEmpty()) {
            return accelerationKmhPerSec * Math.max(1, powerNotches);
        }

        double max = 0.0;
        for (TrainAccelCurve curve : accelCurves) {
            max = Math.max(max, Math.max(curve.a0(), curve.a1()));
        }
        
        return max;
    }
}
