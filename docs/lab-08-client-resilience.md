# Lab 08 - Client resilience

## APIs

| API | What it does | When to use it |
|---|---|---|
| `spring.config.import=configserver:<url>` | Makes server config required | Strict startup |
| `spring.cloud.config.fail-fast` | Stops startup after fetch failure | Required config |
| `spring.cloud.config.retry.enabled` | Enables retries | Server may start later |
| `spring.cloud.config.retry.max-attempts` | Bounds retry count | Control startup delay |
| `spring.cloud.config.request-read-timeout` | Sets response wait time | Hung server |
| `/actuator/health` | Reports config-server status | Monitoring |

## Task

Make config loading fail fast and retry, and expose config health.

## Code

```yaml
spring:
  config:
    import: "configserver:http://localhost:8888"
  cloud:
    config:
      fail-fast: true
      request-read-timeout: 5000
      retry:
        enabled: true
        max-attempts: 4
management:
  endpoints:
    web:
      exposure:
        include: health
```

## Run

```bash
mvn -pl demo-client spring-boot:run
```

Expected with the server down: repeated fetching, then `ConfigClientFailFastException`, exit `1`.

Expected with the server up:

```bash
curl localhost:8081/actuator/health
```

`clientConfigServer.status=UP`.

## Common mistake

`retry.max-attempts` without `retry.enabled=true` performs no retry.

Broken:

```yaml
retry:
  max-attempts: 4
```

Fix: add `enabled: true`.

## Part A: Theory behind the lab

Until now the client used `optional:`, so a dead server was silently ignored (Lab 3). Here we make the client strict.

| API | What it does |
|---|---|
| `spring.config.import=configserver:<url>` (no `optional:`) | If the server cannot be reached, startup fails. |
| `spring.cloud.config.fail-fast` | `true`: a failed fetch is fatal, and retry becomes possible. |
| `spring.cloud.config.retry.enabled` | Retry is **off** unless this is `true` (and `fail-fast` is `true`). |
| `spring.cloud.config.retry.max-attempts` | Tries per fetch before giving up. |
| `retry.initial-interval`, `multiplier`, `max-interval` | The wait between tries (ms). See the note below. |
| `spring.cloud.config.request-read-timeout` | ms to wait for the server's answer. |
| `spring.cloud.config.request-connect-timeout` | ms to open the connection (exists; not tested here). |
| `/actuator/health` | Adds a `clientConfigServer` component with the loaded property sources. Needs `health` exposed. |

Flow at startup:

```
fetch from server
  ok            -> start
  fails         -> retry enabled?  yes: try again, up to max-attempts
                -> still failing:  optional import -> start anyway (Lab 3)
                                   fail-fast or non-optional -> ConfigClientFailFastException, exit 1
```

The client asks for two environments (`default` and `dev`), so the attempts are counted twice: `max-attempts: 4` gave 8 "Fetching config" lines.

**Notes from my runs (5.1.1):**
- The number of attempts follows `max-attempts` (4 gave 8 fetch lines, 3 gave 6).
- The wait between attempts was **not visible**: all attempts ran within a few milliseconds even with `initial-interval=2000`. I do not know why. Do not rely on `initial-interval` yet.
- `request-read-timeout=1000` against a server that accepts but never answers: each attempt gave up after about one second.

Default vs. our code: by default the import is `optional:` or the client carries on, no retry runs, and no health component exists. We make the import strict, set fail-fast with retry, and add the health component.

## Part B: Play around with the lab

Run:

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl demo-client spring-boot:run        # server NOT running
```

Look for: several `Fetching config from server` lines, then `ConfigClientFailFastException: Could not locate PropertySource and the fail fast property is set, failing`, and exit code 1.

Then start the server and the client and call `curl localhost:8081/actuator/health`. Look for `"clientConfigServer":{"details":{"propertySources":[...]},"status":"UP"}`.

**Experiment 1 - another option: change `max-attempts`.** Run the client with `-Dspring-boot.run.arguments=--spring.cloud.config.retry.max-attempts=3`, server off. Result: 6 `Fetching` lines instead of 8. Why: tries are counted per environment (Part A).

**Experiment 2 - turn fail-fast off.** Use `--spring.cloud.config.fail-fast=false`, server off. Result: it still fails, with the message `...the resource is not optional, failing`, after only 2 fetches. Why: the import has no `optional:`, so a missing server is fatal anyway, but no retry runs.

**Experiment 3 - break it on purpose.** Put `optional:` back on the import, set `fail-fast: false`, and stop the server. Result: the client starts with default values and `/greeting` shows `no greeting`, as in Lab 3. Why: `optional:` hides the failure. `fail-fast=true` together with `optional:` was not tested here.
