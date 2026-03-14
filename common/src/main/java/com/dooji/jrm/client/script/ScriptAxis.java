package com.dooji.jrm.client.script;

public enum ScriptAxis {
    X,
    Y,
    Z;

    public static ScriptAxis fromString(String raw) {
        if ("y".equalsIgnoreCase(raw)) {
            return Y;
        }

        if ("z".equalsIgnoreCase(raw)) {
            return Z;
        }

        return X;
    }
}
