package com.dooji.jrm.train.door;

public enum TrainDoorSide {
    LEFT,
    RIGHT,
    BOTH,
    NONE;

    public static TrainDoorSide fromString(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Door side is required");
        }

        return switch (raw.trim().toLowerCase()) {
            case "left" -> LEFT;
            case "right" -> RIGHT;
            case "both" -> BOTH;
            case "none", "auto" -> NONE;
            default -> throw new IllegalArgumentException("Unknown door side: " + raw);
        };
    }
}
