# TaskManager MCP Server

An [MCP](https://modelcontextprotocol.io) server that lets LLM clients such as Claude Desktop or Claude Code query and manage TaskManager jobs.

It runs locally over stdio and calls the TaskManager REST API. It never connects to the database directly, so all validation stays in the Java application.

## Tools

| Tool | What it does | Changes data |
|---|---|---|
| `list_handlers` | Handlers with their parameters, limits and an example | no |
| `list_jobs` | Job definitions, paginated | no |
| `get_job` | One job | no |
| `get_job_stats` | Counts, success rate, average duration | no |
| `list_executions` | A job's run history, paginated | no |
| `get_execution` | One run with status, result and error | no |
| `create_job` | Create a job (disabled by default) | yes |
| `trigger_job` | Run a job once now | yes |
| `set_job_enabled` | Turn a job's schedule on or off | yes |

There is no delete tool. New jobs start disabled unless `enabled: true` is passed, so a model cannot start a schedule by accident. API errors, such as an invalid cron expression, are returned as readable tool errors so the model can correct its call.

## Setup

Requires Node.js 20+ and a running TaskManager.

```sh
cd mcp-server
npm install
npm run build
```

| Variable | Default |
|---|---|
| `TASKMANAGER_URL` | `http://localhost:8080` |
| `TASKMANAGER_TIMEOUT_MS` | `10000` |

### Claude Code

```sh
claude mcp add taskmanager -e TASKMANAGER_URL=http://localhost:8080 -- node /absolute/path/to/mcp-server/dist/index.js
```

### Claude Desktop

Add to `claude_desktop_config.json`:

```json
{
  "mcpServers": {
    "taskmanager": {
      "command": "node",
      "args": ["C:\\path\\to\\Task-Manager\\mcp-server\\dist\\index.js"],
      "env": { "TASKMANAGER_URL": "http://localhost:8080" }
    }
  }
}
```

### Try it with MCP Inspector

```sh
npx @modelcontextprotocol/inspector node dist/index.js
```

## Example prompts

- "Which jobs failed recently and why?"
- "Create a job that logs 'Good morning' every weekday at 9:00 Berlin time, but keep it disabled."
- "Run the nightly report job now and tell me the result."

## Development

```sh
npm test          # unit tests (vitest)
npm run typecheck
```

TaskManager has no authentication, so keep both the API and this server on your own machine.
