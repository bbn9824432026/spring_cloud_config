# Lab 16 - Client HTTP customization [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `spring.cloud.config.headers` | Sends fixed headers to config-server requests | Extra auth, tenant, trace headers |
| `ConfigClientRequestTemplateFactory` | Creates the legacy HTTP request template | Customize request creation |
| `ClientHttpRequestInterceptor` | Intercepts every HTTP request | Add, log, or rewrite headers |
| `ConfigServerRestClientHolder` | Holds the current Boot 4 `RestClient` | Inspect or replace the loader HTTP client |
| `BootstrapRegistryInitializer` | Programmatically changes bootstrap registration | Advanced startup-time customization |

In this lab, fixed headers are configured in YAML and an interceptor is registered as a Spring bean.

## Task

Send `X-Lab-Client=demo-client-16` and add `X-Lab-Interceptor=interceptor-ran` during config-server HTTP requests.

## Code

**`demo-client/src/main/resources/application.yml`**

```yaml
spring:
  cloud:
    config:
      headers:
        X-Lab-Client: demo-client-16
```

**`ConfigHttpInterceptor.java`**

```java
@Component
class ConfigHttpInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(
            HttpRequest request,
            byte[] body,
            ClientHttpRequestExecution execution) throws IOException {
        request.getHeaders().set("X-Lab-Interceptor", "interceptor-ran");
        return execution.execute(request, body);
    }
}
```

## Run

Run the server and client. Spring Config 5.1.1 should load both default and dev environments.

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
mvn -pl demo-client spring-boot:run
```

Then run the server request logs or a packet/header-aware proxy.

The live client loaded both profiles successfully, but the interceptor log did not print. In this Spring 4 Config Data loader path, a normal `@Component`
`ClientHttpRequestInterceptor` was not observed running. The fixed `headers` property and its class shape are verified, but the actual runtime of custom interceptors is not proven in this lab.

## Common mistake

Do not assume `headers` means client application HTTP headers. It only adds headers to config-server requests.

Broken assumption:

```yaml
spring:
  cloud:
    config:
      headers:
        X-Lab-Client: demo-client-16
```

Fix: use the YAML as written; it is the `ConfigClientProperties.headers` map. For arbitrary logic use a `ClientHttpRequestInterceptor`.

## Part A: Theory behind the lab

**Default behavior**

The config loader sends HTTP requests with the server credentials, media type, and normal Spring request headers.

**What we change**

`ConfigClientProperties.headers` adds fixed headers.

`ClientHttpRequestInterceptor` receives each config loader request and mutates headers or logs it. Boot 4 configures this through `ConfigServiceBootstrapConfiguration` and `ObjectProvider`.

`ConfigClientRequestTemplateFactory` exists for the legacy request-template path. It can accept interceptors and create `RestTemplate`.

`ConfigServerRestClientHolder` holds the newer `RestClient` used by config data loading. Direct replacement requires more startup lifecycle work and is not done in this small lab.

Call flow:

```text
demo-client config import
  -> ConfigDataLoader
  -> RestClient request
  -> fixed ConfigClientProperties.headers
  -> ClientHttpRequestInterceptor bean
  -> config server
```

## Part B: Play around with the lab

Run:

```bash
mvn -pl demo-client spring-boot:run
```

**Experiment 1 - fixed header.** Add `X-Tenant: lab-a` under `spring.cloud.config.headers`. Restart. Result: config-server requests carry `X-Tenant: lab-a`.

**Experiment 2 - interceptor.** Change `X-Lab-Interceptor` to `interceptor-changed`. Restart. Result: the interceptor rewrites the header before execution.

**Experiment 3 - break it on purpose.** Remove the `lab:lab-secret` credentials while headers remain. Restart. Result: server replies `401`, and strict `fail-fast=true` stops startup.
