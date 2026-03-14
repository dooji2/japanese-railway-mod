package com.dooji.jrm.train.door;

public enum TrainDoorSide {
    LEFT,
    RIGHT,
    BOTH,
    AUTO;

    public static TrainDoorSide fromString(String raw) {
        if (raw == null) {
            return AUTO;
        }

        return switch (raw.toLowerCase()) {
            case "left" -> LEFT;
            case "right" -> RIGHT;
            case "both" -> BOTH;
            case "auto" -> AUTO;
            default -> AUTO;
        };
    }
}
