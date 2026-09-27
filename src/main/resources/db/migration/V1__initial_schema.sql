CREATE TABLE jobs (
    id uuid PRIMARY KEY,
    name varchar(200) NOT NULL,
    handler_name varchar(100) NOT NULL,
    cron_expression varchar(200) NOT NULL,
    timezone varchar(100) NOT NULL,
    parameters jsonb NOT NULL,
    enabled boolean NOT NULL,
    next_run_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX idx_jobs_due ON jobs (next_run_at) WHERE enabled = true;

CREATE TABLE job_executions (
    id uuid PRIMARY KEY,
    job_id uuid NOT NULL REFERENCES jobs(id),
    handler_name varchar(100) NOT NULL,
    parameters jsonb NOT NULL,
    trigger_type varchar(20) NOT NULL CHECK (trigger_type IN ('SCHEDULED', 'MANUAL')),
    scheduled_at timestamptz NOT NULL,
    started_at timestamptz,
    finished_at timestamptz,
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'SUCCESS', 'FAILED')),
    result text,
    error_message varchar(2000),
    duration_ms bigint,
    created_at timestamptz NOT NULL
);
CREATE INDEX idx_executions_pending ON job_executions (created_at, id) WHERE status = 'PENDING';
CREATE INDEX idx_executions_history ON job_executions (job_id, created_at DESC);
