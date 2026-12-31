package com.bbn.democlient;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@EnableConfigurationProperties(DemoProperties.class)
public class DemoClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoClientApplication.class, args);
    }
}

// setter-based so the existing bean is re-bound in place after a refresh
@ConfigurationProperties(prefix = "demo")
class DemoProperties {

    private boolean debug;

    public boolean isDebug() {
        return debug;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }
}

@RefreshScope // bean is destroyed and rebuilt on refresh, so @Value is re-read
@RestController
class GreetingController {

    // value comes from the config server, with a local default if the key is missing
    @Value("${greeting:no greeting}")
    private String greeting;

    private final Environment env;
    private final DemoProperties props;
    @Value("${demo.secret:missing}") // config-server decrypts {cipher} before the client receives it
    private String secret;

    GreetingController(Environment env, DemoProperties props) {
        this.env = env;
        this.props = props;
    }

    @GetMapping("/greeting")
    Map<String, Object> greeting() {
        return Map.of(
                "greeting", greeting,
                "timeout", env.getProperty("demo.timeout", Integer.class, -1), // typed read
                "debug", props.isDebug(),
                "secret", secret);
    }
}
