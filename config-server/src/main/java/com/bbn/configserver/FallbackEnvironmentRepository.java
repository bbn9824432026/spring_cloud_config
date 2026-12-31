package com.bbn.configserver;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

@Component
class FallbackEnvironmentRepository implements EnvironmentRepository, Ordered {

    @Override
    public Environment findOne(String application, String profile, String label) {
        Environment environment = new Environment(application, new String[] { profile }, label, null, null);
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
