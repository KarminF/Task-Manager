# TaskManager

A small job scheduler built with Spring Boot and PostgreSQL.

You define jobs with a cron expression, a handler and JSON parameters. TaskManager saves every run to the database and runs it on a pool of worker threads. A web dashboard is included.

## Features

- REST API to create, update, enable, disable and manually trigger jobs
- Six-field Spring cron expressions with per-job timezones
- Every run is stored with its status, result, error and duration
- Bounded worker pool; pending runs are dispatched again after a restart
- Per-job statistics: success rate, average duration, last failure
- Optional cleanup of old execution history
- Built-in handlers: `log`, `delay`, `healthCheck`
- Add your own handler by implementing one interface
- Browser dashboard (plain HTML/CSS/JS, no build step)
- MCP server so LLM clients can query, create and run jobs

## Tech stack

Java 21 · Spring Boot 3.5 · Spring Data JPA · PostgreSQL 17 · Flyway · JUnit 5 · Testcontainers · Docker Compose

MCP server: TypeScript · MCP SDK · Zod · Vitest

## Quick start

Requires Docker with Compose v2.

```sh
cp .env.example .env        # then set DB_PASSWORD
docker compose up -d --build
curl http://localhost:8080/health
```

Open http://localhost:8080/ for the dashboard.

## Local development

Requires JDK 21 and Docker.

```sh
docker compose up -d db
export DB_PASSWORD=your-password
./mvnw spring-boot:run
```

On Windows, use `.\mvnw.cmd` and `$env:DB_PASSWORD = "..."`.

## API

| Method | Path | Description |
|---|---|---|
| POST | `/api/v1/jobs` | Create a job |
| GET | `/api/v1/jobs?page=0&size=20` | List jobs |
| GET / PUT | `/api/v1/jobs/{id}` | Get / replace a job |
| POST | `/api/v1/jobs/{id}/enable` | Enable scheduling |
| POST | `/api/v1/jobs/{id}/disable` | Disable scheduling |
| POST | `/api/v1/jobs/{id}/trigger` | Run now |
| GET | `/api/v1/jobs/{id}/executions` | Run history |
| GET | `/api/v1/jobs/{id}/stats` | Run statistics |
| GET | `/api/v1/executions/{id}` | One run |
| GET | `/api/v1/handlers` | Available handlers |
| GET | `/api/v1/handlers/details` | Handlers with parameter descriptions |
| GET | `/health` | Readiness |

Example:

```sh
curl -X POST http://localhost:8080/api/v1/jobs \
  -H 'Content-Type: application/json' \
  -d '{"name":"Hello","handlerName":"log","cronExpression":"*/10 * * * * *","timezone":"UTC","parameters":{"message":"Hello"},"enabled":true}'
```

More requests are in [`examples/api.http`](examples/api.http).

## Built-in handlers

| Name | Parameters |
|---|---|
| `log` | `message` (string) |
| `delay` | `durationMs` (0–30000), `shouldFail` (boolean) |
| `healthCheck` | `target` (a name configured under `taskflow.health.targets`) |

## Custom handler

```java
@Component
public class GreetingHandler implements JobHandler {
    public String getName() { return "greeting"; }

    public void validate(JsonNode parameters) {
        if (parameters.path("name").asText().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
    }

    public JobResult execute(JobContext context) {
        return new JobResult("Hello, " + context.parameters().path("name").asText());
    }
}
```

Override `getDescription()` and `getParameters()` to document the handler's parameters for the API and the MCP server.

## MCP server

[`mcp-server/`](mcp-server) contains an MCP server that lets Claude and other LLM clients list, inspect, create, run and pause jobs through this API.

```sh
cd mcp-server && npm install && npm run build
claude mcp add taskmanager -- node "$PWD/dist/index.js"
```

See [`mcp-server/README.md`](mcp-server/README.md) for the tools and client setup.

## Configuration

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/taskflow` |
| `DB_USERNAME` | `taskflow` |
| `DB_PASSWORD` | required |
| `PORT` | `8080` |
| `SCHEDULER_POLL_INTERVAL_MS` | `1000` |
| `EXECUTOR_CORE_SIZE` / `EXECUTOR_MAX_SIZE` | `4` / `8` |
| `EXECUTOR_QUEUE_CAPACITY` | `100` |
| `RETENTION_DAYS` | `0` (keep history forever) |
| `RETENTION_CLEANUP_INTERVAL_MS` | `3600000` |

## Tests

```sh
./mvnw test      # unit tests
./mvnw verify    # unit + integration tests (needs Docker)
```

## Limitations

- Runs as a single instance only
- No authentication; keep it on localhost
- No retries, cancellation or exactly-once guarantees

See [`docs/architecture.md`](docs/architecture.md) and [`docs/roadmap.md`](docs/roadmap.md) for details.
