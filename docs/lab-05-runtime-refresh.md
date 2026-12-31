# Lab 05 - Runtime refresh

## Part A: Theory behind the lab

By default the client reads the server **once, at startup**. Changing the config later changes nothing in a running client. Refresh fixes that without a restart.

**`/actuator/refresh`**
- `POST` only. Hidden by default; show it with `management.endpoints.web.exposure.include: refresh`.
- It fetches the config again from the server, updates the `Environment`, and returns the list of keys that changed.

**`@RefreshScope`**
- On a bean: the bean is a proxy. On refresh the real instance is thrown away and rebuilt on next use, so `@Value` fields are read again.
- Use it on beans that copy config into fields.

**`@ConfigurationProperties`**
- Needs no `@RefreshScope`. After a refresh the existing bean is re-bound in place through its **setters**.
- Register it with `@EnableConfigurationProperties(DemoProperties.class)`.

**`Environment`**
- Always live. `env.getProperty(...)` returns the new value after refresh.

Flow:

```
change file -> git commit (server serves it)
POST /actuator/refresh
  -> client fetches new config from the server
  -> Environment updated; response lists changed keys
  -> @ConfigurationProperties beans re-bound
  -> @RefreshScope beans destroyed, rebuilt on next call
```

Default vs. our code: by default there is no refresh endpoint and nothing re-reads values. We expose the endpoint and mark the bean.

## Part B: Play around with the lab

Run (two terminals):

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
curl localhost:8081/greeting
```

Then change `greeting` in `config-repo/demo-dev.yml`, `git commit` it, and run:

```
curl -X POST localhost:8081/actuator/refresh
curl localhost:8081/greeting
```

Look for: the refresh response lists `greeting`, and `/greeting` shows the new value. (Undo the test commit afterwards: `git reset --hard HEAD~1`, then `rm -rf config-clone && git clone . config-clone`.)

**Experiment 1 - other values refresh too.** Also change `demo.timeout` and `demo.debug`. Result: after refresh, `timeout` (read from `Environment`) and `debug` (`@ConfigurationProperties`) both update. Why: both are live (Part A).

**Experiment 2 - before the refresh.** Commit a change but do not call refresh. Result: `/greeting` is still the old value. Why: the client only reads at startup and on refresh.

**Experiment 3 - break it on purpose.** Delete `@RefreshScope` from `GreetingController`, restart, change `greeting`, refresh. Result: the refresh response still lists `greeting`, but `/greeting` shows the old value. Why: the `@Value` field was set once when the bean was built and nothing rebuilds it. Also, `GET /actuator/refresh` returns 405; it must be `POST`.
