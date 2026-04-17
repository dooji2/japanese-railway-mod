package com.dooji.jrm.train.seat;

public enum TrainSeatType {
    DRIVER,
    PASSENGER;

    public static TrainSeatType fromString(String raw) {
        if (raw == null) {
            return PASSENGER;
        }

        return "driver".equalsIgnoreCase(raw.trim()) ? DRIVER : PASSENGER;
    }

    public boolean isDriver() {
        return this == DRIVER;
    }
}
