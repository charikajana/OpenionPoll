package com.openionpoll.distribution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Component
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "waha", matchIfMissing = true)
public class WahaWhatsAppAdapter implements WhatsAppGateway {

    private static final Logger log = LoggerFactory.getLogger(WahaWhatsAppAdapter.class);

    private final RestClient restClient;
    private final String sessionName;
    private final String webhookUrl;
    private final AtomicReference<String> apiKeyRef = new AtomicReference<>("");

    public WahaWhatsAppAdapter(
            @Value("${app.whatsapp.waha-base-url}") String baseUrl,
            @Value("${app.whatsapp.waha-session}") String sessionName,
            @Value("${app.whatsapp.waha-api-key:}") String apiKey,
            @Value("${app.base-url:http://localhost:8080}") String appBaseUrl,
            @Value("${server.port:8080}") String serverPort) {
        if (apiKey != null && !apiKey.isBlank()) {
            this.apiKeyRef.set(apiKey.trim());
        }
        String resolvedUrl = resolveWahaBaseUrl(baseUrl);
        this.webhookUrl = resolveWebhookUrl(appBaseUrl, serverPort);
        var wahaFactory = new SimpleClientHttpRequestFactory();
        wahaFactory.setConnectTimeout(5000);
        wahaFactory.setReadTimeout(15000);
        this.restClient = RestClient.builder()
                .requestFactory(wahaFactory)
                .baseUrl(resolvedUrl)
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

    private String resolveWahaBaseUrl(String configured) {
        if (configured != null && !configured.contains("localhost")) {
            return configured;
        }
        try {
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(1500);
            factory.setReadTimeout(1500);
            RestClient metaClient = RestClient.builder().requestFactory(factory).build();
            String projectId = metaClient.get()
                    .uri("http://metadata.google.internal/computeMetadata/v1/project/project-id")
                    .header("Metadata-Flavor", "Google")
                    .retrieve().body(String.class);
            String zonePath = metaClient.get()
                    .uri("http://metadata.google.internal/computeMetadata/v1/instance/zone")
                    .header("Metadata-Flavor", "Google")
                    .retrieve().body(String.class);
            if (projectId != null && zonePath != null && zonePath.contains("/")) {
                String zone = zonePath.substring(zonePath.lastIndexOf('/') + 1).trim();
                String dnsUrl = "http://nginx-nexus-vm." + zone + ".c." + projectId.trim() + ".internal:3000";
                log.info("Resolved GCE WAHA_BASE_URL: {}", dnsUrl);
                return dnsUrl;
            }
        } catch (Exception ignored) {
            // Not running on GCE; keep configured localhost URL
        }
        return configured;
    }

    private String resolveWebhookUrl(String appBaseUrl, String port) {
        try {
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(1500);
            factory.setReadTimeout(1500);
            String internalIp = RestClient.builder().requestFactory(factory).build()
                    .get()
                    .uri("http://metadata.google.internal/computeMetadata/v1/instance/network-interfaces/0/ip")
                    .header("Metadata-Flavor", "Google")
                    .retrieve().body(String.class);
            if (internalIp != null && !internalIp.isBlank()) {
                return "http://" + internalIp.trim() + ":" + port + "/api/public/whatsapp/webhook";
            }
        } catch (Exception ignored) {}
        return appBaseUrl.replaceAll("/+$", "") + "/api/public/whatsapp/webhook";
    }

    @Override
    public void updateApiKey(String apiKey) {
        this.apiKeyRef.set(apiKey != null ? apiKey.trim() : "");
        syncWebhookOnStartup();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void syncWebhookOnStartup() {
        String key = apiKeyRef.get();
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            Map<String, Object> config = Map.of(
                    "webhooks", List.of(Map.of(
                            "url", webhookUrl,
                            "events", List.of("message", "poll.vote")
                    ))
            );
            restClient.put()
                    .uri("/api/sessions/{session}", sessionName)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("config", config))
                    .retrieve()
                    .toBodilessEntity();
            log.info("Synced WAHA webhook URL to {}", webhookUrl);
        } catch (Exception ex) {
            log.debug("Could not sync WAHA webhook on startup: {}", ex.getMessage());
        }
    }

    @Override
    public String getApiKey() {
        return this.apiKeyRef.get();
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
            String phone = null;
            String displayName = null;
            if (resp != null && resp.get("me") instanceof Map<?, ?> me) {
                Object idObj = me.get("id");
                if (idObj != null) {
                    phone = "+" + String.valueOf(idObj).replaceAll("@.*$", "").replaceAll(":.*$", "");
                }
                Object nameObj = me.get("pushName");
                if (nameObj != null) {
                    displayName = String.valueOf(nameObj);
                }
            }
            String msg = switch (status.toUpperCase()) {
                case "WORKING" -> "WhatsApp linked and ready";
                case "SCAN_QR_CODE" -> "Scan the QR code below with WhatsApp -> Linked Devices";
                case "STARTING" -> "WhatsApp session is starting, refresh in a few seconds";
                case "STOPPED" -> "Session is stopped. Click Start WhatsApp Session";
                default -> "Session status: " + status;
            };
            return new SessionStatus(working, status, msg, phone, displayName);
        } catch (Exception ex) {
            return new SessionStatus(false, "UNREACHABLE", "WAHA service unavailable: " + ex.getMessage());
        }
    }

    @Override
    public void startSession() {
        Map<String, Object> config = Map.of(
                "webhooks", List.of(Map.of(
                        "url", webhookUrl,
                        "events", List.of("message", "poll.vote")
                ))
        );
        try {
            restClient.post()
                    .uri("/api/sessions/{session}/start", sessionName)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", sessionName, "config", config))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            restClient.post()
                    .uri("/api/sessions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", sessionName, "start", true, "config", config))
                    .retrieve()
                    .toBodilessEntity();
        }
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

    @Override
    public String sendPollMessage(String phoneE164, String questionText, List<String> options, boolean multipleAnswers) {
        String digits = phoneE164.replaceAll("[^0-9]", "");
        String chatId = digits + "@c.us";

        Map<String, Object> payload = Map.of(
                "session", sessionName,
                "chatId", chatId,
                "poll", Map.of(
                        "name", questionText,
                        "options", options,
                        "multipleAnswers", multipleAnswers
                )
        );

        Map<String, Object> resp = restClient.post()
                .uri("/api/sendPoll")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        if (resp != null && resp.containsKey("id")) {
            return String.valueOf(resp.get("id"));
        }
        if (resp != null && resp.get("key") instanceof Map<?, ?> keyMap && keyMap.containsKey("id")) {
            return String.valueOf(keyMap.get("id"));
        }
        return "waha-poll-sent";
    }
}
