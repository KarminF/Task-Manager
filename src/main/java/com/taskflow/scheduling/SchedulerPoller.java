package com.taskflow.scheduling;

import com.taskflow.dispatch.JobDispatcher;
import com.taskflow.execution.ExecutionRepository;
import com.taskflow.job.JobRepository;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Clock;

@Component
@ConditionalOnProperty(name = "taskflow.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerPoller {
    private static final Logger log = LoggerFactory.getLogger(SchedulerPoller.class);
    private final JobRepository jobs;
    private final ExecutionRepository executions;
    private final ScheduleService scheduler;
    private final JobDispatcher dispatcher;
    private final StartupRecovery recovery;
    private final Clock clock;
    private final int batchSize;
    public SchedulerPoller(JobRepository jobs, ExecutionRepository executions, ScheduleService scheduler,
                           JobDispatcher dispatcher, StartupRecovery recovery, Clock clock,
                           @Value("${taskflow.scheduler.batch-size:100}") int batchSize) {
        if (batchSize < 1) throw new IllegalArgumentException("scheduler.batch-size must be positive");
        this.jobs = jobs; this.executions = executions; this.scheduler = scheduler;
        this.dispatcher = dispatcher; this.recovery = recovery; this.clock = clock; this.batchSize = batchSize;
    }
    @Scheduled(fixedDelayString = "${taskflow.scheduler.poll-interval-ms:1000}")
    public void poll() {
        if (!recovery.isReady()) return;
        var now = clock.instant();
        var page = PageRequest.of(0, batchSize);
        for (var job : jobs.findByEnabledTrueAndNextRunAtLessThanEqualOrderByNextRunAtAsc(now, page)) {
            try {
                scheduler.schedule(job.getId(), now);
            } catch (RuntimeException e) {
                log.warn("Scheduling failed; will rescan jobId={} exceptionType={}",
                        job.getId(), e.getClass().getSimpleName());
            }
        }
        for (var id : executions.findPendingIds(page)) {
            if (!dispatcher.dispatch(id)) break;
        }
    }
}
