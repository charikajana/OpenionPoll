package com.openionpoll.distribution;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "waha", matchIfMissing = true)
public class WahaWhatsAppAdapter implements WhatsAppGateway {

    private final RestClient restClient;
    private final String sessionName;

    public WahaWhatsAppAdapter(
            @Value("${app.whatsapp.waha-base-url}") String baseUrl,
            @Value("${app.whatsapp.waha-session}") String sessionName) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.sessionName = sessionName;
    }

    @Override
    public SessionStatus getSessionStatus() {
        try {
            Map<String, Object> resp = restClient.get()
                    .uri("/api/sessions/{session}", sessionName)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            String status = resp != null ? String.valueOf(resp.getOrDefault("status", "UNKNOWN")) : "UNKNOWN";
            boolean working = "WORKING".equalsIgnoreCase(status);
            return new SessionStatus(working, status, working ? "WhatsApp linked and ready" : "Scan QR in WAHA UI (:3000)");
        } catch (Exception ex) {
            return new SessionStatus(false, "UNREACHABLE", "WAHA service unavailable: " + ex.getMessage());
        }
    }

    @Override
    public String sendTextMessage(String phoneE164, String message) {
        String digits = phoneE164.replaceAll("[^0-9]", "");
        String chatId = digits + "@c.us";

        Map<String, Object> payload = Map.of(
                "chatId", chatId,
                "text", message,
                "session", sessionName
        );

        Map<String, Object> resp = restClient.post()
                .uri("/api/sendText")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        return resp != null && resp.containsKey("id") ? String.valueOf(resp.get("id")) : "waha-sent";
    }
}
