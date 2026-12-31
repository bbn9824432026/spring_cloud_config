package com.bbn.democlient;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class DemoClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoClientApplication.class, args);
    }
}

@RestController
class GreetingController {

    // value comes from the config server, with a local default if the key is missing
    @Value("${greeting:no greeting}")
    private String greeting;

    private final Environment env;

    GreetingController(Environment env) {
        this.env = env;
    }

    @GetMapping("/greeting")
    Map<String, Object> greeting() {
        return Map.of(
                "greeting", greeting,
                "timeout", env.getProperty("demo.timeout", Integer.class, -1), // typed read
                "debug", env.getProperty("demo.debug", Boolean.class, false));
    }
}
