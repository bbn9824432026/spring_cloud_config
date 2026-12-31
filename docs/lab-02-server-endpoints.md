# Lab 02 - Server endpoints

## APIs

| API | What it does | When to use it |
|---|---|---|
| `/{app}/{profile}` | Returns JSON with separate property sources | Debugging precedence |
| `/{app}/{profile}/{label}` | Same response for a branch/tag | Git labels |
| `/{app}-{profile}.yml` | Returns merged YAML | Plain YAML consumption |
| `/{app}-{profile}.properties` | Returns flat properties | `.properties` consumers |
| `/{app}-{profile}.json` | Returns merged JSON | JSON consumers |

## Task

Add app/profile files to `config-repo/` and call the JSON and resource endpoints.

## Code

```yaml
# config-repo/demo.yml
greeting: hello from demo.yml
demo:
  timeout: 30
```

```yaml
# config-repo/demo-dev.yml
greeting: hello from demo-dev.yml
demo:
  debug: true
```

## Run

```bash
mvn -pl config-server spring-boot:run
curl localhost:8888/demo/dev
curl localhost:8888/demo-dev.yml
curl localhost:8888/demo-dev.properties
curl localhost:8888/demo-dev.json
```

Expected: the JSON response lists `demo-dev.yml`, `demo.yml`, and `application.yml`; merged YAML contains `greeting: hello from demo-dev.yml`.

## Common mistake

A typo in the profile returns HTTP `200` with fallback files rather than an error.

```bash
curl localhost:8888/demo-prod.yml
```

Fix: use `/demo/dev` or `/demo/{profile}` and inspect `propertySources[].name`.

## Part A: Theory behind the lab

The server exposes the same config in two shapes.

**Environment endpoint (JSON, with sources)**
- `/{application}/{profile}` and `/{application}/{profile}/{label}`
- Shows every property source separately, highest priority first. Use it to debug where a value comes from.

**Resource endpoints (flattened, one merged view)**
- `/{application}-{profile}.yml`, `.properties`, `.json`
- And `/{label}/{application}-{profile}.yml`
- Merges all sources into one document. Use it when a tool wants a plain file.

Which files are read for `GET /demo/dev`:

```
demo-dev.yml        <- highest priority (app + profile)
demo.yml            <- app, any profile
application.yml     <- every app (lowest)
```

Rules:
- The first source that defines a key wins. So `greeting` comes from `demo-dev.yml`.
- `{profile}` can be a comma list: `dev,default`.
- `{label}` selects a git branch/tag. The native backend ignores it (we use it for real in Lab 4).
- An unknown profile or app is not an error. You just get the files that do exist (`demo.yml`, `application.yml`).

Default vs. our code: nothing to configure here. The endpoints exist as soon as `@EnableConfigServer` is on. We only add files to `config-repo/`.

## Part B: Play around with the lab

Run:

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl localhost:8888/demo/dev
curl localhost:8888/demo-dev.yml
```

Look for: three property sources in the JSON, and `greeting: hello from demo-dev.yml` in the YAML.

**Experiment 1 - another output format.** Call `/demo-dev.properties` and `/demo-dev.json`. Result: same values as flat `demo.timeout: 30` lines, or nested JSON `{"demo":{"timeout":30,"debug":true}}`. Why: all resource endpoints use the same merged result, only the format differs (Part A).

**Experiment 2 - add a label.** Call `/main/demo-dev.yml`. Result: identical to without the label. Why: the native backend ignores labels.

**Experiment 3 - break it on purpose.** Call `/demo-prod.yml`. Result: HTTP 200, with `greeting: hello from demo.yml` and no `debug` key. Why: no `demo-prod.yml` exists, so the server silently falls back to `demo.yml` and `application.yml`. A typo in a profile name never fails.
