package com.dooji.jrm.api;

import java.util.List;
import java.util.UUID;

public record Service(
        UUID consistId,
        List<Task> tasks,
        List<Target> targets,
        boolean enabled,
        boolean manualSchedule,
        boolean loop,
        String operationNumber,
        String type,
        String name,
        int backgroundColor,
        int textColor,
        int currentTarget,
        boolean dwelling,
        long dwellTicksRemaining,
        long delayTicks
) {
}
