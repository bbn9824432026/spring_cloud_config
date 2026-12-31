# Lab 15 - Git transport customization [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `spring.cloud.config.server.git.timeout` | Sets JGit transport timeout | Slow or unreachable remotes |
| `spring.cloud.config.server.git.force-pull` | Resets local clone changes to remote | Server clones must never keep local edits |
| `spring.cloud.config.server.git.skip-ssl-validation` | Disables TLS certificate validation | Temporary/self-signed lab use only |
| `spring.cloud.config.server.git.ignore-local-ssh-settings` | Ignores local SSH configuration | Explicit JGit SSH settings |
| `spring.cloud.config.server.git.private-key` | Sets an SSH private key | SSH authentication |
| `spring.cloud.config.server.git.known-hosts-file` | Sets SSH known-hosts file | Host verification |
| `HttpClient4BuilderCustomizer.customize(builder)` | Customizes the Apache HTTP client | HTTP connection pool or transport behavior |

JGit 7.8.1 removed or moved `TransportConfigCallback` from the class path; this lab does not guess an API that is not present. The verified customization point is `HttpClient4BuilderCustomizer`.

## Task

Add git timeout, force-pull, SSL, and SSH properties. Add an Apache HTTP builder customizer.

## Code

**`application.yml`**

```yaml
spring:
  cloud:
    config:
      server:
        git:
          timeout: 5
          force-pull: true
          skip-ssl-validation: false
          ignore-local-ssh-settings: false
```

**`GitHttpCustomizer.java`**

```java
@Configuration
class GitHttpCustomizer {

    @Bean
    HttpClient4BuilderCustomizer labGitHttpCustomizer() {
        return builder -> {
            builder.setMaxConnTotal(20);
            builder.setMaxConnPerRoute(10);
        };
    }
}
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

Check startup/log output for a successful git fetch and the memory of property values.

I did not print a customizer log. Its bean is valid and compiles, but `HttpClient4BuilderCustomizer` is only called for an HTTP JGit repository. The lab's `file:` clone did not exercise that HTTP branch, so no runtime output proves the customizer ran.

## Common mistake

Do not set `skip-ssl-validation=true` for normal production.

Broken:

```yaml
skip-ssl-validation: true
```

Fix: keep it false and import/configure a trusted CA. Only use it temporarily for a controlled lab.

## Part A: Theory behind the lab

**Default behavior**

JGit clones/pulls with normal repository settings. HTTP may use the default Apache client settings.

**What we change**

`force-pull=true` makes the server reset local changes to the remote.

`timeout=5` sets the JGit transport timeout.

`skip-ssl-validation=false` keeps certificate validation enabled.

`ignore-local-ssh-settings=false` leaves local SSH settings available; set private-key, known-hosts, host-key, or strict-host-key-checking for explicit SSH behavior.

`HttpClient4BuilderCustomizer` customizes HTTP client builder settings for HTTP remotes.

Call flow:

```text
git request
  -> JGit repository
  -> file or HTTP/SSH transport
  -> HTTP customizer only for HTTP
  -> fetch/clone
  -> force-pull or normal pull
```

## Part B: Play around with the lab

Run:

```bash
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

**Experiment 1 - force-pull.** Make a dirty change in `config-clone`, call the server. Result: `force-pull=true` resets the clone to origin/main. Why: force-pull discards local changes.

**Experiment 2 - timeout.** Set `timeout: 1` and use an unreachable HTTP git URI. Restart. Result: JGit fails sooner. Why: transport timeout limits network waits.

**Experiment 3 - break it on purpose.** Set `skip-ssl-validation=true` against an untrusted HTTPS server. Result: TLS certificate validation is bypassed, and the server may fetch; restore `false` immediately. Why: this is intentionally unsafe and should not be kept.
