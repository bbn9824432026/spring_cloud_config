package com.bbn.configserver;

import java.util.ArrayList;
import java.util.List;

import org.springframework.cloud.config.server.environment.CompositeEnvironmentRepository;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
class CompositeRepositoryConfig {

    @Bean
    @Primary
    CompositeEnvironmentRepository compositeEnvironmentRepository(
            MemoryEnvironmentRepository memory,
            FallbackEnvironmentRepository fallback) {
        // Composite sorts the list by Ordered; ArrayList is required because List.of is immutable.
        List<EnvironmentRepository> repositories = new ArrayList<>();
        repositories.add(memory);
        repositories.add(fallback);
        return new CompositeEnvironmentRepository(repositories, false);
    }
}
