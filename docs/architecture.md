# Architecture

## Responsibilities

TaskManager is one Spring Boot process backed by PostgreSQL. The job feature owns definitions and their REST API. Scheduling decides when to create work. Execution owns durable history and invokes business handlers. Dispatch bridges persisted execution identifiers to workers. Handler discovery knows available business implementations; the scheduler does not.

Only JobHandler and JobDispatcher are extension interfaces. Persistence uses normal Spring Data repositories. Services use constructor injection and concrete classes.

## Domain and job lifecycle

A Job is a reusable definition with UUID, name, handler name, cron, timezone, JSONB parameters, enabled flag, next run, audit timestamps, and an optimistic version. All timestamps are PostgreSQL timestamptz values represented as Java Instant. Cron calculations convert the reference instant into the job's ZoneId and use Spring CronExpression. DST gaps/overlaps follow Spring's timezone-aware calculation.

Creation validates all fields and the handler's parameters even when disabled. Enabled creation calculates a future occurrence. PUT replaces all user fields; changing cron/timezone or enabling a disabled definition recalculates nextRunAt. Editing only parameters/name retains an existing due occurrence. Explicit enable recalculates; disable clears nextRunAt. A cron with no future occurrence is rejected when configured. If a previously valid schedule eventually exhausts all future occurrences, its last due execution is persisted and nextRunAt becomes null, so it is no longer polled as due.

Manual triggering works for enabled and disabled jobs and does not change nextRunAt. There is no deletion API, so history remains available.

A JobExecution is one attempt, with its own UUID, job ID, trigger type, original scheduled time, status, result/error, start/finish times, duration, and creation time. It additionally snapshots handlerName and parameters. Queued work therefore retains its original meaning even when its definition changes.

## State transitions

```mermaid
stateDiagram-v2
    [*] --> PENDING: persisted request
    PENDING --> RUNNING: conditional database claim
    RUNNING --> SUCCESS: handler returned
    RUNNING --> FAILED: handler exception
    RUNNING --> FAILED: recovery after restart
```

There are no retries or terminal-to-running transitions. The only claim operation is a conditional SQL update with a PENDING predicate. Exactly one concurrent claimant can update that row; losers do not execute the handler. This prevents duplicate claims but does not guarantee exactly-once business effects.

## Scheduling and transaction boundaries

The default fixed-delay poll runs every second after startup recovery. It reads a bounded batch of enabled due definitions, then calls a separate transactional service for each ID.

1. Reload and check that the definition is still enabled and due.
2. Insert PENDING execution with the original nextRunAt as scheduledAt.
3. Calculate the next occurrence strictly after the poll time and advance the definition.
4. Publish a transaction-bound execution-created event.
5. Commit both changes together.
6. An AFTER_COMMIT listener invokes JobDispatcher.

A failure to advance the schedule rolls back the inserted execution too. The Job version protects API updates and scheduling from silently overwriting each other. API conflicts return 409; poll conflicts are revisited on a later scan. No distributed scheduler coordination is claimed.

Missed occurrences **coalesce** into one execution. If a ten-second schedule is five minutes overdue, one record is created, and the next occurrence is after the current poll time. Polling and queue delays are expected; cron is not a real-time execution guarantee.

Manual triggering inserts its PENDING record in a transaction and uses the same after-commit event path. Business logic never runs inside these transactions. Dispatch failure after commit does not undo the durable request.

## Dispatch and thread pool

JobDispatcher accepts an execution UUID and reports whether it accepted the submission. LocalJobDispatcher uses a Java ThreadPoolExecutor with core 4, max 8, and an ArrayBlockingQueue of 100 by default. Normal ThreadPoolExecutor behavior fills the core workers, then the queue, then expands up to max before rejecting.

An in-memory submitted-ID set prevents the same queued ID from repeatedly occupying queue slots. This is an efficiency measure; database claims enforce execution eligibility. The set is bounded by accepted pool/queue work and is cleared on completion or rejection. Rejections return false and leave the row PENDING. There is no caller-runs fallback: handlers never block the scheduler thread.

Shutdown stops new submissions, waits up to 35 seconds for queued/running work, then requests interruption and waits up to five more seconds. Tasks removed from the queue stay PENDING. Custom handlers must cooperate with interruption; arbitrary Java code cannot be safely forcibly stopped. Compose allows 45 seconds before process termination.

## Execution and failures

A worker performs a short claim transaction, committing RUNNING and startedAt before any business work. It then resolves the registered handler and executes outside a transaction. A separate final transaction persists SUCCESS/result or FAILED/error, finishedAt, and a nonnegative elapsed duration from the configured Clock.

Handler exceptions are contained. Interruption restores the worker interrupt flag. Error strings are bounded to 2000 characters. Infrastructure logs avoid dumping parameters and exception messages. Custom handler exception messages may be stored, so handler authors must exclude secrets.

A database failure before claiming leaves PENDING work eligible for another poll. A failure after the claim, including a failed final write, may leave RUNNING work until restart. The system intentionally does not retry ambiguous business effects. JVM-level errors are not a supported recoverable handler outcome; startup recovery resolves abandoned RUNNING records.

## Recovery

Application startup transactionally marks all RUNNING records FAILED, with a recovery-specific error, finish time, and elapsed duration. Failure to perform recovery prevents successful application startup. Normal polling is gated on this step.

Each poll also scans persisted PENDING IDs, oldest first, and submits them until dispatch reports saturation. This covers rejected submissions, crashes between commit and dispatch, and accepted-but-not-started work lost on process exit. It is deliberately not an outbox implementation or a retry of already RUNNING work.

The startup recovery algorithm is why this version must have one application instance. A second process would incorrectly mark another process's RUNNING work interrupted. A broker-based dispatcher will require revisiting ownership and recovery, not merely changing transport.

## Statistics and retention

`GET /api/v1/jobs/{id}/stats` aggregates a job's history in the database: counts per status, success rate over finished runs, average duration, and the last success and failure times. Rate and average stay null until a run has finished. Statistics cover all retained history, not just the current history page.

History retention is off by default (`taskflow.retention.days: 0`). When enabled, a scheduled task deletes SUCCESS and FAILED executions whose `finishedAt` is older than the configured number of days. PENDING and RUNNING records are never removed. Deletion runs in short batches (default 500 rows per transaction) until the backlog is empty, and waits for startup recovery. A partial index on finished executions keeps the cleanup query cheap. Removed history also leaves the statistics; there is no separate archive.

## Handler discovery and HTTP checks

Spring injects all JobHandler beans into HandlerRegistry. Names must be nonblank, unique, and fit storage constraints; duplicates fail startup. APIs accept only registered names. Handlers implement parameter validation and return a simple text JobResult. No dynamic code loading or shell execution is supported.

Health checks map a supplied logical target to an operator-configured exact URI. HTTP(S) only, no embedded credentials, no fragment, no redirects, connection timeout, and total wait timeout. Bodies are discarded. Allowlisting is configuration-based, not a general-purpose network sandbox: the operator must trust endpoint ownership and DNS. The local self endpoint works in both Compose and local development.

## MCP integration

`mcp-server/` is a separate TypeScript process that exposes the REST API as MCP tools over stdio. It is a client of the API, not of the database, so validation, transactions and scheduling rules stay in one place. Handlers describe their own parameters (`JobHandler.getParameters()`), and `GET /api/v1/handlers/details` publishes them, so a model can build valid parameters without the MCP server hard-coding handler knowledge. Jobs created through MCP default to disabled, and no delete operation exists in either layer.

## Persistence and API trade-offs

Flyway owns schema changes; Hibernate uses validate only. Indexes target enabled due definitions, pending execution scans, history by job ID, and finished executions for retention. JSON parameters use Hibernate's supported JSON mapping to PostgreSQL JSONB. No H2 compatibility layer is present.

REST returns records rather than JPA entities. Pagination responses have explicit stable fields, with a maximum page size of 100. Spring's exception advice supplies ProblemDetail for validation, malformed requests, missing resources, concurrency conflicts, and unexpected failures.

The local Chinese dashboard lives in `src/main/resources/static` and calls the existing REST API from the same origin. It uses plain HTML/CSS/JavaScript with no frontend build pipeline. The job detail panel shows the server-side statistics for the selected job. Browser-visible data refreshes periodically; editing a definition pauses automatic refresh. Search and status counts apply to the current job page, while total job count comes from the server. The UI does not alter transaction boundaries or execution semantics.

Deliberate omissions include leases, retries, multi-instance scheduling, task cancellation, and authentication. The README and roadmap identify them rather than hiding them behind unused abstractions.
