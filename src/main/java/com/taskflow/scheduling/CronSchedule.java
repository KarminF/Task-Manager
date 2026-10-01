package com.taskflow.scheduling;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import java.time.*;

@Component
public class CronSchedule {
    public Instant next(String expression, String timezone, Instant after) {
        Instant next = nextOrNull(expression, timezone, after);
        if (next == null) throw new IllegalArgumentException("Cron expression has no future occurrence");
        return next;
    }
    public Instant nextOrNull(String expression, String timezone, Instant after) {
        try {
            var next = CronExpression.parse(expression).next(after.atZone(ZoneId.of(timezone)));
            return next == null ? null : next.toInstant();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid timezone: " + timezone, e);
        }
    }
}
