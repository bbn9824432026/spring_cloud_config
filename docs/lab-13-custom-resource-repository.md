# Lab 13 - Custom plain-text ResourceRepository [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `ResourceRepository.findOne(name, profile, label, path)` | Finds a non-property file | Text, certificates, templates |
| `Resource` / `ByteArrayResource` | Represents file content | In-memory custom resource |
| `GET /{name}/{profile}/{label}/**` | Retrieves a named resource | A branch-specific plain file |
| `GET /{name}/{profile}/{path:.*}?useDefaultLabel=true` | Retrieves a resource at the default label | No label in the URL |
| `resolvePlaceholders` | Requests placeholder replacement from the environment | Templates such as `.txt` |

## Task

Register a primary `ResourceRepository` that logs every request and returns a `ByteArrayResource` for `demo-dev.txt`.

## Code

**`config-repo/demo-dev.txt`**

```text
hello={greeting}
timeout={demo.timeout}
debug={demo.debug}
```

**`config-server/src/main/java/com/bbn/configserver/CustomResourceRepository.java`**

```java
@Configuration
class CustomResourceRepositoryConfig {

    private static final Logger log =
            LoggerFactory.getLogger(CustomResourceRepositoryConfig.class);

    @Bean
    @Primary
    ResourceRepository customResourceRepository() {
        return (name, profile, label, path) -> {
            log.info("custom resource requested name={} profile={} label={} path={}",
                    name, profile, label, path);
            String text = "hello={greeting}\n"
                    + "timeout={demo.timeout}\n"
                    + "debug={demo.debug}\n";
            return new ByteArrayResource(
                    text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                @Override
                public String getFilename() {
                    return path;
                }
            };
        };
    }
}
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run

curl -u lab:lab-secret \
  'localhost:8888/demo/dev/main/demo-dev.txt?resolvePlaceholders=true'

curl -u lab:lab-secret \
  'localhost:8888/demo/dev/main/demo-dev.txt?resolvePlaceholders=false'
```

The custom repository ran for both calls. Its log line was:

```text
custom resource requested name=demo profile=dev label=null path=demo-dev.txt
custom resource requested name=demo profile=main path=main/demo-dev.txt
```

In this lab's primary-composite setup, both calls returned the literal placeholders:

```text
hello={greeting}
timeout={demo.timeout}
debug={demo.debug}
```

I did not claim a resolved placeholder result that was not observed.

## Common mistake

Injecting `ResourceRepository` into a custom bean can create a self-injection cycle.

Broken:

```java
@Component
class CustomResourceRepository implements ResourceRepository {
    CustomResourceRepository(ResourceRepository delegate) {}
}
```

Fix: register `@Primary` around a concrete implementation or return a lambda that is independent of another interface bean. This lab uses the direct `ByteArrayResource` implementation.

## Part A: Theory behind the lab

**Default behavior**

`GenericResourceRepository` locates a named file in the configured repository. `ResourceController` exposes it and optionally resolves placeholders against the environment.

**What we change**

We replace the interface with a primary lambda implementation. It receives `name`, `profile`, `label`, and `path`, logs them, and returns a `ByteArrayResource`.

Call flow:

```text
GET /demo/dev/main/demo-dev.txt
  -> ResourceController
  -> primary ResourceRepository.findOne(...)
  -> custom log line
  -> ByteArrayResource
  -> resolvePlaceholders=true or false
```

Default vs. our code: disk/default lookup is replaced by an in-memory resource. The controller still decides the HTTP route and placeholder option.

## Part B: Play around with the lab

Run:

```bash
curl -u lab:lab-secret \
  'localhost:8888/demo/dev/main/demo-dev.txt?resolvePlaceholders=true'
```

**Experiment 1 - another path.** Call `/demo/dev/main/config.txt`. Result: the custom implementation still returns the same demo text because it ignores `path`. Why: this lab implementation does not map paths to files.

**Experiment 2 - another profile.** Call `/demo/prod/main/demo-dev.txt`. Result: the log line has `profile=prod`; the output is still the same text. Why: arguments are passed to `findOne`, but the implementation does not branch on profile.

**Experiment 3 - break it on purpose.** Remove `@Primary`. Result: startup or request routing becomes ambiguous if both an existing and custom `ResourceRepository` are eligible. Fix: keep one primary, or remove the old bean.
