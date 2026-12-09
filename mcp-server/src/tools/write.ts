import { z } from "zod";
import type { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { TaskManagerClient } from "../client.js";
import { toolResult } from "./result.js";

const CRON_HELP = "Spring cron with SIX fields: second minute hour day-of-month month day-of-week. "
  + 'Examples: "*/30 * * * * *" every 30 seconds, "0 */5 * * * *" every 5 minutes, '
  + '"0 0 9 * * MON-FRI" weekdays at 09:00. A five-field Unix cron is rejected.';

export function registerWriteTools(server: McpServer, client: TaskManagerClient) {
  server.registerTool("create_job", {
    title: "Create job",
    description: "Create a scheduled job. Call list_handlers first for valid handler names and parameters. "
      + "Jobs are created disabled unless enabled is true; confirm with the user before enabling a schedule.",
    inputSchema: {
      name: z.string().trim().min(1).max(200).describe("Human-readable job name"),
      handlerName: z.string().min(1).max(100).describe("Handler name from list_handlers, e.g. log"),
      cronExpression: z.string().min(1).max(200).describe(CRON_HELP),
      timezone: z.string().min(1).max(100).default("UTC")
        .describe('IANA timezone the cron is evaluated in, e.g. "Europe/Berlin"'),
      parameters: z.record(z.string(), z.unknown()).default({})
        .describe("Handler parameters as a JSON object; see list_handlers"),
      enabled: z.boolean().default(false).describe("Start scheduling immediately. Defaults to false."),
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
  }, (job) => toolResult(
    (j) => `Created job "${j.name}" (${j.id}), ${j.enabled ? `enabled, next run ${j.nextRunAt}` : "disabled"}.`,
    () => client.createJob(job)));

  server.registerTool("trigger_job", {
    title: "Run job now",
    description: "Run a job once right away, even if it is disabled. Does not change its schedule. "
      + "Returns a PENDING execution; use get_execution to see the result.",
    inputSchema: { jobId: z.guid().describe("Job UUID") },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false },
  }, ({ jobId }) => toolResult(
    (e) => `Started execution ${e.id} (status ${e.status}).`,
    () => client.triggerJob(jobId)));

  server.registerTool("set_job_enabled", {
    title: "Enable or disable job",
    description: "Turn a job's automatic schedule on or off. Disabling does not stop executions that already started.",
    inputSchema: {
      jobId: z.guid().describe("Job UUID"),
      enabled: z.boolean().describe("true to enable the schedule, false to pause it"),
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false },
  }, ({ jobId, enabled }) => toolResult(
    (j) => `Job "${j.name}" is now ${j.enabled ? `enabled, next run ${j.nextRunAt}` : "disabled"}.`,
    () => client.setEnabled(jobId, enabled)));
}
