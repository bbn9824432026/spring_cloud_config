package com.bbn.configserver;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.springframework.cloud.config.server.encryption.EnvironmentEncryptor;
import org.springframework.cloud.config.server.encryption.TextEncryptorLocator;
import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.encrypt.TextEncryptor;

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

    // Replaces the default locator for /encrypt, /decrypt and {cipher} properties.
    @Bean
    @Primary
    TextEncryptorLocator customTextEncryptorLocator() {
        return keys -> labEncryptor;
    }

    // Replacement hook for a custom Environment {cipher} pass.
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
                                                String cipher = value.toString().substring("{cipher}".length());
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
