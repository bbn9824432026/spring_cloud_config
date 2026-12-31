package com.bbn.democlient;

import java.util.Collections;
import java.util.List;

import org.springframework.boot.context.config.ConfigDataLocation;
import org.springframework.boot.context.config.ConfigDataLocationResolver;
import org.springframework.boot.context.config.ConfigDataLocationResolverContext;
import org.springframework.boot.context.config.ConfigDataResourceNotFoundException;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;

public class LabConfigDataLocationResolver
        implements ConfigDataLocationResolver<LabConfigDataResource>, Ordered {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public boolean isResolvable(
            ConfigDataLocationResolverContext context,
            ConfigDataLocation location) {
        return location.hasPrefix("lab:");
    }

    @Override
    public List<LabConfigDataResource> resolve(
            ConfigDataLocationResolverContext context,
            ConfigDataLocation location)
            throws ConfigDataResourceNotFoundException {
        String value = location.getValue();
        if (value == null || value.isBlank()) {
            throw new ConfigDataResourceNotFoundException(
                    new LabConfigDataResource("missing"));
        }
        return Collections.singletonList(
                new LabConfigDataResource(value));
    }
}
