import { describe, expect, it, vi } from "vitest";
import { TaskManagerClient, TaskManagerError } from "../src/client.js";

function fakeFetch(status: number, body?: unknown) {
  return vi.fn(async () => new Response(body === undefined ? null : JSON.stringify(body), { status }));
}

describe("TaskManagerClient", () => {
  it("sends JSON requests to the REST API", async () => {
    const fetch = fakeFetch(201, { id: "1" });
    const client = new TaskManagerClient("http://localhost:8080/", 1000, fetch);
    const job = { name: "n", handlerName: "log", cronExpression: "0 * * * * *", timezone: "UTC",
      parameters: { message: "hi" }, enabled: false };
    await expect(client.createJob(job)).resolves.toEqual({ id: "1" });
    const [url, init] = fetch.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("http://localhost:8080/api/v1/jobs");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body as string)).toEqual(job);
  });

  it("uses the enable and disable endpoints", async () => {
    const fetch = fakeFetch(200, {});
    const client = new TaskManagerClient("http://api", 1000, fetch);
    await client.setEnabled("abc", true);
    await client.setEnabled("abc", false);
    expect(fetch.mock.calls.map((c) => (c as unknown as [string])[0]))
      .toEqual(["http://api/api/v1/jobs/abc/enable", "http://api/api/v1/jobs/abc/disable"]);
  });

  it("turns ProblemDetail responses into readable errors", async () => {
    const client = new TaskManagerClient("http://api", 1000, fakeFetch(400, {
      title: "Bad Request", status: 400, detail: "Request validation failed",
      errors: [{ field: "name", message: "must not be blank" }],
    }));
    const error = await client.listJobs(0, 20).catch((e) => e);
    expect(error).toBeInstanceOf(TaskManagerError);
    expect(error.status).toBe(400);
    expect(error.message).toBe("TaskManager returned HTTP 400 (Bad Request). Request validation failed. name: must not be blank");
  });

  it("adds a hint for unknown jobs", async () => {
    const client = new TaskManagerClient("http://api", 1000, fakeFetch(404, { title: "Not Found", detail: "Job not found: x" }));
    await expect(client.getJob("x")).rejects.toThrow("Use list_jobs to find valid job IDs.");
  });

  it("explains when the API cannot be reached", async () => {
    const fetch = vi.fn(async () => { throw new TypeError("fetch failed"); });
    const client = new TaskManagerClient("http://localhost:9", 1000, fetch);
    await expect(client.describeHandlers()).rejects.toThrow(
      "Cannot reach TaskManager at http://localhost:9 (fetch failed). Check that the application is running");
  });

  it("reports timeouts", async () => {
    const fetch = vi.fn((_url: string, init?: RequestInit) => new Promise<Response>((_resolve, reject) => {
      init?.signal?.addEventListener("abort", () => reject(init.signal!.reason));
    }));
    const client = new TaskManagerClient("http://api", 20, fetch as unknown as typeof globalThis.fetch);
    await expect(client.getExecution("x")).rejects.toThrow("no response within 20 ms");
  });
});
