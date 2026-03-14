package com.dooji.jrm.train.script;

public enum TrainScriptTarget {
    BODY,
    BOGIE;

    public static TrainScriptTarget fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return BODY;
        }

        if ("bogie".equalsIgnoreCase(raw)) {
            return BOGIE;
        }

        return BODY;
    }
}
