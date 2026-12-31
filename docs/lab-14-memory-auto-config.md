# Lab 14 - Custom backend auto-configuration [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `@AutoConfiguration` | Marks a Boot auto-configuration class | Add beans through `imports` |
| `META-INF/spring/...AutoConfiguration.imports` | Lists auto-config classes | Register this lab's class |
| `@ConditionalOnMissingBean` | Creates a bean only when no matching bean exists | Replaceable default |
| `@ConditionalOnProperty` | Enables a bean based on configuration | Enable/disable the backend |
| `@ConfigurationProperties` | Binds typed properties | Greeting and enabled flag |
| `@EnableConfigurationProperties` | Registers the properties bean | Auto-config local properties |
| `EnvironmentRepositoryFactory<T,P>` | Server factory customization hook | One factory for a packaged backend |

This lab packages the memory `EnvironmentRepository` as an auto-config bean.

## Task

Create `LabMemoryProperties`, `LabMemoryAutoConfiguration`, and register the auto-config in `META-INF/spring/...AutoConfiguration.imports`.

## Code

**`LabMemoryProperties.java`**

```java
@ConfigurationProperties(prefix = "lab.memory")
class LabMemoryProperties {
    private boolean enabled = true;
    private String greeting = "hello from auto-config";
}
```

**`LabMemoryAutoConfiguration.java`**

```java
@AutoConfiguration
@EnableConfigurationProperties(LabMemoryProperties.class)
@ConditionalOnProperty(prefix = "lab.memory", name = "enabled", matchIfMissing = true)
class LabMemoryAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(EnvironmentRepository.class)
    MemoryEnvironmentRepository labMemoryEnvironmentRepository(
            LabMemoryProperties properties) {
        return new MemoryEnvironmentRepository(properties);
    }
}
```

**`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`**

```text
com.bbn.configserver.LabMemoryAutoConfiguration
```

**`application.yml`**

```yaml
lab:
  memory:
    enabled: true
    greeting: hello from auto-config
```

**`MemoryEnvironmentRepository.java`**

```java
class MemoryEnvironmentRepository implements EnvironmentRepository, Ordered {
    private final LabMemoryProperties properties;

    MemoryEnvironmentRepository(LabMemoryProperties properties) {
        this.properties = properties;
    }

    // findOne adds values using properties.getGreeting()
}
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

Observed enabled output:

```text
"name":"memory"
"lab.source":"memory"
"greeting":"hello from auto-config"
```

Start disabled:

```bash
mvn -pl config-server spring-boot:run \
  -Dspring-boot.run.arguments=--lab.memory.enabled=false
```

Observed:

```text
No "memory" property source
greeting comes from demo-dev.yml and demo.yml
```

## Common mistake

A matching bean existing anywhere can prevent `@ConditionalOnMissingBean`.

Broken assumption:

```java
@Bean
MemoryEnvironmentRepository memory(...) // always created
```

Fix: keep the custom implementation conditional, and override it by defining an `EnvironmentRepository` bean earlier or in user configuration.

## Part A: Theory behind the lab

**Default behavior**

Spring Boot finds auto-config classes in the imports file and creates beans only if conditions pass.

**What we change**

The auto-config is loaded from `AutoConfiguration.imports`. `@ConditionalOnProperty` disables the whole backend at `lab.memory.enabled=false`.

`@ConditionalOnMissingBean(EnvironmentRepository.class)` allows the memory bean only when no repository bean is present. It is replaceable by a user bean.

Typed properties come from `LabMemoryProperties`.

Flow:

```text
Boot starts
  -> reads .imports
  -> loads LabMemoryAutoConfiguration
  -> property enabled=true
  -> no EnvironmentRepository? create MemoryEnvironmentRepository
  -> request /demo/dev
  -> memory source returned
```

The `EnvironmentRepositoryFactory` interface is listed by the server framework as the factory customization point for packaged repository types, but this lab implements it with a normal auto-config bean rather than using the factory SPI.

## Part B: Play around with the lab

Run:

```bash
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

**Experiment 1 - another property.** Set `lab.memory.greeting=hello from properties`. Restart. Result: the memory property source greeting changes. Why: `@ConfigurationProperties` rebinds the typed value.

**Experiment 2 - missing-bean override.** Define a bean named `replacement` of type `EnvironmentRepository` elsewhere. Restart. Result: the memory repository bean is not created. Why: `@ConditionalOnMissingBean(EnvironmentRepository.class)` sees the replacement.

**Experiment 3 - break it on purpose.** Set `lab.memory.enabled=false`. Restart. Result: `/demo/dev` has no memory source. Why: `@ConditionalOnProperty` excludes the whole auto-config bean method.
