# Lab 10 - Config encryption

## APIs

| API | What it does | When to use it |
|---|---|---|
| `encrypt.key` | Configures the symmetric text key | Symmetric encryption in the server |
| `POST /encrypt` | Encrypts a plaintext request body | Produce `{cipher}` values |
| `POST /decrypt` | Decrypts a cipher text or request body | Verify or diagnose a cipher |
| `{cipher}<text>` | Marks a property for server-side decryption | Keep secrets out of `/greeting` responses |
| `{plain}<text>` | Tells the server to leave plaintext unchanged | Mark an explicit non-secret |
| `spring.cloud.config.server.encrypt.enabled` | Enables or disables encryption/decryption | Environment-dependent configuration |

## Task

Configure a symmetric key, encrypt one value, store it as `{cipher}`, and prove `{plain}` remains unchanged.

## Code

**`config-server/src/main/resources/application.yml`**

```yaml
encrypt:
  key: lab-encryption-key-32-characters-long
```

**`config-repo/demo-dev.yml`**

```yaml
greeting: hello from demo-dev.yml
demo:
  debug: true
  secret: "{cipher}f98576a447c94adf545a4cb439b76bcb2ae6c4b67dc33115d8771edab5e5ce3d"
  plain: "{plain}visible-value"
```

**`demo-client/src/main/java/com/bbn/democlient/DemoClientApplication.java`**

```java
@Value("${demo.secret:missing}")
private String secret;
```

The existing `@GetMapping("/greeting")` includes `secret` in its JSON response. This proves that decryption happens before the client receives the property.

## Run

The `/encrypt` and `/decrypt` endpoints require Lab 9 authentication:

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run

curl -u lab:lab-secret \
  -H 'Content-Type: text/plain' \
  --data-binary 's3cr3t-value' \
  localhost:8888/encrypt

# add the output as {cipher}<output> to config-repo/demo-dev.yml
git add config-repo/demo-dev.yml
git commit -m "Lab 10: add encrypted config value"

mvn -pl demo-client spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
curl localhost:8081/greeting
```

Observed `/encrypt` output:

```text
f98576a447c94adf545a4cb439b76bcb2ae6c4b67dc33115d8771edab5e5ce3d
```

After the cipher is stored, the server environment and client response contain:

```text
demo.secret=s3cr3t-value
demo.plain=visible-value
```

To verify decryption directly:

```bash
curl -u lab:lab-secret \
  -H 'Content-Type: text/plain' \
  --data-binary 'f98576a447c94adf545a4cb439b76bcb2ae6c4b67dc33115d8771edab5e5ce3d' \
  localhost:8888/decrypt
```

Expected:

```text
s3cr3t-value
```

## Common mistake

Using `POST /decrypt` with a cipher not prefixed by `{cipher}` fails only when the server tries to identify the right value.

Broken:

```yaml
demo.secret: f98576a447c94adf545a4cb439b76bcb2ae6c4b67dc33115d8771edab5e5ce3d
```

Fix:

```yaml
demo.secret: "{cipher}f98576a447c94adf545a4cb439b76bcb2ae6c4b67dc33115d8771edab5e5ce3d"
```

`{cipher}` marks the value for automatic decryption. `{plain}` explicitly prevents decryption and is useful for values that contain text shaped like a cipher.

## Part A: Theory behind the lab

**`encrypt.key`**

The server creates a symmetric `TextEncryptor` from this key. The key must remain private; it is a server-only secret.

**`POST /encrypt`**

Send the plain value as the request body with `Content-Type: text/plain`. The response is ciphertext. With Lab 9 security, send HTTP Basic credentials.

**`{cipher}`**

When the server finds a property beginning with `{cipher}`, it decrypts it before building the environment response. The client receives plaintext, not ciphertext.

**`{plain}`**

It marks a value that should not be decrypted. The server removes the `{plain}` prefix and passes the remaining text through.

Flow:

```text
encrypt API: plaintext -> symmetric key -> ciphertext
git config: {cipher}<ciphertext>
client request -> server repository -> {cipher} detected -> plaintext
client @Value -> plaintext
```

Default behaviour: no `encrypt.key` means the encryption endpoints may return not-available. Our code adds one key and makes encryption active.

## Part B: Play around with the lab

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
curl -u lab:lab-secret localhost:8888/demo/dev
```

**Experiment 1 - another value.** Encrypt `another-secret` with `/encrypt`, replace `demo.secret` in `demo-dev.yml`, commit, then refresh or restart. Result: `/greeting` shows `another-secret`.

**Experiment 2 - `{plain}` behavior.** Change `demo.plain` to `{plain}{cipher}looks-like-a-cipher`. Restart or refresh. Result: the client receives the literal `{cipher}looks-like-a-cipher`. Why: `{plain}` prevents nested cipher handling.

**Experiment 3 - break it on purpose.** Change `encrypt.key` to a different value and restart. Call `/demo/dev`. Result: the server reports an invalid cipher and no longer exposes `demo.secret` normally. Why: ciphertext was made with the old key. Restore the old key or re-encrypt the value.
