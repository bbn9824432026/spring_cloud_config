# Lab 03 - Config client

## APIs

| API | What it does | When to use it |
|---|---|---|
| `spring.config.import=optional:configserver:<url>` | Imports remote config before bean creation | Config client startup |
| `spring.application.name` | Selects `{application}` config | Every client |
| `spring.profiles.active` | Selects `{profile}` config | Environment-specific values |
| `spring.cloud.config.label` | Selects `{label}` config | Git branch/tag |
| `@Value("${key:default}")` | Injects a property with fallback | One field |
| `Environment.getProperty` | Reads typed properties at call time | Dynamic or typed reads |

## Task

Create `demo-client`, import server config, and expose `/greeting`.

## Code

```yaml
spring:
  application:
    name: demo
  profiles:
    active: dev
  config:
    import: "optional:configserver:http://localhost:8888"
  cloud:
    config:
      label: main
```

```java
@Value("${greeting:no greeting}")
private String greeting;

env.getProperty("demo.timeout", Integer.class, -1)
```

## Run

```bash
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
curl localhost:8081/greeting
```

Expected:

```json
{"greeting":"hello from demo-dev.yml","timeout":30,"debug":true}
```

## Common mistake

Using `optional:` hides server failures and starts with defaults.

Broken/weak import:

```yaml
spring.config.import: "optional:configserver:http://localhost:9999"
```

Fix the URL or remove `optional:` when remote config is required.

## Part A: Theory behind the lab

**`spring.config.import=optional:configserver:<url>`**
- Tells Spring Boot to load extra config from the server **before** the app context starts. This is the current way (no `bootstrap.yml` needed).
- `optional:` means: if the server is down, start anyway. Without it the app fails to start (Lab 8).
- The URL is the server address. Without a URL (`configserver:`), the client uses `http://localhost:8888`.

**`spring.application.name`**
- Sent to the server as `{application}`. The server returns `demo.yml` + `application.yml`.

**`spring.profiles.active`** (or `spring.cloud.config.profile`)
- Sent as `{profile}`. We set `dev`, so `demo-dev.yml` is added.
- `spring.cloud.config.profile` overrides it only for the config request, if you need them to differ.

**`spring.cloud.config.label`**
- Sent as `{label}` (a git branch or tag). The native backend ignores it.

**`@Value("${greeting:no greeting}")` and `Environment.getProperty(key, type, default)`**
- Server values look like normal local properties. Use `@Value` for one injected field, `Environment` for a typed read at call time.
- The text after `:` is the default when the key is missing.

Flow:

```
client starts
  -> reads application.yml (local): name=demo, profile=dev, import=configserver
  -> GET http://localhost:8888/demo/default/main    (log: profiles=[default])
  -> GET http://localhost:8888/demo/dev/main        (log: profiles=[dev])
  -> server values added as property sources
  -> beans are created, @Value is resolved
```

Priority: values from the server beat the client's local `application.yml`.

Default vs. our code: by default the client loads nothing from a server. The one `spring.config.import` line is what turns it on.

## Part B: Play around with the lab

Run (two terminals):

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
curl localhost:8081/greeting
```

Look for: `{"greeting":"hello from demo-dev.yml","timeout":30,"debug":true}` and the log line `Located environment: name=demo, profiles=[dev], label=main`.

**Experiment 1 - another profile.** Restart the client with `-Dspring-boot.run.arguments=--spring.profiles.active=default`. Result: `greeting` is `hello from demo.yml`, `debug` is `false`. Why: `demo-dev.yml` is no longer requested (Part A, profile).

**Experiment 2 - another option: use `spring.cloud.config.profile`.** Remove `spring.profiles.active` from the client yml and set `spring.cloud.config.profile: dev` under `spring.cloud.config`. Expect the same dev values from the server. Why: it sets only the profile sent to the server, not your local active profiles.

**Experiment 3 - break it on purpose.** Stop the config server, then start the client. Result: it starts, and `/greeting` returns `{"greeting":"no greeting","timeout":-1,"debug":false}`. Why: `optional:` hides the failure and the defaults after `:` take over. Remove `optional:` and the start fails (Lab 8).
