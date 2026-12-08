/** Thin HTTP client for the TaskManager REST API. All validation stays on the server. */

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Job {
  id: string;
  name: string;
  handlerName: string;
  cronExpression: string;
  timezone: string;
  parameters: Record<string, unknown>;
  enabled: boolean;
  nextRunAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Execution {
  id: string;
  jobId: string;
  triggerType: "SCHEDULED" | "MANUAL";
  scheduledAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  status: "PENDING" | "RUNNING" | "SUCCESS" | "FAILED";
  result: string | null;
  errorMessage: string | null;
  durationMs: number | null;
  createdAt: string;
}

export interface JobStats {
  jobId: string;
  total: number;
  pending: number;
  running: number;
  succeeded: number;
  failed: number;
  successRatePercent: number | null;
  averageDurationMs: number | null;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
}

export interface ParameterSpec {
  name: string;
  type: string;
  required: boolean;
  description: string;
  minimum?: number;
  maximum?: number;
  allowedValues?: string[];
  example?: unknown;
}

export interface HandlerDescriptor {
  name: string;
  description: string;
  parameters: ParameterSpec[];
  exampleParameters: Record<string, unknown>;
}

export interface JobRequest {
  name: string;
  handlerName: string;
  cronExpression: string;
  timezone: string;
  parameters: Record<string, unknown>;
  enabled: boolean;
}

interface ProblemDetail {
  title?: string;
  status?: number;
  detail?: string;
  errors?: { field: string; message: string }[];
}

/** An error whose message is written for the LLM: it says what went wrong and how to fix it. */
export class TaskManagerError extends Error {
  constructor(message: string, readonly status?: number) {
    super(message);
    this.name = "TaskManagerError";
  }
}

export class TaskManagerClient {
  private readonly baseUrl: string;

  constructor(baseUrl: string, private readonly timeoutMs = 10_000, private readonly fetchImpl: typeof fetch = fetch) {
    this.baseUrl = baseUrl.replace(/\/+$/, "");
  }

  listJobs(page: number, size: number) {
    return this.request<Page<Job>>("GET", `/api/v1/jobs?page=${page}&size=${size}`);
  }
  getJob(id: string) {
    return this.request<Job>("GET", `/api/v1/jobs/${encodeURIComponent(id)}`);
  }
  createJob(job: JobRequest) {
    return this.request<Job>("POST", "/api/v1/jobs", job);
  }
  setEnabled(id: string, enabled: boolean) {
    return this.request<Job>("POST", `/api/v1/jobs/${encodeURIComponent(id)}/${enabled ? "enable" : "disable"}`);
  }
  triggerJob(id: string) {
    return this.request<Execution>("POST", `/api/v1/jobs/${encodeURIComponent(id)}/trigger`);
  }
  listExecutions(jobId: string, page: number, size: number) {
    return this.request<Page<Execution>>("GET",
      `/api/v1/jobs/${encodeURIComponent(jobId)}/executions?page=${page}&size=${size}`);
  }
  getExecution(id: string) {
    return this.request<Execution>("GET", `/api/v1/executions/${encodeURIComponent(id)}`);
  }
  getJobStats(jobId: string) {
    return this.request<JobStats>("GET", `/api/v1/jobs/${encodeURIComponent(jobId)}/stats`);
  }
  describeHandlers() {
    return this.request<HandlerDescriptor[]>("GET", "/api/v1/handlers/details");
  }

  private async request<T>(method: string, path: string, body?: unknown): Promise<T> {
    let response: Response;
    try {
      response = await this.fetchImpl(this.baseUrl + path, {
        method,
        headers: { Accept: "application/json", ...(body === undefined ? {} : { "Content-Type": "application/json" }) },
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: AbortSignal.timeout(this.timeoutMs),
      });
    } catch (error) {
      const reason = error instanceof Error && error.name === "TimeoutError"
        ? `no response within ${this.timeoutMs} ms` : String((error as Error)?.message ?? error);
      throw new TaskManagerError(`Cannot reach TaskManager at ${this.baseUrl} (${reason}). `
        + "Check that the application is running and that TASKMANAGER_URL is correct.");
    }
    const text = await response.text();
    const data = text ? safeJson(text) : undefined;
    if (!response.ok) throw new TaskManagerError(describeProblem(response.status, data), response.status);
    return data as T;
  }
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

function describeProblem(status: number, data: unknown): string {
  const problem = (typeof data === "object" && data !== null ? data : {}) as ProblemDetail;
  const parts = [`TaskManager returned HTTP ${status}${problem.title ? ` (${problem.title})` : ""}`];
  if (problem.detail) parts.push(problem.detail);
  for (const error of problem.errors ?? []) parts.push(`${error.field}: ${error.message}`);
  if (status === 404) parts.push("Use list_jobs to find valid job IDs.");
  if (status === 409) parts.push("The job was changed concurrently; read it again and retry.");
  return parts.join(". ");
}
