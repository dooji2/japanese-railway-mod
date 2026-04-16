package com.dooji.jrm.client.script;

public record ScriptValue(Double number, String text, Object object) {
    public static ScriptValue number(double value) {
        return new ScriptValue(value, null, null);
    }

    public static ScriptValue text(String value) {
        return new ScriptValue(null, value == null ? "" : value, null);
    }

    public static ScriptValue object(Object value) {
        return new ScriptValue(null, null, value);
    }

    public static ScriptValue of(Object value) {
        if (value == null) {
            return new ScriptValue(null, null, null);
        }

        if (value instanceof ScriptValue scriptValue) {
            return scriptValue;
        }

        if (value instanceof Number number) {
            return number(number.doubleValue());
        }

        if (value instanceof CharSequence charSequence) {
            return text(charSequence.toString());
        }

        if (value instanceof Character character) {
            return text(character.toString());
        }

        if (value instanceof Boolean bool) {
            return number(bool ? 1.0 : 0.0);
        }

        return object(value);
    }

    public static ScriptValue zero() {
        return number(0.0);
    }

    public double asNumber() {
        if (number != null) {
            return number;
        }

        if (text == null || text.isBlank()) {
            if (object instanceof Number number) {
                return number.doubleValue();
            }

            if (object instanceof Boolean bool) {
                return bool ? 1.0 : 0.0;
            }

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
            if (object == null) {
                return "";
            }

            return object.toString();
        }

        if (number == Math.rint(number)) {
            return Long.toString(Math.round(number));
        }

        return Double.toString(number);
    }
}
