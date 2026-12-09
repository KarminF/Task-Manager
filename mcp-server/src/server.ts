import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { TaskManagerClient } from "./client.js";
import { registerReadTools } from "./tools/read.js";
import { registerWriteTools } from "./tools/write.js";

export const SERVER_VERSION = "0.1.0";

export function createServer(client: TaskManagerClient): McpServer {
  const server = new McpServer({ name: "taskmanager", version: SERVER_VERSION }, {
    instructions: "Tools for TaskManager, a cron job scheduler. Jobs run a named handler on a cron schedule; "
      + "every run is stored as an execution. Use list_handlers before creating jobs. "
      + "There is no delete tool: pause unwanted jobs with set_job_enabled.",
  });
  registerReadTools(server, client);
  registerWriteTools(server, client);
  return server;
}
