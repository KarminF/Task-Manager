package com.taskflow.job;

import com.taskflow.common.*;
import com.taskflow.handler.HandlerRegistry;
import com.taskflow.scheduling.CronSchedule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class JobService {
    private final JobRepository jobs;
    private final HandlerRegistry handlers;
    private final CronSchedule schedules;
    private final Clock clock;

    public JobService(JobRepository jobs, HandlerRegistry handlers, CronSchedule schedules, Clock clock) {
        this.jobs = jobs; this.handlers = handlers; this.schedules = schedules; this.clock = clock;
    }
    public JobResponse create(JobRequest request) {
        Instant now = clock.instant();
        Instant next = validate(request, now);
        return JobResponse.from(jobs.save(new Job(request, request.enabled() ? next : null, now)));
    }
    public JobResponse update(UUID id, JobRequest request) {
        Job job = require(id);
        Instant now = clock.instant();
        Instant next = validate(request, now);
        boolean scheduleChanged = !job.getCronExpression().equals(request.cronExpression())
                || !job.getTimezone().equals(request.timezone()) || !job.isEnabled();
        job.update(request, request.enabled() ? (scheduleChanged ? next : job.getNextRunAt()) : null, now);
        return JobResponse.from(job);
    }
    public JobResponse enable(UUID id, boolean enabled) {
        Job job = require(id);
        Instant now = clock.instant();
        if (enabled) handlers.resolve(job.getHandlerName()).validate(job.getParameters());
        job.setEnabled(enabled, enabled ? schedules.next(job.getCronExpression(), job.getTimezone(), now) : null, now);
        return JobResponse.from(job);
    }
    @Transactional(readOnly = true)
    public JobResponse get(UUID id) { return JobResponse.from(require(id)); }
    @Transactional(readOnly = true)
    public PageResponse<JobResponse> list(int page, int size) {
        return PageResponse.from(jobs.findAll(PageResponse.request(page, size)).map(JobResponse::from));
    }
    private Job require(UUID id) {
        return jobs.findById(id).orElseThrow(() -> new NotFoundException("Job not found: " + id));
    }
    private Instant validate(JobRequest request, Instant now) {
        if (!request.parameters().isObject()) throw new IllegalArgumentException("parameters must be a JSON object");
        handlers.resolve(request.handlerName()).validate(request.parameters());
        return schedules.next(request.cronExpression(), request.timezone(), now);
    }
}
