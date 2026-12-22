package com.openionpoll.distribution;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Component
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "waha", matchIfMissing = true)
public class WahaWhatsAppAdapter implements WhatsAppGateway {

    private final RestClient restClient;
    private final String sessionName;
    private final AtomicReference<String> apiKeyRef = new AtomicReference<>("");

    public WahaWhatsAppAdapter(
            @Value("${app.whatsapp.waha-base-url}") String baseUrl,
            @Value("${app.whatsapp.waha-session}") String sessionName,
            @Value("${app.whatsapp.waha-api-key:}") String apiKey) {
        if (apiKey != null && !apiKey.isBlank()) {
            this.apiKeyRef.set(apiKey.trim());
        }
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor((request, body, execution) -> {
                    String key = apiKeyRef.get();
                    if (key != null && !key.isBlank()) {
                        request.getHeaders().set("X-Api-Key", key);
                    }
                    return execution.execute(request, body);
                })
                .build();
        this.sessionName = sessionName;
    }

    @Override
    public void updateApiKey(String apiKey) {
        this.apiKeyRef.set(apiKey != null ? apiKey.trim() : "");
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
            String msg = switch (status.toUpperCase()) {
                case "WORKING" -> "WhatsApp linked and ready";
                case "SCAN_QR_CODE" -> "Scan the QR code below with WhatsApp -> Linked Devices";
                case "STARTING" -> "WhatsApp session is starting, refresh in a few seconds";
                case "STOPPED" -> "Session is stopped. Click Start WhatsApp Session";
                default -> "Session status: " + status;
            };
            return new SessionStatus(working, status, msg);
        } catch (Exception ex) {
            return new SessionStatus(false, "UNREACHABLE", "WAHA service unavailable: " + ex.getMessage());
        }
    }

    @Override
    public void startSession() {
        restClient.post()
                .uri("/api/sessions/{session}/start", sessionName)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", sessionName))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public byte[] getQrCodePng() {
        return restClient.get()
                .uri("/api/{session}/auth/qr?format=image", sessionName)
                .accept(MediaType.IMAGE_PNG)
                .retrieve()
                .body(byte[].class);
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
