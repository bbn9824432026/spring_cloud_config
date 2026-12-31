# Lab 12 - Custom EnvironmentRepository [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `EnvironmentRepository.findOne(application, profile, label)` | Builds an environment for one request | Custom server backend |
| `Environment` | Holds application name, profiles, label, and property sources | Return custom values |
| `PropertySource` | Carries one named map of properties | One custom repository source |
| `Ordered` / `getOrder()` | Determines repository sort order | Multiple composite repositories |
| `CompositeEnvironmentRepository` | Merges repository environments | Combine custom and built-in backends |
| `@Primary` | Marks the composite as the selected repository bean | Replace the default repository selection |

## Task

Create two custom in-memory `EnvironmentRepository` implementations and merge them into one primary `CompositeEnvironmentRepository`.

## Code

**`MemoryEnvironmentRepository.java`**

```java
@Component
class MemoryEnvironmentRepository implements EnvironmentRepository, Ordered {

    @Override
    public Environment findOne(String application, String profile, String label) {
        Environment environment =
                new Environment(application, new String[] { profile }, label, null, null);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("lab.source", "memory");
        values.put("lab.application", application);
        values.put("lab.profile", profile);
        values.put("lab.label", label);
        environment.add(new PropertySource("memory", values));
        return environment;
    }

    @Override
    public int getOrder() {
        return 100;
    }
}
```

**`FallbackEnvironmentRepository.java`**

```java
@Component
class FallbackEnvironmentRepository implements EnvironmentRepository, Ordered {

    @Override
    public Environment findOne(String application, String profile, String label) {
        Environment environment =
                new Environment(application, new String[] { profile }, label, null, null);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("lab.source", "fallback");
        values.put("lab.fallback", "visible");
        environment.add(new PropertySource("fallback", values));
        return environment;
    }

    @Override
    public int getOrder() {
        return 200;
    }
}
```

**`CompositeRepositoryConfig.java`**

```java
@Configuration
class CompositeRepositoryConfig {

    @Bean
    @Primary
    CompositeEnvironmentRepository compositeEnvironmentRepository(
            MemoryEnvironmentRepository memory,
            FallbackEnvironmentRepository fallback) {
        List<EnvironmentRepository> repositories = new ArrayList<>();
        repositories.add(memory);
        repositories.add(fallback);
        return new CompositeEnvironmentRepository(repositories, false);
    }
}
```

The constructor sorts repositories by `Ordered`. In Spring terms, lower order means earlier in the merged environment. Use an `ArrayList`; `CompositeEnvironmentRepository` sorts it in place, and `List.of(...)` is immutable.

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

Observed output:

```json
{
  "name": "demo",
  "profiles": ["dev"],
  "label": null,
  "propertySources": [
    {"name":"overrides","source":{"demo.timeout":"5"}},
    {"name":"memory","source":{"lab.source":"memory","lab.application":"demo","lab.profile":"dev","lab.label":null}},
    {"name":"fallback","source":{"lab.source":"fallback","lab.fallback":"visible"}}
  ]
}
```

The memory source is ahead of fallback because its order is `100` and fallback is `200`.

## Common mistake

Passing `List.of(...)` to `CompositeEnvironmentRepository` throws `UnsupportedOperationException`.

Broken:

```java
new CompositeEnvironmentRepository(List.of(memory, fallback), false);
```

Fix:

```java
List<EnvironmentRepository> repositories = new ArrayList<>();
repositories.add(memory);
repositories.add(fallback);
new CompositeEnvironmentRepository(repositories, false);
```

## Part A: Theory behind the lab

**Default behavior**

The config server normally selects one backend, such as git or native. Composite mode combines several backends.

**What we change**

`MemoryEnvironmentRepository.findOne` returns a live `Environment` for the requested application, profile, and label. It adds one named `PropertySource`.

`FallbackEnvironmentRepository` returns a second source. They implement `Ordered`, with `100` and `200`.

`CompositeEnvironmentRepository` calls each repository and merges its property sources. It sorts repository implementations before merging. Lower `Ordered.getOrder()` is earlier and higher-priority in the returned source list.

Flow:

```text
GET /demo/dev
  -> primary CompositeEnvironmentRepository
  -> sort by Ordered: memory(100), fallback(200)
  -> memory.findOne("demo","dev",null)
  -> fallback.findOne("demo","dev",null)
  -> merge property sources
  -> response
```

Default vs. our code: no in-memory source exists. We register two and replace repository selection with a primary composite.

## Part B: Play around with the lab

Run:

```bash
curl -u lab:lab-secret localhost:8888/demo/dev
```

**Experiment 1 - another order.** Change memory to `300` and fallback to `100`. Restart. Result: the `fallback` source appears before `memory`. Why: the composite sorts by `Ordered`.

**Experiment 2 - another profile.** Call `/demo/prod`. Result: memory reports `lab.profile=prod`; fallback has no profile-specific file because it is an in-memory implementation. Why: the request arguments are passed to both repository methods.

**Experiment 3 - break it on purpose.** Make memory throw `IllegalStateException` and set composite `failOnError=true`. Call `/demo/dev`. Result: HTTP `500` instead of fallback. Why: a failing first repository aborts when `failOnError` is true. Set it false to log and continue.
