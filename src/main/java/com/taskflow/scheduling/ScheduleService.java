package com.taskflow.scheduling;

import com.taskflow.execution.*;
import com.taskflow.job.JobRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Service
public class ScheduleService {
    private final JobRepository jobs;
    private final ExecutionRepository executions;
    private final CronSchedule schedules;
    private final ApplicationEventPublisher events;
    public ScheduleService(JobRepository jobs, ExecutionRepository executions,
                           CronSchedule schedules, ApplicationEventPublisher events) {
        this.jobs = jobs; this.executions = executions; this.schedules = schedules; this.events = events;
    }
    @Transactional
    public void schedule(UUID id, Instant now) {
        var job = jobs.findById(id).orElseThrow();
        if (!job.isEnabled() || job.getNextRunAt() == null || job.getNextRunAt().isAfter(now)) return;
        var execution = executions.save(new JobExecution(job, TriggerType.SCHEDULED, job.getNextRunAt(), now));
        // Coalesce all missed occurrences into one and advance strictly past this poll's time.
        job.advance(schedules.nextOrNull(job.getCronExpression(), job.getTimezone(), now), now);
        events.publishEvent(new ExecutionCreated(execution.getId()));
    }
}
