package com.bbn.configserver;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.context.annotation.Bean;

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
