package com.dooji.jrm.train;

import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.walk.TrainCollisionArea;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

final class TrainDefaultDefinition {
    private TrainDefaultDefinition() {
    }

    static TrainDefinition create(ResourceLocation trainId, boolean motorized) {
        List<TrainMotorEntry> motorP1 = parseMotorEntries(TrainDefaultMotorP1Data.DATA);
        List<TrainMotorEntry> motorP2 = parseMotorEntries(TrainDefaultMotorP2Data.DATA);
        List<TrainMotorEntry> motorB1 = List.copyOf(motorP1.subList(1, motorP1.size()));
        List<TrainMotorEntry> motorB2 = parseMotorEntries(TrainDefaultMotorB2Data.DATA);

        double serviceBrakeDecelKmhPerSec = 3.0;
        double emergencyBrakeDecelKmhPerSec = 3.5;
        double carMassKg = 30600.0;
        double brakeForcePerKpaN = 0.0;
        double maxBrakeForcePerCarN = 0.0;

        return new TrainDefinition(
                trainId, trainId.toString(), 14.14726, 2.9, 2.9,
                19.94726f, 2.825f, 3.190002f, 3.64f,
                1.80214f, 1.07432f, 0.32432f,
                100.0, 2.0, 30.6, serviceBrakeDecelKmhPerSec,
                emergencyBrakeDecelKmhPerSec, 4, 8, 0, 1, 10.0,
                0.35, 0.0025, 1.2, new TrainPressureConfig(500.0, 500.0, 730.0, 830.0, 672.5),
                new TrainMotorTable(motorP1, motorP2, motorB1, motorB2), parseAccelCurves(TrainDefaultAccelCurveData.DATA),
                null, defaultDoors(),
                defaultSeats(), List.of(), List.of(), 19.5,
                carMassKg, 10.02, -10.02, brakeForcePerKpaN,
                1.0, maxBrakeForcePerCarN, 0.032,
                0.3, 7.0e-5, 1.0e-4, 2.0e-4,
                0.72, 120.0, 300.0, 4.0,
                TrainAtsType.ATS_P, new TrainAtsPConfig(3.0, 30.0, 2.0, 0.8, 1.0, 0.5),
                new TrainElectricConfig(1500.0, 100.0, 300.0, 1860.0, 5.6, 0.43, 4, 300.0, 0.0, 0.0, 0.0, 0.9, List.of(80.0, 158.0, 231.0, 300.0, 300.0), 200.0, 400.0),
                motorized, motorized, motorized ? 6.75 : 0.0, motorized ? 300.0 : 0.0,
                motorized, TrainSuspensionConfig.defaults(), 3.190002 * 0.45, 0.0,
                List.of(), TrainCollisionArea.EMPTY
        );
    }

    private static List<TrainAccelCurve> parseAccelCurves(String data) {
        List<TrainAccelCurve> curves = new ArrayList<>();
        for (String line : data.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split(",");
            if (parts.length < 5) {
                continue;
            }

            curves.add(new TrainAccelCurve(
                    Double.parseDouble(parts[0].trim()),
                    Double.parseDouble(parts[1].trim()),
                    Double.parseDouble(parts[2].trim()),
                    Double.parseDouble(parts[3].trim()),
                    Double.parseDouble(parts[4].trim())
            ));
        }

        return List.copyOf(curves);
    }

    private static List<TrainMotorEntry> parseMotorEntries(String data) {
        List<TrainMotorEntry> entries = new ArrayList<>();
        for (String line : data.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split(",");
            if (parts.length < 3) {
                continue;
            }

            entries.add(new TrainMotorEntry(
                    Integer.parseInt(parts[0].trim()),
                    Float.parseFloat(parts[1].trim()),
                    Float.parseFloat(parts[2].trim())
            ));
        }

        return List.copyOf(entries);
    }

    private static TrainDoorConfig defaultDoors() {
        return new TrainDoorConfig(
                0.65, 1.0, 0.0, 2.0, 2.0,
                List.of(
                        new TrainDoorPart("left_1", TrainDoorSide.LEFT, TrainDoorAxis.Z, 0.65, 1.0, List.of("door_L_1", "door_L_2")),
                        new TrainDoorPart("left_2", TrainDoorSide.LEFT, TrainDoorAxis.Z, 0.65, 1.0, List.of("door_L_3", "door_L_4")),
                        new TrainDoorPart("left_3", TrainDoorSide.LEFT, TrainDoorAxis.Z, 0.65, 1.0, List.of("door_L_5", "door_L_6")),
                        new TrainDoorPart("left_4", TrainDoorSide.LEFT, TrainDoorAxis.Z, 0.65, 1.0, List.of("door_L_7", "door_L_8")),
                        new TrainDoorPart("right_1", TrainDoorSide.RIGHT, TrainDoorAxis.Z, 0.65, -1.0, List.of("door_R_1", "door_R_2")),
                        new TrainDoorPart("right_2", TrainDoorSide.RIGHT, TrainDoorAxis.Z, 0.65, -1.0, List.of("door_R_3", "door_R_4")),
                        new TrainDoorPart("right_3", TrainDoorSide.RIGHT, TrainDoorAxis.Z, 0.65, -1.0, List.of("door_R_5", "door_R_6")),
                        new TrainDoorPart("right_4", TrainDoorSide.RIGHT, TrainDoorAxis.Z, 0.65, -1.0, List.of("door_R_7", "door_R_8"))
                )
        );
    }

    private static List<TrainSeatDefinition> defaultSeats() {
        return List.of(
                new TrainSeatDefinition(TrainSeatType.DRIVER, TrainSeatFacing.FRONT, 0.5, 0.85, 9.0),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -5.9729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -5.3729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -4.7729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -4.1729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -3.5729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -1.2029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -0.6029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -0.0029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 0.5971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 1.1971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 3.5571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 4.1571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 4.7571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 5.3571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, 5.9571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -8.5271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.85, -9.1271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -5.9729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -5.3729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -4.7729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -4.1729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -3.5729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -1.2029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -0.6029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -0.0029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 0.5971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 1.1971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 3.5571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 4.1571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 4.7571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 5.3571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, 5.9571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -8.5271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.85, -9.1271)
        );
    }
}
