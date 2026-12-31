# Lab 01 - Config server shell

## APIs

| API | What it does | When to use it |
|---|---|---|
| `@EnableConfigServer` | Registers config-server endpoints and repositories | On the server main class |
| `spring.profiles.active=native` | Uses files instead of git | Local or test config |
| `spring.cloud.config.server.native.search-locations` | Sets folders/files for the native repository | Native backend |
| `server.port` | Sets the HTTP port | Use `8888` for config clients |

## Task

Create the Config Server module and serve `config-repo/application.yml`.

## Code

Enable the server and set the native search location:

```java
@EnableConfigServer
@SpringBootApplication
public class ConfigServerApplication {}
```

```yaml
server:
  port: 8888
spring:
  profiles:
    active: native
  cloud:
    config:
      server:
        native:
          search-locations: file:../config-repo
```

```yaml
# config-repo/application.yml
greeting: hello from shared application.yml
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl localhost:8888/demo/default
```

Expected: JSON containing `greeting: hello from shared application.yml`.

## Common mistake

A wrong search location produces an empty `propertySources` array rather than a startup error.

Broken:

```yaml
search-locations: file:../nope
```

Fix: use `file:../config-repo` when running from `config-server/`.

## Part A: Theory behind the lab

**`@EnableConfigServer`**
- Put it on your `@SpringBootApplication` class.
- It turns the app into a config server: it registers the HTTP endpoints and an `EnvironmentRepository` (the backend that holds the config).
- Use it on exactly one app: the server.

**`spring.profiles.active=native`**
- Default behaviour: with no profile, the server uses the **git** backend and needs `spring.cloud.config.server.git.uri`.
- `native` switches to the file-system backend. No git needed. Good for learning and quick tests.

**`spring.cloud.config.server.native.search-locations`**
- A list of folders (or `classpath:` / `file:` URLs) the server reads config files from.
- A relative `file:` path is relative to the working directory. `mvn -pl config-server spring-boot:run` runs in `config-server/`, so `../config-repo` is the project-level folder.

**`server.port`**
- Standard Boot property. Clients expect 8888 by default, so we keep it.

Flow of one request:

```
GET /demo/default
   -> server reads search-locations
   -> collects application.yml (shared by all apps)
   -> collects demo.yml / demo-default.yml (if they exist)
   -> returns JSON: name, profiles, label, propertySources[]
```

Default vs. our code: the default is git backend; we override it with `native`. The server's own `spring.application.name` (`config-server`) is not served to clients; it only names this app.

## Part B: Play around with the lab

Run:

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl localhost:8888/demo/default
```

Look for: `propertySources[0].name` is `file:../config-repo/application.yml`, and `greeting` is in its `source`.

**Experiment 1 - another app name and profile.** Run `curl localhost:8888/anything/prod`. Result: same `greeting`, `profiles` is `["prod"]`. Why: `application.yml` is shared by every app and profile.

**Experiment 2 - another option: two search locations.** Change the value to `file:../config-repo,classpath:/extra/`. Create `config-server/src/main/resources/extra/application.yml` with `greeting: from classpath`. Restart. Result: two property sources appear; the earlier location comes first and wins on clashes.

**Experiment 3 - break it.** Change the path to `file:../nope`. Restart and call `/demo/default`. Result: no error, `propertySources` is empty. A wrong path fails silently, so check this first when config is missing.
