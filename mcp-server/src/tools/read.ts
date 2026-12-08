import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { TaskManagerClient } from "../client.js";
import { toolResult } from "./result.js";

const readOnly = { readOnlyHint: true, openWorldHint: false } as const;
const id = (what: string) => z.guid().describe(`${what} UUID`);
const page = z.number().int().min(0).default(0).describe("Zero-based page number");
const size = z.number().int().min(1).max(100).default(20).describe("Page size, 1 to 100");

export function registerReadTools(server: McpServer, client: TaskManagerClient) {
  server.registerTool("list_handlers", {
    title: "List handlers",
    description: "List the handlers a job can use, with each handler's parameters, limits and an example "
      + "parameters object. Call this before create_job to build valid parameters.",
    annotations: readOnly,
  }, () => toolResult(
    (handlers) => `${handlers.length} handler(s): ${handlers.map((h: { name: string }) => h.name).join(", ")}`,
    () => client.describeHandlers()));

  server.registerTool("list_jobs", {
    title: "List jobs",
    description: "List job definitions, newest first. Returns name, handler, cron, timezone, enabled flag and next run time.",
    inputSchema: { page, size },
    annotations: readOnly,
  }, ({ page, size }) => toolResult(
    (p) => `Page ${p.page + 1} of ${Math.max(1, p.totalPages)}, ${p.totalElements} job(s) in total.`,
    () => client.listJobs(page, size)));

  server.registerTool("get_job", {
    title: "Get job",
    description: "Get one job definition, including its parameters and next scheduled run.",
    inputSchema: { jobId: id("Job") },
    annotations: readOnly,
  }, ({ jobId }) => toolResult(
    (job) => `Job "${job.name}" (${job.enabled ? "enabled" : "disabled"}), next run: ${job.nextRunAt ?? "none"}.`,
    () => client.getJob(jobId)));

  server.registerTool("get_job_stats", {
    title: "Get job statistics",
    description: "Summarize a job's execution history: counts per status, success rate, average duration, "
      + "and the last success and failure times.",
    inputSchema: { jobId: id("Job") },
    annotations: readOnly,
  }, ({ jobId }) => toolResult(
    (s) => `${s.total} execution(s), success rate ${s.successRatePercent ?? "n/a"}%.`,
    () => client.getJobStats(jobId)));

  server.registerTool("list_executions", {
    title: "List executions",
    description: "List a job's executions, newest first, with status, result, error message and duration.",
    inputSchema: { jobId: id("Job"), page, size },
    annotations: readOnly,
  }, ({ jobId, page, size }) => toolResult(
    (p) => `Page ${p.page + 1} of ${Math.max(1, p.totalPages)}, ${p.totalElements} execution(s) in total.`,
    () => client.listExecutions(jobId, page, size)));

  server.registerTool("get_execution", {
    title: "Get execution",
    description: "Get one execution. Status moves PENDING -> RUNNING -> SUCCESS or FAILED; "
      + "poll this after trigger_job to see the outcome.",
    inputSchema: { executionId: id("Execution") },
    annotations: readOnly,
  }, ({ executionId }) => toolResult(
    (e) => `Execution is ${e.status}${e.errorMessage ? `: ${e.errorMessage}` : ""}.`,
    () => client.getExecution(executionId)));
}
