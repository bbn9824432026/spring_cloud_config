package com.bbn.democlient;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.context.environment.EnvironmentChangeEvent;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.cloud.context.scope.refresh.RefreshScopeRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Component
class RefreshHooks {

    private static final Logger log = LoggerFactory.getLogger(RefreshHooks.class);

    // fires first: the Environment already holds the new values, changed keys are in the event
    @EventListener
    @Order(1)
    void onEnvironmentChange(EnvironmentChangeEvent event) {
        log.info("[1] environment changed: {}", event.getKeys());
    }

    @EventListener
    @Order(2)
    void onEnvironmentChangeAudit(EnvironmentChangeEvent event) {
        log.info("[2] audit: {} key(s) changed", event.getKeys().size());
    }

    // fires after @RefreshScope beans were destroyed (not fired by refreshEnvironment())
    @EventListener
    void onScopeRefreshed(RefreshScopeRefreshedEvent event) {
        log.info("[3] refresh scope refreshed, name={}", event.getName());
    }
}

@RestController
class RefreshController {

    private final ContextRefresher refresher;

    RefreshController(ContextRefresher refresher) {
        this.refresher = refresher;
    }

    // same work as POST /actuator/refresh: environment + @RefreshScope beans
    @PostMapping("/refresh-now")
    Set<String> refreshNow() {
        return refresher.refresh();
    }

    // environment and @ConfigurationProperties only; @RefreshScope beans are kept
    @PostMapping("/refresh-env")
    Set<String> refreshEnv() {
        return refresher.refreshEnvironment();
    }
}
