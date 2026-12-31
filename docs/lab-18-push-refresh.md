# Lab 18 - Push refresh and notification extraction [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `POST /monitor` | Receives a webhook-style notification | Push refresh instead of polling |
| `PropertyPathNotificationExtractor` | Converts headers and JSON/form data to a notification | Custom webhook provider |
| `PropertyPathNotification(paths, repositoryUris)` | Tells the monitor which paths changed | Refresh matching services |
| `POST /actuator/busrefresh` | Publishes a refresh event to Spring Cloud Bus | Refresh all clients |
| `POST /actuator/busrefresh/{destination}` | Publishes refresh for one destination | One service or instance |
| `spring-cloud-starter-bus-amqp` | Adds RabbitMQ transport | AMQP/Spring Cloud Bus |
| `spring.rabbitmq.host/port` | Broker connection settings | RabbitMQ broker |

## Task

Add monitor and AMQP Bus dependencies, register a custom notification extractor, and expose `busrefresh`.

## Code

**`config-server/pom.xml`**

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-config-monitor</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-bus-amqp</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

**`demo-client/pom.xml`**

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-bus-amqp</artifactId>
</dependency>
```

**`LabPropertyPathNotificationExtractor.java`**

```java
@Component
class LabPropertyPathNotificationExtractor
        implements PropertyPathNotificationExtractor {

    @Override
    public PropertyPathNotification extract(
            HttpHeaders headers,
            Map<String, Object> request) {
        Object pathsObject = request.get("labPaths");
        if (pathsObject instanceof String paths) {
            return new PropertyPathNotification(paths);
        }
        return null;
    }
}
```

**Server `application.yml`**

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
management:
  endpoints:
    web:
      exposure:
        include: health,busrefresh
```

**Client `application.yml`**

```yaml
management:
  endpoints:
    web:
      exposure:
        include: refresh,health,env,busrefresh
```

## Run

Without RabbitMQ, Docker Desktop unavailable, and no broker:

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run

curl -u lab:lab-secret \
  -H 'Content-Type: application/json' \
  --data '{"labPaths":"config-repo/demo-dev.yml"}' \
  localhost:8888/monitor

curl -u lab:lab-secret -X POST \
  localhost:8888/actuator/busrefresh
```

Observed:

- `/actuator` lists `busrefresh` and `busrefresh/{*destinations}`.
- `/monitor` returned `401` for the custom JSON payload.
- `POST /actuator/busrefresh` returned `500` because RabbitMQ was not available.
- Server logs showed repeated `Connection refused` to `localhost:5672`.

Start RabbitMQ for real:

```bash
docker run --detach --name rabbitmq-lab \
  -p 5672:5672 -p 15672:15672 rabbitmq:4-management
```

## Common mistake

Do not assume `/busrefresh` or `/actuator/busrefresh` refreshes clients while RabbitMQ is off.

Broken run:

```bash
curl -X POST localhost:8888/actuator/busrefresh
```

Fix: start the broker, start at least one client, then POST to the bus endpoint.

## Part A: Theory behind the lab

**Default behavior**

Clients poll config only if `refresh` is called. `/monitor` is not an actuator endpoint; it is a webhook endpoint from Spring Cloud Config Monitor.

**What we change**

`PropertyPathNotificationExtractor.extract(headers, request)` converts a provider payload into `PropertyPathNotification`. The custom extractor recognizes `labPaths`.

The composite extractor also includes provider-specific extractors (GitHub, GitLab, Bitbucket, and others).

Spring Cloud Bus publishes one refresh event on the exchange/topic. Clients subscribed to the bus receive it and run refresh.

Call flow:

```text
git provider POST /monitor
  -> PropertyPathNotificationExtractor
  -> PropertyPathNotification(paths)
  -> PropertyPathNotifier
  -> Bus refresh event
  -> all matching clients refresh
```

Default vs. our code: no monitor dependency or bus binder exists. We add both, then add a custom extractor and expose `busrefresh`.

## Part B: Play around with the lab

With RabbitMQ:

**Experiment 1 - server bus refresh.** POST `/actuator/busrefresh`. Result: all clients receive `RefreshRemoteApplicationEvent` and refresh. Why: one bus event reaches the exchange subscribers.

**Experiment 2 - destination refresh.** POST `/actuator/busrefresh/demo:8081`. Result: only the matching destination refreshes. Why: the bus destination selector filters the event.

**Experiment 3 - break it on purpose.** Stop RabbitMQ and POST `/actuator/busrefresh`. Result: HTTP `500` or broker connection logs. Why: Bus needs a binder and broker connection; no broker means no distributed refresh.
