package com.taskflow.execution;

import com.taskflow.common.*;
import com.taskflow.job.JobRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class ExecutionService {
    private final ExecutionRepository executions;
    private final JobRepository jobs;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    public ExecutionService(ExecutionRepository executions, JobRepository jobs,
                            ApplicationEventPublisher events, Clock clock) {
        this.executions = executions; this.jobs = jobs; this.events = events; this.clock = clock;
    }
    public ExecutionResponse trigger(UUID jobId) {
        var job = jobs.findById(jobId).orElseThrow(() -> new NotFoundException("Job not found: " + jobId));
        var now = clock.instant();
        var execution = executions.save(new JobExecution(job, TriggerType.MANUAL, now, now));
        events.publishEvent(new ExecutionCreated(execution.getId()));
        return ExecutionResponse.from(execution);
    }
    @Transactional(readOnly = true)
    public ExecutionResponse get(UUID id) {
        return ExecutionResponse.from(executions.findById(id)
                .orElseThrow(() -> new NotFoundException("Execution not found: " + id)));
    }
    @Transactional(readOnly = true)
    public PageResponse<ExecutionResponse> history(UUID jobId, int page, int size) {
        if (!jobs.existsById(jobId)) throw new NotFoundException("Job not found: " + jobId);
        return PageResponse.from(executions.findByJobId(jobId, PageResponse.request(page, size))
                .map(ExecutionResponse::from));
    }
    @Transactional(readOnly = true)
    public JobStatsResponse stats(UUID jobId) {
        if (!jobs.existsById(jobId)) throw new NotFoundException("Job not found: " + jobId);
        var counts = executions.countByStatus(jobId).stream().collect(Collectors.toMap(
                ExecutionRepository.StatusCount::getStatus, ExecutionRepository.StatusCount::getTotal));
        return JobStatsResponse.of(jobId, counts, executions.averageDurationMs(jobId),
                executions.lastFinishedAt(jobId, ExecutionStatus.SUCCESS),
                executions.lastFinishedAt(jobId, ExecutionStatus.FAILED));
    }
}
