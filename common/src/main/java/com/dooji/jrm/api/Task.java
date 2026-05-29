package com.dooji.jrm.api;

import java.util.UUID;

public record Task(String type, UUID routeId, String time, Integer sidingId, int scheduledMinutes) {
}
