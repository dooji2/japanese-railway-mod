package com.dooji.jrm.scenario;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import net.minecraft.server.level.ServerLevel;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

final class ScenarioTrainScheduling {
    static final double normalCruiseFactor = 0.85;
    static final double recoveryCruiseFactor = 1.00;
    static final long fullLegPenaltyTicks = 320L;
    static final long activeLegPenaltyTicks = 160L;

    private ScenarioTrainScheduling() {
    }

    static double scheduledCruiseKmh(TrainEntity train) {
        double maxSpeedKmh = train != null ? train.getDefinition().maxSpeedKmh() : ScenarioTrainAiRuntime.unlimitedCruiseSpeedKmh;
        return Math.max(1.0, Math.min(maxSpeedKmh, ScenarioTrainAiRuntime.unlimitedCruiseSpeedKmh) * normalCruiseFactor - 1.5);
    }

    static double cruiseKmh(TrainEntity train, boolean recovering) {
        if (train == null) {
            double fallbackLimit = ScenarioTrainAiRuntime.unlimitedCruiseSpeedKmh;
            return Math.max(1.0, fallbackLimit * (recovering ? recoveryCruiseFactor : normalCruiseFactor));
        }

        double maxSpeedKmh = Math.max(1.0, train.getDefinition().maxSpeedKmh());
        int currentSpeedLimit = train.ats().getCurrentSpeedLimit();
        double lineLimitKmh = currentSpeedLimit > 0
                ? Math.min(maxSpeedKmh, currentSpeedLimit)
                : Math.min(maxSpeedKmh, ScenarioTrainAiRuntime.unlimitedCruiseSpeedKmh);
        double factor = recovering ? recoveryCruiseFactor : normalCruiseFactor;
        double targetKmh = Math.max(0.0, lineLimitKmh * factor - 1.5);
        return Math.max(1.0, Math.min(maxSpeedKmh, targetKmh));
    }

    static long scheduledDwellTicks(PlatformMarker platformMarker) {
        int dwellSeconds = platformMarker != null ? platformMarker.dwellSeconds() : ScenarioPlatformMarkerRegistry.defaultDwellSeconds();
        return Math.max(0L, dwellSeconds) * 20L;
    }

    static long trimmedDwellTicks(PlatformMarker platformMarker, long delayTicks) {
        long scheduledDwellTicks = scheduledDwellTicks(platformMarker);
        if (delayTicks <= 0L) {
            return scheduledDwellTicks;
        }

        int minDwellSeconds = platformMarker != null ? platformMarker.minDwellSeconds() : ScenarioPlatformMarkerRegistry.defaultMinDwellSeconds();
        long minDwellTicks = Math.max(0L, minDwellSeconds) * 20L;
        return Math.max(minDwellTicks, scheduledDwellTicks - delayTicks);
    }

    static long fullLegRunTicks(double distanceMeters, double cruiseKmh) {
        return runTicks(distanceMeters, cruiseKmh, fullLegPenaltyTicks);
    }

    static long remainingLegRunTicks(double distanceMeters, double cruiseKmh) {
        return runTicks(distanceMeters, cruiseKmh, activeLegPenaltyTicks);
    }

    static ScheduleContext unscheduled() {
        return new ScheduleContext(-1, -1L, 0L, 0L, -1L, 0, false);
    }

    static long initialScheduledStartTimeMillis(ServerLevel level, ScenarioTrainRouteRegistry.TaskEntry taskEntry, long nowMillis) {
        if (taskEntry == null || !taskEntry.usesTimeField()) {
            return -1L;
        }

        return initialScheduledStartTimeMillis(level, taskEntry.scheduledMinutes(), nowMillis);
    }

    static long initialScheduledStartTimeMillis(ServerLevel level, int scheduledMinutes, long nowMillis) {
        ZoneId zoneId = ZoneId.systemDefault();
        long offsetMillis = ScenarioWorldState.get(level).scenarioWorld() ? 0L : ScenarioTrainDriverRegistry.get(level).scheduleOffsetMillis();
        LocalDate currentDate = Instant.ofEpochMilli(nowMillis - offsetMillis).atZone(zoneId).toLocalDate();
        return scheduleTimeMillis(currentDate, scheduledMinutes, zoneId) + offsetMillis;
    }

    static long nextScheduledStartTimeMillis(ServerLevel level, ScenarioTrainRouteRegistry.TaskEntry taskEntry, long previousScheduledStartTimeMillis) {
        if (taskEntry == null || !taskEntry.usesTimeField() || previousScheduledStartTimeMillis <= 0L) {
            return -1L;
        }

        return nextScheduledStartTimeMillis(level, taskEntry.scheduledMinutes(), previousScheduledStartTimeMillis);
    }

    static long nextScheduledStartTimeMillis(ServerLevel level, int scheduledMinutes, long previousScheduledStartTimeMillis) {
        if (previousScheduledStartTimeMillis <= 0L) {
            return -1L;
        }

        ZoneId zoneId = ZoneId.systemDefault();
        long offsetMillis = ScenarioWorldState.get(level).scenarioWorld() ? 0L : ScenarioTrainDriverRegistry.get(level).scheduleOffsetMillis();
        previousScheduledStartTimeMillis -= offsetMillis;
        LocalDate scheduledDate = Instant.ofEpochMilli(previousScheduledStartTimeMillis).atZone(zoneId).toLocalDate();
        long scheduledStartTimeMillis = scheduleTimeMillis(scheduledDate, scheduledMinutes, zoneId);
        while (scheduledStartTimeMillis <= previousScheduledStartTimeMillis) {
            scheduledDate = scheduledDate.plusDays(1L);
            scheduledStartTimeMillis = scheduleTimeMillis(scheduledDate, scheduledMinutes, zoneId);
        }

        return scheduledStartTimeMillis + offsetMillis;
    }

    private static long scheduleTimeMillis(LocalDate localDate, int scheduledMinutes, ZoneId zoneId) {
        int clampedMinutes = Math.max(0, Math.min(23 * 60 + 59, scheduledMinutes));
        LocalTime localTime = LocalTime.of(clampedMinutes / 60, clampedMinutes % 60);
        return LocalDateTime.of(localDate, localTime).atZone(zoneId).toInstant().toEpochMilli();
    }

    static int positiveMinutesBetween(int startMinutes, int endMinutes) {
        int normalizedStartMinutes = Math.max(0, Math.min(23 * 60 + 59, startMinutes));
        int normalizedEndMinutes = Math.max(0, Math.min(23 * 60 + 59, endMinutes));
        int difference = normalizedEndMinutes - normalizedStartMinutes;
        return difference >= 0 ? difference : difference + 24 * 60;
    }

    static long loopCycleScheduledStartTimeMillis(long cycleAnchorTimeMillis, int cycleAnchorScheduledMinutes, int scheduledMinutes) {
        if (cycleAnchorTimeMillis <= 0L) {
            return -1L;
        }

        return cycleAnchorTimeMillis + positiveMinutesBetween(cycleAnchorScheduledMinutes, scheduledMinutes) * 60_000L;
    }

    private static long runTicks(double distanceMeters, double cruiseKmh, long penaltyTicks) {
        if (!Double.isFinite(distanceMeters)) {
            return -1L;
        }

        double resolvedDistanceMeters = Math.max(0.0, distanceMeters);
        double resolvedCruiseKmh = Math.max(1.0, cruiseKmh);
        double motionTicks = resolvedDistanceMeters * 72.0 / resolvedCruiseKmh;
        return (long) Math.ceil(motionTicks + penaltyTicks);
    }

    record ScheduleContext(
            int scheduledTaskEntryIndex,
            long scheduledTaskStartTimeMillis,
            long plannedElapsedBeforeTargetTicks,
            long delayTicks,
            long cycleAnchorTimeMillis,
            int cycleAnchorScheduledMinutes,
            boolean relativeCycleScheduling
    ) {
    }
}
