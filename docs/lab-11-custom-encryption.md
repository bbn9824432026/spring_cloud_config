# Lab 11 - Custom encryption [custom]

## APIs

| API | What it does | When to use it |
|---|---|---|
| `TextEncryptorLocator.locate(keys)` | Chooses a `TextEncryptor` for a request or property | Per-app, per-profile, or custom key selection |
| `org.springframework.security.crypto.encrypt.TextEncryptor` | Encrypts and decrypts text | Implement custom or replaceable encryption |
| `EnvironmentEncryptor.decrypt(environment)` | Rewrites the complete config `Environment` | Custom `{cipher}` or whole-environment decryption |
| `@Bean` + `@Primary` | Replaces default beans | One active custom implementation |
| `POST /encrypt` | Sends plaintext to the custom locator | Verify custom encryption |
| `POST /decrypt` | Sends ciphertext to the custom locator | Verify custom decryption |

The custom implementation below is reversible and Base64-based for learning. It is **not secure encryption**. Never use it for real secrets.

## Task

Replace the default text-encryptor locator and environment encryptor with a lab implementation that returns `LAB-<base64>`.

## Code

**`config-server/src/main/java/com/bbn/configserver/CustomEncryptionConfig.java`**

```java
@Configuration
class CustomEncryptionConfig {

    private final TextEncryptor labEncryptor = new TextEncryptor() {
        @Override
        public String encrypt(String text) {
            return "LAB-" + Base64.getEncoder()
                    .encodeToString(text.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String decrypt(String encryptedText) {
            if (!encryptedText.startsWith("LAB-")) {
                throw new IllegalArgumentException("Cipher must start with LAB-");
            }
            byte[] bytes = Base64.getDecoder()
                    .decode(encryptedText.substring("LAB-".length()));
            return new String(bytes, StandardCharsets.UTF_8);
        }
    };

    @Bean
    @Primary
    TextEncryptorLocator customTextEncryptorLocator() {
        return keys -> labEncryptor;
    }

    @Bean
    @Primary
    EnvironmentEncryptor customEnvironmentEncryptor(TextEncryptorLocator locator) {
        return environment -> {
            Environment result = new Environment(environment);
            for (PropertySource source : environment.getPropertySources()) {
                result.add(new PropertySource(source.getName(),
                        source.getSource().entrySet().stream()
                                .collect(java.util.stream.Collectors.toMap(
                                        Map.Entry::getKey,
                                        entry -> {
                                            Object value = entry.getValue();
                                            if (value != null
                                                    && value.toString().startsWith("{cipher}")) {
                                                String cipher = value.toString()
                                                        .substring("{cipher}".length());
                                                return locator.locate(Map.of()).decrypt(cipher);
                                            }
                                            return value;
                                        },
                                        (left, right) -> left,
                                        java.util.LinkedHashMap::new))));
            }
            return result;
        };
    }
}
```

**`config-repo/demo-dev.yml`**

```yaml
demo:
  secret: "{cipher}LAB-Y3VzdG9tLXNlY3JldA=="
```

## Run

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run

curl -u lab:lab-secret \
  -H 'Content-Type: text/plain' \
  --data-binary 'custom-secret' \
  localhost:8888/encrypt

curl -u lab:lab-secret \
  -H 'Content-Type: text/plain' \
  --data-binary 'LAB-Y3VzdG9tLXNlY3JldA==' \
  localhost:8888/decrypt

curl -u lab:lab-secret localhost:8888/demo/dev
```

Observed output:

```text
LAB-Y3VzdG9tLXNlY3JldA==
custom-secret
"demo.secret":"custom-secret"
```

## Common mistake

Two `TextEncryptorLocator` beans without `@Primary` are ambiguous. The custom bean must be registered as the selected implementation.

Broken:

```java
@Bean
TextEncryptorLocator custom() {
    return keys -> labEncryptor;
}
```

Fix: add `@Primary` or remove/conditionally replace the default bean. There is only one active custom locator in this lab.

## Part A: Theory behind the lab

**Default behavior**

Lab 10 created a symmetric Spring Security text encryptor from `encrypt.key`. The default `TextEncryptorLocator` chooses it for `/encrypt`, `/decrypt`, and `{cipher}` values.

**What we change**

`TextEncryptorLocator.locate(keys)` receives a key map and returns a `TextEncryptor`. We ignore the map and return our lab encryptor.

`TextEncryptor.encrypt(text)` produces `LAB-<base64>`. `decrypt(text)` verifies the prefix and Base64-decodes it.

`EnvironmentEncryptor` is the whole environment hook. It copies every property source and decrypts values whose string starts with `{cipher}`. Because `customTextEncryptorLocator` is primary, the same implementation serves both the endpoints and environment hook.

Call order:

```text
POST /encrypt
  -> EncryptionController
  -> primary TextEncryptorLocator.locate(keys)
  -> TextEncryptor.encrypt

GET /demo/dev
  -> EnvironmentRepository
  -> primary EnvironmentEncryptor
  -> primary TextEncryptorLocator.locate(keys)
  -> TextEncryptor.decrypt
```

Several locators: `@Primary` selects this one. For multiple application-specific implementations, use the `keys` map, or bean selection logic in `locate`.

## Part B: Play around with the lab

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/jdk-25.0.1
mvn -pl config-server spring-boot:run
```

**Experiment 1 - another plaintext.** Encrypt `second-secret` through `/encrypt`, put the result in `demo-dev.yml`, commit, and call `/demo/dev`. Result: `demo.secret=second-secret`.

**Experiment 2 - locator key selection.** Change `locate(keys)` to return different encryptors according to `keys.get("profiles")`. Result: values for different profiles use different text encryptors. Why: the locator receives the property key context from the environment helper.

**Experiment 3 - break it on purpose.** Put `LAB-not-base64!!` in `demo.secret`. Call `/demo/dev` and `/decrypt`. Result: decryption throws `IllegalArgumentException` or invalid Base64; a badly formed cipher should become an invalid property. Fix: use a real `LAB-<base64>` output.
