package com.seaandtea.contact;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.ContactMessage;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResendContactMailerTest {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsTheWebsiteMessageToTheInbox() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] ok = "{\"id\":\"email_1\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            exchange.getResponseBody().write(ok);
            exchange.close();
        });
        server.start();

        boolean sent = mailer("re_test", "notifications@seaandtea.com", "info@seaandtea.com").send(message());

        assertTrue(sent);
        assertEquals("Bearer re_test", authorization.get());
        JsonNode json = new ObjectMapper().readTree(body.get());
        assertEquals("Sea & Tea <notifications@seaandtea.com>", json.get("from").asText());
        assertEquals("info@seaandtea.com", json.get("to").get(0).asText());
        assertEquals("ada@example.com", json.get("reply_to").asText());
        assertEquals("Website message: Kandy", json.get("subject").asText());
        assertTrue(json.get("text").asText().contains("Need a guide for Kandy"));
        assertTrue(json.get("text").asText().contains("Ada"));
    }

    @Test
    void doesNotCallResendWhenTheKeyIsMissing() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            calls.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();

        boolean sent = mailer("  ", "notifications@seaandtea.com", "info@seaandtea.com").send(message());

        assertFalse(sent);
        assertEquals(0, calls.get());
    }

    @Test
    void keepsTheMessageUnsentWhenResendRejectsIt() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            byte[] error = "{\"message\":\"domain is not verified\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(403, error.length);
            exchange.getResponseBody().write(error);
            exchange.close();
        });
        server.start();

        assertFalse(mailer("re_test", "notifications@seaandtea.com", "info@seaandtea.com").send(message()));
    }

    private ResendContactMailer mailer(String apiKey, String from, String inbox) {
        URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/emails");
        return new ResendContactMailer(apiKey, from, inbox, new ObjectMapper(), HttpClient.newHttpClient(), endpoint);
    }

    private static ContactMessage message() {
        return ContactMessage.builder()
                .id(4L)
                .name("Ada")
                .email("ada@example.com")
                .subject("Kandy")
                .message("Need a guide for Kandy")
                .build();
    }
}
