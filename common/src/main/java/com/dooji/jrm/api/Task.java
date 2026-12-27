package com.dooji.jrm.api;

import java.util.UUID;

public record Task(String type, UUID routeId, String time, Integer sidingId, int scheduledMinutes, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
}
