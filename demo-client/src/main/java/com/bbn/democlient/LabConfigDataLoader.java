package com.bbn.democlient;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.config.ConfigData;
import org.springframework.boot.context.config.ConfigDataLoader;
import org.springframework.boot.context.config.ConfigDataLoaderContext;
import org.springframework.core.Ordered;
import org.springframework.core.env.MapPropertySource;

public class LabConfigDataLoader
        implements ConfigDataLoader<LabConfigDataResource>, Ordered {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public ConfigData load(
            ConfigDataLoaderContext context,
            LabConfigDataResource resource) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("lab.custom.value", resource.getValue());
        values.put("lab.custom.loaded", true);
        return new ConfigData(java.util.Collections.singletonList(
                new MapPropertySource("lab-custom", values)));
    }
}
