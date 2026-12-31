package com.bbn.democlient;

import org.springframework.boot.context.config.ConfigDataResource;

class LabConfigDataResource extends ConfigDataResource {

    private final String value;

    LabConfigDataResource(String value) {
        this.value = value;
    }

    String getValue() {
        return value;
    }
}
