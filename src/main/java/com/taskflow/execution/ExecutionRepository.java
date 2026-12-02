package com.taskflow.execution;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface ExecutionRepository extends JpaRepository<JobExecution, UUID> {
    Page<JobExecution> findByJobId(UUID jobId, Pageable pageable);

    @Query("select e.status as status, count(e) as total from JobExecution e where e.jobId = :jobId group by e.status")
    List<StatusCount> countByStatus(@Param("jobId") UUID jobId);

    @Query("select avg(e.durationMs) from JobExecution e where e.jobId = :jobId and e.durationMs is not null")
    Double averageDurationMs(@Param("jobId") UUID jobId);

    @Query("select max(e.finishedAt) from JobExecution e where e.jobId = :jobId and e.status = :status")
    Instant lastFinishedAt(@Param("jobId") UUID jobId, @Param("status") ExecutionStatus status);

    @Query("select e.id from JobExecution e where e.status = com.taskflow.execution.ExecutionStatus.PENDING order by e.createdAt, e.id")
    List<UUID> findPendingIds(Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update JobExecution e set e.status = com.taskflow.execution.ExecutionStatus.RUNNING, e.startedAt = :now where e.id = :id and e.status = com.taskflow.execution.ExecutionStatus.PENDING")
    int claim(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE job_executions SET status = 'FAILED', finished_at = :now,
                duration_ms = greatest(0, cast(extract(epoch from (cast(:now as timestamptz) - started_at)) * 1000 as bigint)),
                error_message = 'Recovery: application stopped while execution was RUNNING; operation was not retried'
            WHERE status = 'RUNNING'
            """, nativeQuery = true)
    int recoverInterrupted(@Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM job_executions WHERE id IN (
                SELECT id FROM job_executions
                WHERE status IN ('SUCCESS', 'FAILED') AND finished_at < :cutoff
                ORDER BY finished_at LIMIT :limit)
            """, nativeQuery = true)
    int deleteFinishedBefore(@Param("cutoff") Instant cutoff, @Param("limit") int limit);

    interface StatusCount {
        ExecutionStatus getStatus();
        Long getTotal();
    }
}
