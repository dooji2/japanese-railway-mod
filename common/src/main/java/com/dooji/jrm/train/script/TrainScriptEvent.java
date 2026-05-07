package com.dooji.jrm.train.script;

public record TrainScriptEvent(String action, double hitX, double hitY, double hitZ, double delta) {
    public TrainScriptEvent {
        action = normalizeAction(action);
        if (!Double.isFinite(hitX)) {
            hitX = 0.0;
        }

        if (!Double.isFinite(hitY)) {
            hitY = 0.0;
        }

        if (!Double.isFinite(hitZ)) {
            hitZ = 0.0;
        }

        if (!Double.isFinite(delta)) {
            delta = 0.0;
        }
    }

    public static TrainScriptEvent press() {
        return new TrainScriptEvent("press", 0.0, 0.0, 0.0, 0.0);
    }

    private static String normalizeAction(String raw) {
        if (raw == null) {
            return "press";
        }

        return switch (raw.trim().toLowerCase()) {
            case "release" -> "release";
            case "scroll" -> "scroll";
            case "drag" -> "drag";
            case "hold" -> "hold";
            default -> "press";
        };
    }
}
