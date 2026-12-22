package com.openionpoll.distribution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@ConditionalOnProperty(name = "app.whatsapp.provider", havingValue = "mock")
public class MockWhatsAppAdapter implements WhatsAppGateway {

    private static final Logger log = LoggerFactory.getLogger(MockWhatsAppAdapter.class);

    @Override
    public SessionStatus getSessionStatus() {
        return new SessionStatus(true, "MOCK_WORKING", "Mock WhatsApp adapter active");
    }

    @Override
    public void startSession() {
        // No-op for mock
    }

    @Override
    public byte[] getQrCodePng() {
        return new byte[0];
    }

    @Override
    public String sendTextMessage(String phoneE164, String message) {
        log.info("[MOCK WHATSAPP] To: {} | Message: {}", phoneE164, message);
        return "mock-" + UUID.randomUUID();
    }

    @Override
    public String sendPollMessage(String phoneE164, String questionText, java.util.List<String> options, boolean multipleAnswers) {
        log.info("[MOCK WHATSAPP POLL] To: {} | Q: {} | Options: {}", phoneE164, questionText, options);
        return "mock-poll-" + UUID.randomUUID();
    }
}
