package com.dooji.jrm.train.script;

public enum TrainScriptAccess {
    OUTSIDE,
    INSIDE,
    DRIVER;

    public static TrainScriptAccess fromString(String raw) {
        if (raw == null) {
            return OUTSIDE;
        }

        return switch (raw.trim().toLowerCase()) {
            case "inside" -> INSIDE;
            case "driver", "cab" -> DRIVER;
            default -> OUTSIDE;
        };
    }
}
