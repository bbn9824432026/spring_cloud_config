package com.bbn.configserver;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.cloud.config.environment.Environment;
import org.springframework.cloud.config.environment.PropertySource;
import org.springframework.cloud.config.server.environment.EnvironmentRepository;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

@Component
class MemoryEnvironmentRepository implements EnvironmentRepository, Ordered {

    @Override
    public Environment findOne(String application, String profile, String label) {
        Environment environment = new Environment(application, new String[] { profile }, label, null, null);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("lab.source", "memory");
        values.put("lab.application", application);
        values.put("lab.profile", profile);
        values.put("lab.label", label);
        environment.add(new PropertySource("memory", values));
        return environment;
    }

    @Override
    public int getOrder() {
        return 100;
    }
}
