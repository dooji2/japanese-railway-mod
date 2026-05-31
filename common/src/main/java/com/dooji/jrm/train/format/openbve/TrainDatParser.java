package com.dooji.jrm.train.format.openbve;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.TrainAccelCurve;
import com.dooji.jrm.train.TrainMotorEntry;
import com.dooji.jrm.train.TrainMotorTable;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class TrainDatParser {
    public static Optional<TrainDatDefinition> load(ResourceManager manager, ResourceLocation path) {
        if (path == null) {
            return Optional.empty();
        }

        try {
            Resource resource = manager.getResource(path).orElse(null);
            if (resource == null) {
                return Optional.empty();
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
                return Optional.of(parse(reader));
            }
        } catch (Exception exception) {
            Constants.LOGGER.warn("Failed to parse train.dat {}", path, exception);
            return Optional.empty();
        }
    }

    private static TrainDatDefinition parse(BufferedReader reader) throws Exception {
        TrainDatVersion version = TrainDatVersion.V2_0;
        String section = "";
        boolean versionRead = false;
        List<TrainAccelCurve> accelCurves = new ArrayList<>();
        List<TrainMotorEntry> motorPowerPrimary = new ArrayList<>();
        List<TrainMotorEntry> motorPowerSecondary = new ArrayList<>();
        List<TrainMotorEntry> motorBrakePrimary = new ArrayList<>();
        List<TrainMotorEntry> motorBrakeSecondary = new ArrayList<>();
        List<Double> performance = new ArrayList<>();
        List<Double> pressure = new ArrayList<>();
        List<Double> handle = new ArrayList<>();
        List<Double> car = new ArrayList<>();
        List<Double> brake = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            String cleaned = stripComment(line).trim();
            if (cleaned.isEmpty()) {
                continue;
            }

            if (!versionRead && !cleaned.startsWith("#")) {
                String upper = cleaned.toUpperCase(Locale.ROOT);
                if (upper.startsWith("\uFEFF")) {
                    upper = upper.substring(1);
                }

                if (upper.contains("BVE12")) {
                    version = TrainDatVersion.V1_22;
                } else {
                    version = TrainDatVersion.V2_0;
                }

                versionRead = true;
                continue;
            }

            if (cleaned.startsWith("#")) {
                section = cleaned.substring(1).trim().toUpperCase(Locale.ROOT);
                continue;
            }

            switch (section) {
                case "ACCELERATION" -> {
                    double[] values = parseCsv(cleaned, 5);
                    if (values != null) {
                        double exponent = values[4];
                        if (version == TrainDatVersion.V1_22) {
                            exponent = convertExponent(values[3], values[4]);
                        }

                        accelCurves.add(new TrainAccelCurve(values[0], values[1], values[2], values[3], exponent));
                    }
                }

                case "PERFORMANCE", "DECELERATION" -> addNumber(performance, cleaned);
                case "PRESSURE" -> addNumber(pressure, cleaned);
                case "HANDLE" -> addNumber(handle, cleaned);
                case "CAR" -> addNumber(car, cleaned);
                case "BRAKE" -> addNumber(brake, cleaned);
                case "MOTOR_P1" -> addMotor(motorPowerPrimary, cleaned);
                case "MOTOR_P2" -> addMotor(motorPowerSecondary, cleaned);
                case "MOTOR_B1" -> addMotor(motorBrakePrimary, cleaned);
                case "MOTOR_B2" -> addMotor(motorBrakeSecondary, cleaned);
                default -> {
                }
            }
        }

        double serviceDecel = valueAtIndex(performance, 0, 1.0);
        double staticFriction = valueAtIndex(performance, 1, 0.35);
        double rolling = valueAtIndex(performance, 3, 0.0025);
        double aero = valueAtIndex(performance, 4, 1.1);
        int powerNotches = (int) Math.round(valueAtIndex(handle, 1, accelCurves.size()));
        int brakeNotches = (int) Math.round(valueAtIndex(handle, 2, powerNotches));
        double motorMass = valueAtIndex(car, 0, 0.0);
        int motorCars = (int) Math.round(valueAtIndex(car, 1, 1.0));
        double trailerMass = valueAtIndex(car, 2, 0.0);
        int trailerCars = (int) Math.round(valueAtIndex(car, 3, 0.0));
        int brakeType = (int) Math.round(valueAtIndex(brake, 0, 0.0));
        int brakeControlSystem = (int) Math.round(valueAtIndex(brake, 1, 0.0));
        double brakeControlSpeedKmh = valueAtIndex(brake, 2, 0.0);

        TrainPressureConfig pressureCfg = new TrainPressureConfig(valueAtIndex(pressure, 0, 500.0), valueAtIndex(pressure, 1, 500.0), valueAtIndex(pressure, 2, 690.0), valueAtIndex(pressure, 3, 780.0), valueAtIndex(pressure, 4, 490.0));
        TrainMotorTable motorTable = new TrainMotorTable(
                List.copyOf(motorPowerPrimary),
                List.copyOf(motorPowerSecondary),
                List.copyOf(motorBrakePrimary),
                List.copyOf(motorBrakeSecondary)
        );
        
        return new TrainDatDefinition(
                List.copyOf(accelCurves), serviceDecel, rolling,
                aero, staticFriction, powerNotches, brakeNotches, motorMass,
                motorCars, trailerMass, trailerCars, pressureCfg,
                motorTable, brakeType, brakeControlSystem, brakeControlSpeedKmh
        );
    }

    private static String stripComment(String line) {
        int commentIndex = line.indexOf(';');
        return commentIndex >= 0 ? line.substring(0, commentIndex) : line;
    }

    private static void addNumber(List<Double> values, String numberText) {
        try {
            values.add(Double.parseDouble(numberText.trim()));
        } catch (NumberFormatException ignored) {
        }
    }

    private static void addMotor(List<TrainMotorEntry> entries, String motorText) {
        double[] values = parseCsv(motorText, 3);
        if (values == null) {
            return;
        }

        int index = (int) Math.round(values[0]);
        float pitch = (float) values[1];
        float volume = (float) values[2];
        entries.add(new TrainMotorEntry(index, pitch, volume));
    }

    private static double[] parseCsv(String csvText, int expectedValueCount) {
        String[] parts = csvText.split(",");
        if (parts.length < expectedValueCount) {
            return null;
        }

        double[] values = new double[expectedValueCount];
        for (int i = 0; i < expectedValueCount; i++) {
            try {
                values[i] = Double.parseDouble(parts[i].trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }

        return values;
    }

    private static double valueAtIndex(List<Double> values, int index, double fallbackValue) {
        if (index < 0 || index >= values.size()) {
            return fallbackValue;
        }

        return values.get(index);
    }

    private static double convertExponent(double transitionSpeedKmh, double legacyExponent) {
        double conversionLog = Math.log(9.0 / 4.0);
        if (legacyExponent <= 0.0 || transitionSpeedKmh <= 0.0) {
            return 1.0;
        }

        double convertedExponent = 1.0 - transitionSpeedKmh * Math.log(legacyExponent) / conversionLog;
        return Math.min(convertedExponent, 4.0);
    }
}
