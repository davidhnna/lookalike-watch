package dev.lookalikewatch.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** {@code dry-run} profile logs alerts; otherwise they go to the Discord webhook. */
@Configuration(proxyBeanMethods = false)
public class AlertConfig {

    @Bean
    @Profile("dry-run")
    AlertSender loggingAlertSender() {
        return new LoggingAlertSender();
    }

    @Bean
    @Profile("!dry-run")
    AlertSender discordAlertSender(@Value("${lookalike.discord.webhook-url:}") String webhookUrl, ObjectMapper json) {
        return new DiscordAlertSender(webhookUrl, json);
    }
}
