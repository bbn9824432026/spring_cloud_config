package com.bbn.configserver;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.config.monitor.PropertyPathNotification;
import org.springframework.cloud.config.monitor.PropertyPathNotificationExtractor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

@Component
class LabPropertyPathNotificationExtractor implements PropertyPathNotificationExtractor {

    private static final Logger log =
            LoggerFactory.getLogger(LabPropertyPathNotificationExtractor.class);

    @Override
    public PropertyPathNotification extract(
            HttpHeaders headers,
            Map<String, Object> request) {
        Object pathsObject = request.get("labPaths");
        if (pathsObject instanceof String paths) {
            log.info("lab monitor notification paths={}", paths);
            return new PropertyPathNotification(paths);
        }
        return null;
    }
}
