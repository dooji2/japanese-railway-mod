package com.dooji.jrm.train.door;

public enum TrainDoorAxis {
    X,
    Y,
    Z;

    public static TrainDoorAxis fromString(String raw) {
        if (raw == null) {
            return X;
        }

        return switch (raw.toLowerCase()) {
            case "y" -> Y;
            case "z" -> Z;
            default -> X;
        };
    }
}
