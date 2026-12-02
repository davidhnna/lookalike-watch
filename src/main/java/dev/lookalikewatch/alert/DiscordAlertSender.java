package dev.lookalikewatch.alert;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Posts alerts to a Discord incoming webhook. Honors Discord's 429 {@code retry_after} a few times
 * before giving up; on failure it throws so {@link AlertService} releases the alert for a retry.
 */
public class DiscordAlertSender implements AlertSender {

    private static final Logger log = LoggerFactory.getLogger(DiscordAlertSender.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final Duration MAX_RETRY_WAIT = Duration.ofSeconds(30);

    private final URI webhook;
    private final HttpClient http;
    private final ObjectMapper json;

    public DiscordAlertSender(String webhookUrl, ObjectMapper json) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            throw new IllegalStateException(
                    "DISCORD_WEBHOOK_URL is not set. Set it in .env, or run with the dry-run profile to only log alerts.");
        }
        this.webhook = URI.create(webhookUrl.strip());
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.json = json;
    }

    @Override
    public String channel() {
        return "discord";
    }

    @Override
    public void send(Alert alert) {
        String body;
        try {
            body = json.writeValueAsString(DiscordEmbed.payload(alert));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        HttpRequest request = HttpRequest.newBuilder(webhook)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw new AlertDeliveryException("Discord webhook unreachable: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AlertDeliveryException("interrupted", e);
            }
            int status = response.statusCode();
            if (status / 100 == 2) {
                log.info("Sent Discord alert {}", alert.summary());
                return;
            }
            if (status == 429 && attempt < MAX_ATTEMPTS) {
                sleep(retryAfter(response.body()));
                continue;
            }
            // Never log the webhook URL: it is the credential.
            throw new AlertDeliveryException("Discord webhook returned HTTP " + status, null);
        }
        throw new AlertDeliveryException("Discord webhook still rate limited after " + MAX_ATTEMPTS + " attempts", null);
    }

    private Duration retryAfter(String body) {
        try {
            JsonNode node = json.readTree(body);
            double seconds = node.path("retry_after").asDouble(1.0);
            Duration wait = Duration.ofMillis((long) (seconds * 1000));
            return wait.compareTo(MAX_RETRY_WAIT) > 0 ? MAX_RETRY_WAIT : wait;
        } catch (IOException | RuntimeException e) {
            return Duration.ofSeconds(1);
        }
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AlertDeliveryException("interrupted", e);
        }
    }

    public static final class AlertDeliveryException extends RuntimeException {
        AlertDeliveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
