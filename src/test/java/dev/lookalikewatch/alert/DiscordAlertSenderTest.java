package dev.lookalikewatch.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Exercises the webhook client against a local stub server; no real Discord traffic. */
class DiscordAlertSenderTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    static Alert idnAlert() {
        return new Alert("Acme Dental", "acmedental.ca", "xn--acmdental-i0h.ca", "acmеdental.ca",
                Severity.HIGH, AlertReason.CT_CERTIFICATE, "visually identical to acmedental.ca: е→e (U+0435) homoglyph",
                true, true, List.of("203.0.113.7"), "Let's Encrypt (R12)", Instant.parse("2026-11-27T10:00:00Z"));
    }

    private HttpServer server;
    private final Deque<int[]> responses = new ArrayDeque<>(); // {status}
    private final List<String> bodies = new ArrayList<>();
    private String url;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/webhook", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int status = responses.isEmpty() ? 204 : responses.poll()[0];
            byte[] reply = status == 429 ? "{\"retry_after\": 0.05, \"global\": false}".getBytes() : new byte[0];
            exchange.sendResponseHeaders(status, reply.length == 0 ? -1 : reply.length);
            if (reply.length > 0) {
                exchange.getResponseBody().write(reply);
            }
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/webhook";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void postsEmbedWithBothDomainFormsAndCrtShLink() throws Exception {
        new DiscordAlertSender(url, JSON).send(idnAlert());

        assertThat(bodies).hasSize(1);
        JsonNode embed = JSON.readTree(bodies.get(0)).path("embeds").get(0);
        assertThat(embed.path("title").asText()).isEqualTo("HIGH: acmеdental.ca");
        assertThat(embed.path("color").asInt()).isEqualTo(0xE74C3C);
        String fields = embed.path("fields").toString();
        assertThat(fields)
                .contains("Acme Dental (acmedental.ca)")
                .contains("punycode `xn--acmdental-i0h.ca`")
                .contains("yes (can send/receive mail)")
                .contains("Let's Encrypt (R12), valid from 2026-11-27")
                .contains("https://crt.sh/?q=xn--acmdental-i0h.ca")
                .contains("U+0435");
        assertThat(JSON.readTree(bodies.get(0)).path("allowed_mentions").path("parse")).isEmpty();
    }

    @Test
    void retriesAfterRateLimit() {
        responses.add(new int[] {429});

        new DiscordAlertSender(url, JSON).send(idnAlert());

        assertThat(bodies).hasSize(2);
    }

    @Test
    void throwsOnServerErrorWithoutLeakingTheWebhookUrl() {
        responses.add(new int[] {500});

        assertThatThrownBy(() -> new DiscordAlertSender(url, JSON).send(idnAlert()))
                .isInstanceOf(DiscordAlertSender.AlertDeliveryException.class)
                .hasMessageContaining("HTTP 500")
                .hasMessageNotContaining("/webhook");
    }

    @Test
    void refusesToStartWithoutWebhook() {
        assertThatThrownBy(() -> new DiscordAlertSender("  ", JSON))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dry-run");
    }

    @Test
    void asciiLookalikeShowsSingleForm() {
        Alert ascii = new Alert("Acme Dental", "acmedental.ca", "acmedental-login.com", "acmedental-login.com",
                Severity.MEDIUM, AlertReason.NEWLY_RESOLVING, "'acmedental' + 'login'",
                true, false, List.of(), null, null);

        JsonNode embed = JSON.valueToTree(DiscordEmbed.payload(ascii)).path("embeds").get(0);
        List<String> fieldNames = new ArrayList<>();
        embed.path("fields").forEach(f -> fieldNames.add(f.path("name").asText()));

        assertThat(DiscordEmbed.lookalike(ascii)).isEqualTo("`acmedental-login.com`");
        assertThat(embed.path("color").asInt()).isEqualTo(0xE67E22);
        assertThat(fieldNames).doesNotContain("Certificate", "Resolves to").contains("Investigate");
    }
}
