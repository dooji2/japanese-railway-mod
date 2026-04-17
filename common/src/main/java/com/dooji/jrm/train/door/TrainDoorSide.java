package com.dooji.jrm.train.door;

import java.util.Locale;

public enum TrainDoorSide {
    LEFT,
    RIGHT,
    BOTH,
    NONE;

    public static TrainDoorSide fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }

        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "left" -> LEFT;
            case "right" -> RIGHT;
            case "both" -> BOTH;
            case "none" -> NONE;
            default -> NONE;
        };
    }
}
