package com.dooji.jrm.client.script;

public record ScriptValue(Double number, String text) {
    public static ScriptValue number(double value) {
        return new ScriptValue(value, null);
    }

    public static ScriptValue text(String value) {
        return new ScriptValue(null, value == null ? "" : value);
    }

    public static ScriptValue zero() {
        return number(0.0);
    }

    public double asNumber() {
        if (number != null) {
            return number;
        }

        if (text == null || text.isBlank()) {
            return 0.0;
        }

        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException ignoredException) {
            return 0.0;
        }
    }

    public String asText() {
        if (text != null) {
            return text;
        }

        if (number == null) {
            return "";
        }

        if (number == Math.rint(number)) {
            return Long.toString(Math.round(number));
        }

        return Double.toString(number);
    }
}
