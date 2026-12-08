#!/usr/bin/env node
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { TaskManagerClient } from "./client.js";
import { createServer } from "./server.js";

const baseUrl = process.env.TASKMANAGER_URL ?? "http://localhost:8080";
const timeoutMs = Number(process.env.TASKMANAGER_TIMEOUT_MS ?? 10_000);

try {
  new URL(baseUrl);
} catch {
  console.error(`Invalid TASKMANAGER_URL: ${baseUrl}`);
  process.exit(1);
}
if (!Number.isInteger(timeoutMs) || timeoutMs <= 0) {
  console.error(`Invalid TASKMANAGER_TIMEOUT_MS: ${process.env.TASKMANAGER_TIMEOUT_MS}`);
  process.exit(1);
}

const server = createServer(new TaskManagerClient(baseUrl, timeoutMs));
await server.connect(new StdioServerTransport());
// stdout carries the MCP protocol, so diagnostics go to stderr.
console.error(`TaskManager MCP server running on stdio (API: ${baseUrl})`);
