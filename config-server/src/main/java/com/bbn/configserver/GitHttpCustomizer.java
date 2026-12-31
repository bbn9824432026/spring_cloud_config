package com.bbn.configserver;

import org.apache.http.impl.client.HttpClientBuilder;
import org.springframework.cloud.config.server.environment.HttpClient4BuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class GitHttpCustomizer {

    @Bean
    HttpClient4BuilderCustomizer labGitHttpCustomizer() {
        return new HttpClient4BuilderCustomizer() {
            @Override
            public void customize(HttpClientBuilder builder) {
                // This proves the git HTTP transport asks this bean for customization.
                builder.setMaxConnTotal(20);
                builder.setMaxConnPerRoute(10);
            }
        };
    }
}
