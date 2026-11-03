# Verification record

## Dashboard follow-up verification

The browser dashboard was built and started with Docker Compose on localhost:18080. JavaScript syntax checking passed. A fresh Maven Wrapper `verify` run passed 16 unit tests and 11 PostgreSQL integration tests with zero failures, errors, or skips. The added integration test checks that dashboard HTML, JavaScript, and CSS are served alongside the existing API. This follow-up Maven run used the host Java 24 compiler with release target 21; the Compose application uses a Java 21 runtime.

Browser checks verified creation, invalid JSON feedback, manual success, enabling and pausing scheduling, editing the handler and parameters, persisted failure details, handler catalog rendering, and narrow/desktop layouts. The browser reported no console errors during these checks. One disabled demonstration definition named `控制台验证 · 成功与失败` was retained with successful and failed execution history. No pre-existing definitions were changed by the browser checks.

The UI uses real API data. Search and enabled/paused counts apply only to the current job page; history summaries apply only to the current execution page. It introduces no global execution metrics or authentication.

Verified on 2026-11-20 (Europe/Berlin).

## Automated build and tests

| Environment | Command | Result |
|---|---|---|
| Windows, Java 24.0.2, Java release target 21 | `./mvnw.cmd -B -ntp -Dmaven.repo.local=.m2/repository verify` | BUILD SUCCESS; 16 unit tests and 10 PostgreSQL integration tests; no failures, errors, or skips |
| Docker, Temurin Java 21.0.9, Maven 3.9.11 | `mvn -B -ntp verify` in the build-stage image | BUILD SUCCESS; 16 unit tests and 10 PostgreSQL integration tests; no failures, errors, or skips |
| Docker Compose, Temurin Java 21.0.13 runtime | `docker compose up -d --build` | Image built; application started; Flyway migration applied; Hibernate schema validation passed |

Integration tests used Testcontainers 1.21.4 with actual PostgreSQL 17.12. Unit tests cover cron/DST calculations, handler registration and input validation, execution eligibility and failure handling, bounded-pool rejection, and HTTP health success/failure/redirect/timeout behavior. Integration tests cover CRUD and schedule updates, manual/scheduled execution, coalescing, disable/enable, success/failure history, pending redispatch, parameter snapshots, atomic concurrent claims, recovery, transactional rollback, validation, and overlapping execution.

The Java 21 test command used on Docker Desktop was:

```sh
docker build --target build -t taskflow-test .
docker run --rm --name taskflow-java21-verification \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  taskflow-test mvn -B -ntp verify
```

This Docker-host override is specific to Docker Desktop networking. Normal local `mvnw verify` requires no override. Host test reports are in `target/surefire-reports` and `target/failsafe-reports`. Java 21 container results were observed in command output; that temporary test container was removed after completion.

## Live API verification

Executed `examples/smoke-test.ps1 -BaseUrl http://localhost:18080` against the Compose application. Observed:

- Scheduled log execution: SUCCESS.
- Manual log execution: SUCCESS.
- Disabled definition: no new scheduled execution during the observation window.
- Intentional delay-handler exception: FAILED with a meaningful error.
- Allowlisted self health check: SUCCESS with HTTP 200 and response duration.
- Execution history and individual execution endpoints returned persisted states.

For startup recovery, stopped the application, inserted one PENDING and one RUNNING fixture associated with a disabled demo definition, and restarted the application. The pending fixture completed successfully. The running fixture became FAILED with the recovery-specific message and was not retried. This verifies recovery from persisted states; it is not a process-crash or distributed fault-injection benchmark.

## Local environment notes

Docker Desktop initially was stopped; it was started for verification. Windows blocked binding port 5432, so this checkout's ignored `.env` uses DB_PORT=15432 and APP_PORT=18080. Compose defaults remain localhost:5432 and localhost:8080 for other checkouts. A random local database password is stored only in the ignored `.env` file.

The application and database were left running for inspection. Open `http://localhost:18080/health`; use `docker compose stop` to stop them. Demo jobs are disabled and their execution history is retained. To run Spring Boot directly against this checkout's database, set DB_URL to `jdbc:postgresql://localhost:15432/taskflow` and supply the password from `.env` in the process environment.

No load tests or throughput benchmarks were performed. The tested MVP remains single-instance and provides no exactly-once business-effect guarantee.
