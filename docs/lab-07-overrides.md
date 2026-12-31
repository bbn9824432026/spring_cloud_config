# Lab 07 - Overrides

## APIs

| API | What it does | When to use it |
|---|---|---|
| `spring.cloud.config.server.overrides` | Adds a property source above server files | Force an operator value globally |

## Task

Add a server override for `demo.timeout`.

## Code

```yaml
spring:
  cloud:
    config:
      server:
        overrides:
          demo.timeout: 5
```

## Run

```bash
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
curl localhost:8081/greeting
curl localhost:8888/demo/dev
```

Expected: the client and server response show `demo.timeout=5`.

## Common mistake

Do not expect the server override to beat command-line or JVM properties.

Broken expectation:

```bash
java -Ddemo.timeout=77 -jar demo-client.jar
```

Fix: accept the Boot precedence: command line/system properties/environment variables beat server config.

## Part A: Theory behind the lab

**`spring.cloud.config.server.overrides`**
- A map on the **server**. Every key in it is sent to **every client**, whatever its name or profile.
- It sits at the top of the server's response (a property source named `overrides`), so it beats `demo-dev.yml`, `demo.yml` and `application.yml`.
- Use it for values the operator must force: a global timeout, a feature switch, a maintenance flag.

Priority on the **client** (high to low), as observed in this lab:

```
1. command-line args (--demo.timeout=77)
2. JVM system properties (-Ddemo.timeout=77), env vars (DEMO_TIMEOUT=77)
3. server "overrides"
4. server files: demo-dev.yml, demo.yml, application.yml
5. client's local application.yml
```

So the server's overrides win over the server's files and over the client's own `application.yml`, but not over command line, system properties or environment variables.

**Client flags `spring.cloud.config.allow-override`, `override-none`, `override-system-properties`**
- They decide how remote values rank against local ones.
- **With `spring.config.import` (what we use) they had no effect.** I tested all three; the order above did not change. Spring Boot's own rule (imported config is above local files, below command line, system properties and env) decides.
- They belong to the older bootstrap style of loading config. I did not test that style.

Default vs. our code: by default the server sends no overrides. We add one key.

## Part B: Play around with the lab

Run (two terminals):

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
curl localhost:8081/greeting
curl localhost:8888/demo/dev
```

Look for: `"timeout":5` (not 30), and a first property source `"name":"overrides","source":{"demo.timeout":"5"}` in the server JSON.

**Experiment 1 - remove the override.** Delete the `overrides` block, restart the server and client. Result: `timeout` is 30 again. Why: now `demo.yml` is the highest source that has the key.

**Experiment 2 - a different local source.** Start the client with `-Dspring-boot.run.arguments=--demo.timeout=77`. Result: `timeout` is 77. The same happens with `-Dspring-boot.run.jvmArguments=-Ddemo.timeout=77` and with the env var `DEMO_TIMEOUT=77`. Why: command line, system properties and env beat the server (priority list).

**Experiment 3 - break it on purpose.** Start the client with `-Dspring-boot.run.jvmArguments=-Ddemo.timeout=77` and `-Dspring-boot.run.arguments=--spring.cloud.config.override-system-properties=false`. Expected by the property name: the server value wins or the local wins differently. Result: still 77, the same as without the flag. Why: with `spring.config.import` this flag is ignored. Do not rely on it to protect a value; `overrides` cannot beat command line, system properties or env.
