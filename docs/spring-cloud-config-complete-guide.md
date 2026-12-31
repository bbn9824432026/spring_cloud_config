# Spring Cloud Config: Complete Guide

This guide combines Labs 1-18. It explains the APIs used in this project and how they fit together.

## 1. Versions and project structure

The project uses:

- Java 25
- Spring Boot 4.2.1
- Spring Cloud 2026.0.1
- Spring Cloud Config 5.1.1
- Maven

The project is split into one server and one client:

```text
spring_cloud_config/
  pom.xml
  config-repo/                 # Config files read by the server
  config-server/               # Serves config and its custom hooks
  demo-client/                 # Imports config and exposes /greeting
  docs/                        # One reference file per lab
```

Run the server and client in separate terminals:

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
```

## 2. How Spring Cloud Config works

The server reads configuration from a repository. The client imports that configuration during startup.

```text
config file
  -> Config Server EnvironmentRepository
  -> HTTP JSON or text response
  -> Config Client Config Data loader
  -> Spring Environment
  -> @Value or @ConfigurationProperties
```

The normal property loading shape is:

```text
GET /demo/dev/main
  -> application.yml
  -> demo.yml
  -> demo-dev.yml
  -> overrides
```

The property source near the top wins. In this project, the server override source has higher priority than the three git files.

## 3. Starting the server

### `@EnableConfigServer`

Add this annotation to the server main class:

```java
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}
```

It enables the Config Server endpoints and the repository beans.

Default server behavior uses git. The native profile switches the server to disk.

```yaml
spring:
  profiles:
    active: native
  cloud:
    config:
      server:
        native:
          search-locations: file:../config-repo
```

This lab later switched to git.

## 4. Server endpoints

### Environment endpoint

```text
/{application}/{profile}
/{application}/{profile}/{label}
```

Example:

```bash
curl http://localhost:8888/demo/dev
curl http://localhost:8888/demo/dev/main
```

The JSON response is useful for debugging because it shows each `propertySource` separately.

### Resource endpoints

```text
/{application}-{profile}.yml
/{application}-{profile}.properties
/{application}-{profile}.json
/{label}/{application}-{profile}.yml
```

Examples:

```bash
curl http://localhost:8888/demo-dev.yml
curl http://localhost:8888/demo-dev.properties
curl http://localhost:8888/demo-dev.json
```

These return one merged result instead of separate property sources.

### Plain-text resource endpoint

```text
/{name}/{profile}/{label}/** 
/{name}/{profile}/{path:.*}?useDefaultLabel=true
```

Plain-text resources support placeholder resolution:

```text
hello={greeting}
timeout={demo.timeout}
```

## 5. Application, profile, and label

Three values select the configuration:

| Value | Property | Server meaning |
|---|---|---|
| Application | `spring.application.name` | Selects `demo.yml` and `application.yml` |
| Profile | `spring.profiles.active` or `spring.cloud.config.profile` | Selects `demo-dev.yml` |
| Label | `spring.cloud.config.label` | Selects a git branch or tag |

Example:

```yaml
spring:
  application:
    name: demo
  profiles:
    active: dev
  cloud:
    config:
      label: main
```

The server requested in this project is:

```text
/demo/dev/main
```

## 6. Starting a client

Spring Boot 4 uses `spring.config.import`.

```yaml
spring:
  config:
    import: "configserver:http://localhost:8888"
```

`optional:` prevents startup failure:

```yaml
spring:
  config:
    import: "optional:configserver:http://localhost:8888"
```

Without `optional:`, an unreachable server can stop startup.

### Reading properties

`@Value` injects one property:

```java
@Value("${greeting:no greeting}")
private String greeting;
```

`Environment` reads properties at call time:

```java
env.getProperty("demo.timeout", Integer.class, -1)
```

`@ConfigurationProperties` groups typed settings:

```java
@ConfigurationProperties(prefix = "demo")
class DemoProperties {
    private boolean debug;

    public boolean isDebug() {
        return debug;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }
}
```

Register it with:

```java
@EnableConfigurationProperties(DemoProperties.class)
```

## 7. Git backend

The server's normal git settings are:

```yaml
spring:
  cloud:
    config:
      server:
        git:
          uri: file:${user.dir}/../config-clone
          search-paths: config-repo
          default-label: main
          clone-on-start: true
          refresh-rate: 0
          timeout: 5
          force-pull: true
```

Important properties:

| Property | Meaning |
|---|---|
| `uri` | Git repository location |
| `search-paths` | Config folders inside the repository |
| `default-label` | Branch/tag used when no label is sent |
| `clone-on-start` | Clone while the server starts |
| `refresh-rate` | Seconds between git fetches; `0` fetches every request |
| `timeout` | Transport timeout |
| `force-pull` | Reset local changes to the remote branch |
| `skip-ssl-validation` | Disables TLS validation; unsafe for normal use |

Only committed files are normally served. An uncommitted file is not a config update.

For a real remote repository, use its HTTPS or SSH URI instead of the local `config-clone`.

## 8. Property precedence

The server's override source is first in this project:

```yaml
spring:
  cloud:
    config:
      server:
        overrides:
          demo.timeout: 5
```

Observed client priority, highest to lowest:

```text
command line
JVM system properties
environment variables
server overrides
server application/profile files
client local application.yml
```

Example:

```bash
java -Ddemo.timeout=77 -jar demo-client.jar
DEMO_TIMEOUT=77 mvn -pl demo-client spring-boot:run
mvn -pl demo-client spring-boot:run \
  -Dspring-boot.run.arguments=--demo.timeout=77
```

The client flags `allow-override`, `override-none`, and `override-system-properties` did not change this behavior with `spring.config.import`.

## 9. Runtime refresh

Expose the refresh endpoint:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: refresh
```

A refresh request is:

```bash
curl -X POST http://localhost:8081/actuator/refresh
```

### `@RefreshScope`

Use it on a bean that copies config into fields:

```java
@RefreshScope
@RestController
class GreetingController {
    @Value("${greeting:no greeting}")
    private String greeting;
}
```

On refresh:

1. The client fetches config again.
2. The Spring `Environment` is updated.
3. `@ConfigurationProperties` beans are rebound.
4. `@RefreshScope` beans are destroyed.
5. They are rebuilt on their next use.

Beans using `Environment.getProperty(...)` are already live and do not need `@RefreshScope`.

## 10. Refresh customization

### `EnvironmentChangeEvent`

Published after config values enter the `Environment`.

```java
@EventListener
void changed(EnvironmentChangeEvent event) {
    log.info("Changed keys: {}", event.getKeys());
}
```

### `RefreshScopeRefreshedEvent`

Published after refresh-scope beans are rebuilt/destroyed.

```java
@EventListener
void scopeRefreshed(RefreshScopeRefreshedEvent event) {
    log.info("Scope: {}", event.getName());
}
```

### `ContextRefresher`

It can start a refresh from Java:

```java
Set<String> refresh() {
    return refresher.refresh();
}

Set<String> refreshEnvironment() {
    return refresher.refreshEnvironment();
}
```

- `refresh()` performs a complete refresh.
- `refreshEnvironment()` updates the environment but does not rebuild `@RefreshScope` beans.

Several listeners for the same event are ordered with `@Order`. Lower values run first.

## 11. Client resilience

Required config can fail fast:

```yaml
spring:
  config:
    import: "configserver:http://localhost:8888"
  cloud:
    config:
      fail-fast: true
      request-connect-timeout: 2000
      request-read-timeout: 5000
      retry:
        enabled: true
        max-attempts: 4
        initial-interval: 500
        multiplier: 2
        max-interval: 4000
```

Behavior:

```text
server available -> start
server unavailable -> retry if enabled
fail-fast true -> stop after retry limit
optional import -> continue with defaults
```

In this project, `max-attempts: 4` produced two times as many fetch lines because the client requests both `default` and `dev` environments.

The config-server health indicator adds a `clientConfigServer` component in `/actuator/health`.

## 12. Security

The server uses a custom `SecurityFilterChain`:

```java
@Bean
SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/encrypt", "/decrypt").hasRole("ADMIN")
            .anyRequest().authenticated())
        .httpBasic(Customizer.withDefaults())
        .csrf(csrf -> csrf.disable());
    return http.build();
}
```

The in-memory lab user is:

```text
username: lab
password: lab-secret
role: ADMIN
```

The client sends it with:

```yaml
spring:
  cloud:
    config:
      username: lab
      password: lab-secret
```

Status codes:

- `401`: authentication missing or wrong.
- `403`: authenticated but role/authorization is wrong.
- `200`: request accepted.

Do not keep passwords or private keys in source code in a real system.

## 13. Encryption

The server can encrypt text:

```bash
curl -u lab:lab-secret \
  -H 'Content-Type: text/plain' \
  --data-binary 's3cr3t-value' \
  http://localhost:8888/encrypt
```

Store the result in config:

```yaml
demo:
  secret: "{cipher}LAB-Y3VzdG9tLXNlY3JldA=="
```

The server decrypts `{cipher}` values before returning them to clients.

Symmetric configuration example:

```yaml
encrypt:
  key: lab-encryption-key-32-characters-long
```

Plain YAML values need no marker.

### Custom encryption

`TextEncryptorLocator.locate(keys)` chooses a Spring Security `TextEncryptor`.

```java
@Bean
@Primary
TextEncryptorLocator customLocator() {
    return keys -> labEncryptor;
}
```

`EnvironmentEncryptor` can rewrite the complete environment:

```java
@Bean
@Primary
EnvironmentEncryptor customEnvironmentEncryptor(
        TextEncryptorLocator locator) {
    return environment -> {
        // copy property sources and decrypt custom values
        return environment;
    };
}
```

The lab custom encryption uses Base64. It is not secure encryption and is only for learning.

## 14. Custom EnvironmentRepository

`EnvironmentRepository.findOne(application, profile, label)` is the main server extension interface:

```java
Environment findOne(
    String application,
    String profile,
    String label);
```

Create it with:

```java
Environment environment =
    new Environment(application, new String[] { profile }, label, null, null);

environment.add(new PropertySource("memory", values));
```

Implement `Ordered` to control repository order:

```java
@Override
public int getOrder() {
    return 100;
}
```

`CompositeEnvironmentRepository` combines repositories:

```java
List<EnvironmentRepository> repositories = new ArrayList<>();
repositories.add(memory);
repositories.add(fallback);

return new CompositeEnvironmentRepository(repositories, false);
```

Use a mutable list because the composite sorts it. `List.of(...)` throws `UnsupportedOperationException`.

The constructor's `failOnError` argument controls whether one repository failure stops the complete response.

## 15. Plain-text resource repository

`ResourceRepository.findOne(name, profile, label, path)` returns a Spring `Resource`.

```java
@Bean
@Primary
ResourceRepository customResourceRepository() {
    return (name, profile, label, path) ->
        new ByteArrayResource(textBytes);
}
```

Use it for:

- Templates
- Shell configuration
- Certificates
- Binary or plain files

The resource controller can resolve placeholders before returning text.

## 16. Custom server auto-configuration

Server backend auto-config uses:

- `@AutoConfiguration`
- `@ConfigurationProperties`
- `@EnableConfigurationProperties`
- `@ConditionalOnProperty`
- `@ConditionalOnMissingBean`
- `META-INF/spring/...AutoConfiguration.imports`

Example:

```java
@AutoConfiguration
@EnableConfigurationProperties(LabMemoryProperties.class)
@ConditionalOnProperty(
    prefix = "lab.memory",
    name = "enabled",
    matchIfMissing = true)
class LabMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(EnvironmentRepository.class)
    MemoryEnvironmentRepository memory(
            LabMemoryProperties properties) {
        return new MemoryEnvironmentRepository(properties);
    }
}
```

Registration:

```text
META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

It must contain:

```text
com.bbn.configserver.LabMemoryAutoConfiguration
```

`@ConditionalOnMissingBean` makes the default replaceable.

`EnvironmentRepositoryFactory<T,P>` is the server factory customization interface for packaged backend types.

## 17. Git HTTP and SSH customization

Git transport properties change JGit behavior:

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
          private-key: ...
          known-hosts-file: ...
          host-key-algorithm: ...
          strict-host-key-checking: true
```

For HTTP transport:

```java
@Bean
HttpClient4BuilderCustomizer labGitHttpCustomizer() {
    return builder -> {
        builder.setMaxConnTotal(20);
        builder.setMaxConnPerRoute(10);
    };
}
```

JGit 7.8 in this project does not expose `TransportConfigCallback`.

Do not disable SSL validation in production.

## 18. Client HTTP customization

Fixed headers can be configured with:

```yaml
spring:
  cloud:
    config:
      headers:
        X-Lab-Client: demo-client-16
```

A request interceptor can add or rewrite request headers:

```java
@Component
class ConfigHttpInterceptor
        implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution)
            throws IOException {
        request.getHeaders()
            .set("X-Lab-Interceptor", "interceptor-ran");
        return execution.execute(request, body);
    }
}
```

In Spring Cloud Config 5.1.1, the live loader uses a `RestClient` behind `ConfigServerRestClientHolder`.

The older `ConfigClientRequestTemplateFactory` customization point still creates `RestTemplate` requests and accepts `ClientHttpRequestInterceptor`.

## 19. Custom Config Data source

A custom config location uses the Boot Config Data SPI.

### Location resolver

```java
public interface ConfigDataLocationResolver<R>
        extends org.springframework.core.Ordered {

    boolean isResolvable(
        ConfigDataLocationResolverContext context,
        ConfigDataLocation location);

    List<R> resolve(
        ConfigDataLocationResolverContext context,
        ConfigDataLocation location);
}
```

### Resource

```java
class LabConfigDataResource extends ConfigDataResource {
    private final String value;
}
```

### Loader

```java
public interface ConfigDataLoader<R> {
    ConfigData load(
        ConfigDataLoaderContext context,
        R resource);
}
```

Register both in:

```text
META-INF/spring.factories
```

```text
org.springframework.boot.context.config.ConfigDataLocationResolver=\
com.bbn.democlient.LabConfigDataLocationResolver
org.springframework.boot.context.config.ConfigDataLoader=\
com.bbn.democlient.LabConfigDataLoader
```

Example import:

```yaml
spring:
  config:
    import:
      - "lab:hello-from-loader"
      - "configserver:http://localhost:8888"
```

The loader creates:

```text
lab.custom.value=hello-from-loader
lab.custom.loaded=true
```

Boot calls:

```text
isResolvable
  -> resolve
  -> ConfigDataResource
  -> ConfigDataLoader.load
  -> ConfigData
  -> Spring PropertySources
```

## 20. Push refresh and Spring Cloud Bus

`/monitor` receives change notifications.

```bash
curl -u lab:lab-secret \
  -H 'Content-Type: application/json' \
  --data '{"labPaths":"config-repo/demo-dev.yml"}' \
  http://localhost:8888/monitor
```

`PropertyPathNotificationExtractor` converts provider payloads:

```java
PropertyPathNotification extract(
    HttpHeaders headers,
    Map<String, Object> request);
```

The notification can contain:

- Changed property paths
- Repository URIs

The monitor refresh notifier finds matching services and publishes the refresh event.

Spring Cloud Bus sends refresh events over a broker.

Dependencies:

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-bus-amqp</artifactId>
</dependency>
```

Actuator endpoints:

```text
POST /actuator/busrefresh
POST /actuator/busrefresh/{destination}
```

RabbitMQ settings:

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
```

Start RabbitMQ:

```bash
docker run --detach --name rabbitmq-lab \
  -p 5672:5672 -p 15672:15672 rabbitmq:4-management
```

Without RabbitMQ:

- The server starts but cannot declare and bind its Bus resources.
- `POST /actuator/busrefresh` can return `500`.
- Clients cannot receive distributed refresh events.

## 21. Customization summary

| Customization point | API | Purpose |
|---|---|---|
| Server security | `SecurityFilterChain` | Authentication and authorization |
| Encryption text | `TextEncryptorLocator`, `TextEncryptor` | Choose encryption algorithm/key |
| Environment decrypt | `EnvironmentEncryptor` | Rewrite all config values |
| Server repository | `EnvironmentRepository` | Add a config backend |
| Repository priority | `Ordered` | Set composite precedence |
| Composite backend | `CompositeEnvironmentRepository` | Merge several repositories |
| Plain text | `ResourceRepository` | Return a file/template |
| Backend auto-config | `@AutoConfiguration`, imports, conditions | Package a replaceable backend |
| Git HTTP | `HttpClient4BuilderCustomizer` | Customize HTTP transport |
| Client HTTP | `ClientHttpRequestInterceptor` | Add/log/rewrite config requests |
| Config Data import | `ConfigDataLocationResolver` | Recognize a custom import prefix |
| Config Data loader | `ConfigDataLoader` | Load a custom resource |
| Refresh listener | `EnvironmentChangeEvent` | React to key changes |
| Refresh scope listener | `RefreshScopeRefreshedEvent` | React after scoped beans refresh |
| Programmatic refresh | `ContextRefresher` | Refresh from Java |
| Push webhook | `PropertyPathNotificationExtractor` | Parse provider payload |

## 22. Configuration property summary

### Server

```text
server.port
spring.profiles.active
spring.cloud.config.server.native.search-locations
spring.cloud.config.server.git.uri
spring.cloud.config.server.git.search-paths
spring.cloud.config.server.git.default-label
spring.cloud.config.server.git.clone-on-start
spring.cloud.config.server.git.refresh-rate
spring.cloud.config.server.git.timeout
spring.cloud.config.server.git.force-pull
spring.cloud.config.server.git.skip-ssl-validation
spring.cloud.config.server.git.ignore-local-ssh-settings
spring.cloud.config.server.overrides
encrypt.key
spring.cloud.config.server.encrypt.enabled
management.endpoints.web.exposure.include
```

### Client

```text
spring.application.name
spring.profiles.active
spring.config.import
spring.cloud.config.profile
spring.cloud.config.label
spring.cloud.config.username
spring.cloud.config.password
spring.cloud.config.headers
spring.cloud.config.fail-fast
spring.cloud.config.request-connect-timeout
spring.cloud.config.request-read-timeout
spring.cloud.config.retry.enabled
spring.cloud.config.retry.max-attempts
spring.cloud.config.retry.initial-interval
spring.cloud.config.retry.multiplier
spring.cloud.config.retry.max-interval
```

## 23. Common mistakes

**Wrong native path**

Native file paths are relative to the server working directory.

**Wrong git repository**

Do not point the server at the working repository if the server may check out branches and reset it. Use a separate clone or real remote.

**Missing committed file**

Git config is read from the repository commit, not uncommitted working files.

**Missing `@RefreshScope`**

An `@Value` field inside a normal bean does not update on refresh.

**Using `refreshEnvironment()` for a refresh-scope bean**

It updates the Environment but does not rebuild `@RefreshScope` beans.

**Setting retry properties but forgetting `enabled=true`**

Retry is disabled unless `spring.cloud.config.retry.enabled=true`.

**Using `optional:` for required config**

It hides server startup failures and starts with local or missing properties.

**No `@Primary` for a replacement bean**

Several beans of the same interface become ambiguous.

**Passing `List.of(...)` to composite repository**

`CompositeEnvironmentRepository` sorts its list, so use a mutable `ArrayList`.

**Using `List.of(...)` for custom repository configuration elsewhere**

Use mutable lists wherever a framework sorts the collection.

**Disabling SSL validation**

Use trusted certificates outside controlled labs.

**Stopping RabbitMQ**

Spring Cloud Bus has no distributed refresh if the broker is unavailable.

**Changing only the application endpoint**

Bus refresh publishes remote application events. It does not make a client start or create a connection.

## 24. Lab index

| Lab | Topic | Documentation |
|---|---|---|
| 1 | Config server shell | [lab-01-config-server-shell.md](lab-01-config-server-shell.md) |
| 2 | Server endpoints | [lab-02-server-endpoints.md](lab-02-server-endpoints.md) |
| 3 | Config client | [lab-03-config-client.md](lab-03-config-client.md) |
| 4 | Git backend | [lab-04-git-backend.md](lab-04-git-backend.md) |
| 5 | Runtime refresh | [lab-05-runtime-refresh.md](lab-05-runtime-refresh.md) |
| 6 | Refresh events | [lab-06-refresh-events.md](lab-06-refresh-events.md) |
| 7 | Overrides | [lab-07-overrides.md](lab-07-overrides.md) |
| 8 | Resilience | [lab-08-client-resilience.md](lab-08-client-resilience.md) |
| 9 | Security | [lab-09-server-security.md](lab-09-server-security.md) |
| 10 | Encryption | [lab-10-config-encryption.md](lab-10-config-encryption.md) |
| 11 | Custom encryption | [lab-11-custom-encryption.md](lab-11-custom-encryption.md) |
| 12 | Custom repositories | [lab-12-custom-environment-repository.md](lab-12-custom-environment-repository.md) |
| 13 | Plain-text resources | [lab-13-custom-resource-repository.md](lab-13-custom-resource-repository.md) |
| 14 | Backend auto-config | [lab-14-memory-auto-config.md](lab-14-memory-auto-config.md) |
| 15 | Git transport | [lab-15-git-transport-customization.md](lab-15-git-transport-customization.md) |
| 16 | Client HTTP | [lab-16-client-http-customization.md](lab-16-client-http-customization.md) |
| 17 | Config Data SPI | [lab-17-custom-config-data-spi.md](lab-17-custom-config-data-spi.md) |
| 18 | Push refresh | [lab-18-push-refresh.md](lab-18-push-refresh.md) |
