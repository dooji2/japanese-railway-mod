package com.dooji.jrm.train.safety.ats;

import java.util.Locale;

public enum TrainAtsType {
    ATS_P,
    ATS_S;

    public static TrainAtsType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return ATS_P;
        }

        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace("-", "_");
        if ("ATS_S".equals(normalized) || "ATSS".equals(normalized)) {
            return ATS_S;
        }

        if ("ATS_P".equals(normalized) || "ATSP".equals(normalized)) {
            return ATS_P;
        }
        
        return ATS_P;
    }
}
