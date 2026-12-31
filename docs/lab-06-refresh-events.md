# Lab 06 - Refresh events and ContextRefresher [custom]

## Part A: Theory behind the lab

A refresh publishes Spring events. Listen to them to run your own code after config changes (clear a cache, resize a pool, log an audit line).

| Customization point | What it gives you |
|---|---|
| `EnvironmentChangeEvent` | Published after the `Environment` has the new values. `getKeys()` is the set of changed keys. |
| `RefreshScopeRefreshedEvent` | Published after `@RefreshScope` beans were destroyed. `getName()` is `__refreshAll__` for a full refresh. |
| `ContextRefresher.refresh()` | Runs a full refresh from your code. Same as `POST /actuator/refresh`. Returns the changed keys. |
| `ContextRefresher.refreshEnvironment()` | Updates the `Environment` and re-binds `@ConfigurationProperties` only. `@RefreshScope` beans are **not** rebuilt. |

**How to register a listener:** put `@EventListener` on a method of any Spring bean; the parameter type picks the event. No interface and no config file.

**Order:**
- Events come in a fixed order (diagram below).
- Several listeners of the **same** event run in `@Order` sequence (lower number first). Without `@Order` the order is not guaranteed.

```
refresh() / POST /actuator/refresh
  1. fetch new config, update Environment
  2. EnvironmentChangeEvent       -> listener [1], then [2]   (@Order 1, 2)
  3. @ConfigurationProperties re-bound
  4. @RefreshScope beans destroyed
  5. RefreshScopeRefreshedEvent   -> listener [3]

refreshEnvironment() stops after step 3.
```

Default vs. our code: by default the events are published and nobody listens. We add listeners (output is the proof they ran) and a controller that calls `ContextRefresher` directly.

## Part B: Play around with the lab

Run (two terminals):

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
```

Change `greeting` in `config-repo/demo-dev.yml`, commit it, then:

```
curl -X POST localhost:8081/refresh-now
```

Look for these client log lines, in this order:

```
[1] environment changed: [config.client.version, greeting]
[2] audit: 2 key(s) changed
[3] refresh scope refreshed, name=__refreshAll__
```

**Experiment 1 - another method: `refreshEnvironment()`.** Change `greeting` again, commit, call `curl -X POST localhost:8081/refresh-env`, then `curl localhost:8081/greeting`. Result: log lines `[1]` and `[2]` only, no `[3]`, and `greeting` still shows the old value. Why: step 4 and 5 are skipped, so the `@RefreshScope` controller keeps its old `@Value`. A following `/refresh-now` shows the new value.

**Experiment 2 - change the order.** Swap the numbers: `@Order(2)` on the first listener and `@Order(1)` on the second. Result: `[2] audit` prints before `[1]`. Why: lower `@Order` runs first.

**Experiment 3 - break it on purpose.** Call `/refresh-now` when nothing changed. Result: `[]` is returned, but all three listeners still run, with an empty key set (`[1] environment changed: []`, `[2] audit: 0 key(s) changed`). Why: events are published on every refresh, not only on changes. Check `getKeys().isEmpty()` before doing costly work.
