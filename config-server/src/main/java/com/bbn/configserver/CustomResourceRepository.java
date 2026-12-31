package com.bbn.configserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.config.server.resource.ResourceRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;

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
            return new ByteArrayResource(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
                @Override
                public String getFilename() {
                    return path;
                }
            };
        };
    }
}
