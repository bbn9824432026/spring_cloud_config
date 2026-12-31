# Lab 09 - Server security [custom]

## Part A: Theory behind the lab

By default Spring Security is absent until the Security starter is added. After adding it, Boot creates a Basic-auth security chain. We replace that with our own `SecurityFilterChain`.

| Customization point | Default | What our code changes |
|---|---|---|
| `SecurityFilterChain` | Boot permits generated default behaviour | `/encrypt` and `/decrypt` require `ADMIN`; every other request requires authentication |
| `UserDetailsService` | No lab user | An in-memory `lab` user with role `ADMIN` |
| `PasswordEncoder` | Not needed without a custom user | BCrypt encodes `lab-secret` |

The request flow is:

```
client -> HTTP Basic header
       -> SecurityFilterChain
       -> authenticated? no  -> 401
       -> /encrypt or /decrypt + ADMIN? no -> 403
       -> config endpoint -> config server
```

Only one `SecurityFilterChain` wins in this app. Adding a second can create overlapping chains; use one chain and `requestMatchers` for rules.

The client properties `spring.cloud.config.username` and `password` add HTTP Basic credentials to config-server requests.

## Part B: Play around with the lab

Run the server and client in separate terminals:

```
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
```

Call these:

```bash
curl -i localhost:8888/demo/dev
curl -i -u lab:lab-secret localhost:8888/demo/dev
curl -u lab:lab-secret localhost:8081/greeting
```

Look for `401` first, `200` and the config JSON second, and `timeout: 5` in the client.

Observed run:

```
anonymous=401
wrong=401
authorized=200
{"greeting":"hello from demo-dev.yml","debug":true,"timeout":5}
```

**Experiment 1 - another role.** Remove `.roles("ADMIN")` and use `.roles("USER")`. Restart the server. `lab` can still read config, but `/encrypt` and `/decrypt` return `403`. Why: `ADMIN` no longer matches.

**Experiment 2 - wrong password.** Run `curl -u lab:wrong localhost:8888/demo/dev`. Result: `401`. Why: HTTP Basic authentication failed.

**Experiment 3 - break it on purpose.** Remove `spring.cloud.config.username` and `password` from the client. Restart it. It exits with `ConfigClientFailFastException`, while the server log sees 401. Why: the client is strict in Lab 8 and the server now rejects it.
