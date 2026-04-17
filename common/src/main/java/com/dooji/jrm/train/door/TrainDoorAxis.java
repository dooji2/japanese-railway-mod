package com.dooji.jrm.train.door;

import java.util.Locale;

public enum TrainDoorAxis {
    X,
    Y,
    Z;

    public static TrainDoorAxis fromString(String raw) {
        if (raw == null) {
            return X;
        }

        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "y" -> Y;
            case "z" -> Z;
            default -> X;
        };
    }
}
