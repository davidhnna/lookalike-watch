package dev.lookalikewatch;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class LookalikeWatchApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(LookalikeWatchApplication.class);
        // `--dry-run` is shorthand for `--spring.profiles.active=dry-run`: log alerts, send nothing.
        if (Arrays.asList(args).contains("--dry-run")) {
            app.setAdditionalProfiles("dry-run");
        }
        app.run(args);
    }
}
