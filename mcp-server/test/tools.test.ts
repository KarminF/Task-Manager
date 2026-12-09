import { beforeEach, describe, expect, it, vi } from "vitest";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { TaskManagerError, type TaskManagerClient } from "../src/client.js";
import { createServer } from "../src/server.js";

const JOB_ID = "6f1c2d3e-4b5a-4c6d-8e7f-0123456789ab";
const job = { id: JOB_ID, name: "Greeting", handlerName: "log", cronExpression: "0 0 9 * * *", timezone: "UTC",
  parameters: { message: "hi" }, enabled: false, nextRunAt: null, createdAt: "", updatedAt: "" };

let api: Record<string, ReturnType<typeof vi.fn>>;
let client: Client;

beforeEach(async () => {
  api = {
    listJobs: vi.fn(async () => ({ content: [job], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
    getJob: vi.fn(async () => job),
    createJob: vi.fn(async (request) => ({ ...job, ...request })),
    setEnabled: vi.fn(async (_id, enabled) => ({ ...job, enabled, nextRunAt: enabled ? "2026-01-01T09:00:00Z" : null })),
    triggerJob: vi.fn(async () => ({ id: "e1", status: "PENDING" })),
    listExecutions: vi.fn(),
    getExecution: vi.fn(),
    getJobStats: vi.fn(),
    describeHandlers: vi.fn(async () => [{ name: "log", description: "", parameters: [], exampleParameters: {} }]),
  };
  const server = createServer(api as unknown as TaskManagerClient);
  const [clientSide, serverSide] = InMemoryTransport.createLinkedPair();
  client = new Client({ name: "test", version: "1" });
  await Promise.all([server.connect(serverSide), client.connect(clientSide)]);
});

const call = (name: string, args: Record<string, unknown> = {}) => client.callTool({ name, arguments: args });
const text = (result: Awaited<ReturnType<typeof call>>) => (result.content as { text: string }[])[0].text;

describe("MCP tools", () => {
  it("registers read-only and write tools with matching annotations", async () => {
    const { tools } = await client.listTools();
    const readOnly = tools.filter((t) => t.annotations?.readOnlyHint).map((t) => t.name);
    expect(readOnly.sort()).toEqual(["get_execution", "get_job", "get_job_stats", "list_executions", "list_handlers", "list_jobs"]);
    expect(tools.map((t) => t.name)).toEqual(expect.arrayContaining(["create_job", "trigger_job", "set_job_enabled"]));
    expect(tools.find((t) => t.name === "set_job_enabled")?.annotations?.idempotentHint).toBe(true);
  });

  it("creates jobs disabled in UTC unless told otherwise", async () => {
    const result = await call("create_job", { name: "Greeting", handlerName: "log",
      cronExpression: "0 0 9 * * *", parameters: { message: "hi" } });
    expect(api.createJob).toHaveBeenCalledWith({ name: "Greeting", handlerName: "log", cronExpression: "0 0 9 * * *",
      timezone: "UTC", parameters: { message: "hi" }, enabled: false });
    expect(text(result)).toContain(`Created job "Greeting" (${JOB_ID}), disabled.`);
  });

  it("applies paging defaults and enable/trigger calls", async () => {
    await call("list_jobs");
    expect(api.listJobs).toHaveBeenCalledWith(0, 20);
    expect(text(await call("set_job_enabled", { jobId: JOB_ID, enabled: true })))
      .toContain("is now enabled, next run 2026-01-01T09:00:00Z");
    expect(text(await call("trigger_job", { jobId: JOB_ID }))).toContain("Started execution e1 (status PENDING)");
  });

  it("returns API errors as tool errors the model can read", async () => {
    api.getJob.mockRejectedValueOnce(new TaskManagerError("TaskManager returned HTTP 404 (Not Found)", 404));
    const result = await call("get_job", { jobId: JOB_ID });
    expect(result.isError).toBe(true);
    expect(text(result)).toBe("TaskManager returned HTTP 404 (Not Found)");
  });

  it("rejects malformed IDs before calling the API", async () => {
    const result = await call("get_job", { jobId: "not-a-uuid" });
    expect(result.isError).toBe(true);
    expect(api.getJob).not.toHaveBeenCalled();
  });
});
