CREATE INDEX idx_executions_finished ON job_executions (finished_at) WHERE status IN ('SUCCESS', 'FAILED');
