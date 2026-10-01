package com.taskflow.scheduling;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;

class CronScheduleTest {
    private final CronSchedule schedules = new CronSchedule();
    @Test void validatesCronAndTimezone() {
        assertThatThrownBy(() -> schedules.next("invalid", "UTC", Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedules.next("* * * * * *", "Mars/Olympus", Instant.EPOCH))
                .hasMessageContaining("Invalid timezone");
        assertThatThrownBy(() -> schedules.next("0 0 0 31 2 *", "UTC", Instant.EPOCH))
                .hasMessageContaining("no future occurrence");
    }
    @Test void calculatesStrictlyFutureOccurrence() {
        assertThat(schedules.next("*/10 * * * * *", "UTC", Instant.parse("2026-01-01T00:00:10Z")))
                .isEqualTo(Instant.parse("2026-01-01T00:00:20Z"));
    }
    @Test void usesJobTimezone() {
        assertThat(schedules.next("0 0 9 * * *", "Europe/Berlin", Instant.parse("2026-01-01T00:00:00Z")))
                .isEqualTo(Instant.parse("2026-01-01T08:00:00Z"));
    }
    @Test void skipsNonexistentLocalTimeDuringSpringDstTransition() {
        assertThat(schedules.next("0 30 2 * * *", "Europe/Berlin", Instant.parse("2026-03-28T02:00:00Z")))
                .isEqualTo(Instant.parse("2026-03-30T00:30:00Z"));
    }
    @Test void handlesRepeatedLocalTimeDuringAutumnDstTransition() {
        assertThat(schedules.next("0 30 2 * * *", "Europe/Berlin", Instant.parse("2026-10-25T00:30:00Z")))
                .isEqualTo(Instant.parse("2026-10-25T01:30:00Z"));
    }
}
