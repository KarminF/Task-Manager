# Roadmap

These are future milestones, not capabilities of the MVP.

## 1. Make single-instance operations observable

Per-job execution statistics and age-based history retention are implemented. Still open: execution latency/queue metrics, structured operational diagnostics, and a readiness check that reflects database connectivity. Define an idempotency contract and document business-side-effect boundaries before introducing retries. This is the recommended next milestone.

## 2. Expand execution policies

Design retry policies with attempt records and backoff, RETRY_WAIT state, configurable missed-schedule policies, and per-job overlap control. Add cooperative timeouts and cancellation with explicit semantics for handlers that ignore interruption. Consider job dependencies only after the basic state machine is settled.

## 3. Coordinate multiple schedulers

Replace single-instance assumptions with PostgreSQL row-level locking or another explicit claim protocol, bounded lock scope, and multi-instance integration tests. Decide transaction isolation, fairness, and clock behavior. Startup must no longer fail every RUNNING execution; ownership and execution leases are prerequisites.

## 4. Introduce durable remote dispatch

Add a transactional outbox written alongside execution creation and schedule advancement. Publish execution requests through a RabbitMQ-based JobDispatcher. Handle redelivery, publisher failures, acknowledgements, and idempotent processing. The current post-commit listener and pending scan are not a substitute for a complete distributed delivery design.

## 5. Separate workers

Introduce worker registration, heartbeats, capabilities, execution ownership, leases, and stale-worker recovery. Decide how expired leases interact with business operations that may still be running. Test network partitions and process crashes. Do not claim exactly-once external effects.

## 6. Add platform access and administration

Add authentication/authorization, auditing, tenant or project boundaries if needed, and a web administration dashboard. Introduce Prometheus/Grafana for monitoring and alerting. Perform security review, capacity testing, database backup/restore drills, and dependency support review before production use.

Keep each milestone independently useful and tested. Do not add brokers, orchestration platforms, or microservices merely to fill out a portfolio architecture diagram.
