# Lab 17 - Custom Config Data SPI [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `ConfigDataLocationResolver<R>` | Resolves a `spring.config.import` location | A custom import prefix |
| `ConfigDataLocationResolver.isResolvable(...)` | Claims locations beginning with a prefix | Route `lab:` locations |
| `ConfigDataLocationResolver.resolve(...)` | Creates custom `ConfigDataResource` objects | One resource per import |
| `ConfigDataResource` | Identifies one custom config source | Carries import metadata |
| `ConfigDataLoader<R>` | Loads a resource into property sources | Parse or fetch custom config |
| `ConfigData` | Carries property sources loaded by the loader | Return custom properties |
| `MapPropertySource` | Adds a named map of properties | One small custom source |
| `META-INF/spring.factories` | Registers Boot SPI implementations | Load resolver and loader |

## Task

Add `lab:hello-from-loader` to `spring.config.import`, resolve it to `LabConfigDataResource`, and load `lab.custom.value` and `lab.custom.loaded` into a `lab-custom` property source.

## Code

**`LabConfigDataResource.java`**

```java
class LabConfigDataResource extends ConfigDataResource {
    private final String value;
}
```

**`LabConfigDataLocationResolver.java`**

```java
public class LabConfigDataLocationResolver
        implements ConfigDataLocationResolver<LabConfigDataResource>, Ordered {

    @Override
    public boolean isResolvable(
            ConfigDataLocationResolverContext context,
            ConfigDataLocation location) {
        return location.hasPrefix("lab:");
    }

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public List<LabConfigDataResource> resolve(
            ConfigDataLocationResolverContext context,
            ConfigDataLocation location) {
        return Collections.singletonList(
                new LabConfigDataResource(location.getValue()));
    }
}
```

**`LabConfigDataLoader.java`**

```java
public class LabConfigDataLoader
        implements ConfigDataLoader<LabConfigDataResource>, Ordered {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public ConfigData load(
            ConfigDataLoaderContext context,
            LabConfigDataResource resource) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("lab.custom.value", resource.getValue());
        values.put("lab.custom.loaded", true);
        return new ConfigData(Collections.singletonList(
                new MapPropertySource("lab-custom", values)));
    }
}
```

**`META-INF/spring.factories`**

```text
org.springframework.boot.context.config.ConfigDataLocationResolver=\
com.bbn.democlient.LabConfigDataLocationResolver
org.springframework.boot.context.config.ConfigDataLoader=\
com.bbn.democlient.LabConfigDataLoader
```

**`application.yml`**

```yaml
spring:
  config:
    import:
      - "lab:hello-from-loader"
      - "configserver:http://localhost:8888"
management:
  endpoints:
    web:
      exposure:
        include: refresh,health,env
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run

curl localhost:8081/actuator/env/lab.custom.value
curl localhost:8081/actuator/env/lab.custom.loaded
```

Both env calls contain:

```json
"source":"lab-custom"
"propertySources":[...,"lab-custom",...]
```

Actuator masks the actual values as `******`.

The live client also started and loaded:

```text
Located environment: name=demo, profiles=[default]
Located environment: name=demo, profiles=[dev]
```

## Common mistake

Registration in `META-INF/spring.factories` is required for each SPI class.

Broken:

```text
No spring.factories entry
```

Fix:

```text
org.springframework.boot.context.config.ConfigDataLocationResolver=\
com.bbn.democlient.LabConfigDataLocationResolver
org.springframework.boot.context.config.ConfigDataLoader=\
com.bbn.democlient.LabConfigDataLoader
```

## Part A: Theory behind the lab

**Resolver**

Boot calls `isResolvable` for each import. `lab:` returns true, so Boot calls `resolve` and receives `LabConfigDataResource`.

**Resource**

The resource identifies the custom source and carries `hello-from-loader`.

**Loader**

Boot passes the resource to `ConfigDataLoader.load`. The loader creates a `MapPropertySource` named `lab-custom`.

Call order:

```text
spring.config.import=lab:hello-from-loader
  -> resolver.isResolvable
  -> resolver.resolve
  -> LabConfigDataResource
  -> loader.isLoadable/load
  -> MapPropertySource("lab-custom")
  -> Environment
```

Default vs. our code: `lab:` locations are not recognized. We register a resolver and loader in `spring.factories`.

## Part B: Play around with the lab

Run:

```bash
curl localhost:8081/actuator/env/lab.custom.value
curl localhost:8081/actuator/env/lab.custom.loaded
```

**Experiment 1 - another import value.** Change `lab:hello-from-loader` to `lab:second-value`. Restart. Result: `/actuator/env/lab.custom.value` still names `lab-custom`; the unmasked value should be `second-value`.

**Experiment 2 - resource loading option.** Change `LabConfigDataLoader` to return `ConfigData.EMPTY`. Restart. Result: no `lab-custom` property source appears. Why: the loader produces no property sources.

**Experiment 3 - break it on purpose.** Remove the `ConfigDataLoader` entry from `spring.factories`. Restart. Result: no `lab-custom` source even though the resolver exists. Why: Boot can resolve the resource but no loader claims it.
