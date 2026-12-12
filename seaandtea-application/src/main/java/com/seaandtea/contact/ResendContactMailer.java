package com.seaandtea.contact;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seaandtea.entity.ContactMessage;
import com.seaandtea.service.ContactMailer;
import com.seaandtea.service.ContactPlainText;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class ResendContactMailer implements ContactMailer {

    static final URI ENDPOINT = URI.create("https://api.resend.com/emails");

    private final String apiKey;
    private final String from;
    private final String inbox;
    private final ObjectMapper json;
    private final HttpClient http;
    private final URI endpoint;

    @Autowired
    public ResendContactMailer(
            @Value("${resend.api-key:}") String apiKey,
            @Value("${resend.from:notifications@seaandtea.com}") String from,
            @Value("${contact.inbox:info@seaandtea.com}") String inbox,
            ObjectMapper json) {
        this(apiKey, from, inbox, json,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                ENDPOINT);
    }

    ResendContactMailer(String apiKey, String from, String inbox, ObjectMapper json, HttpClient http, URI endpoint) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.from = displayFrom(from);
        this.inbox = inbox == null || inbox.isBlank() ? "info@seaandtea.com" : inbox.trim();
        this.json = json;
        this.http = http;
        this.endpoint = endpoint;
    }

    @Override
    public boolean send(ContactMessage message) {
        if (apiKey.isBlank()) {
            log.warn("RESEND_API_KEY is not set, so contact message {} was not emailed", message.getId());
            return false;
        }
        if (!ContactPlainText.headerSafe(message.getEmail()) || !ContactPlainText.headerSafe(message.getSubject())) {
            log.warn("Contact message {} was not emailed because the subject or reply address was unsafe", message.getId());
            return false;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", from);
        payload.put("to", List.of(inbox));
        payload.put("reply_to", message.getEmail());
        payload.put("subject", "Website message: " + message.getSubject());
        payload.put("text", """
                Name: %s
                Email: %s
                Subject: %s

                %s
                """.formatted(message.getName(), message.getEmail(), message.getSubject(), message.getMessage()));
        try {
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.error("Resend rejected contact message {} with status {}", message.getId(), response.statusCode());
                return false;
            }
            log.info("Contact message {} emailed to {}", message.getId(), inbox);
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Contact mail was interrupted", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Contact mail could not be sent", ex);
        }
    }

    private static String displayFrom(String from) {
        String value = from == null || from.isBlank() ? "notifications@seaandtea.com" : from.trim();
        if (value.contains("<")) {
            return value;
        }
        return "Sea & Tea <" + value + ">";
    }
}
