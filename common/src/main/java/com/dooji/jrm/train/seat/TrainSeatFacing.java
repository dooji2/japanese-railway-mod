package com.dooji.jrm.train.seat;

import java.util.Locale;

public enum TrainSeatFacing {
    FRONT,
    BACK,
    LEFT,
    RIGHT;

    public static TrainSeatFacing fromString(String raw) {
        if (raw == null) {
            return FRONT;
        }

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if ("back".equals(normalized)) {
            return BACK;
        }

        if ("left".equals(normalized)) {
            return LEFT;
        }

        if ("right".equals(normalized)) {
            return RIGHT;
        }

        return FRONT;
    }
}
