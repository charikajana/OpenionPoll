package com.openionpoll.distribution;

import java.util.List;

public interface WhatsAppGateway {
    record SessionStatus(boolean connected, String status, String message, String phoneNumber, String displayName) {
        public SessionStatus(boolean connected, String status, String message) {
            this(connected, status, message, null, null);
        }
    }

    SessionStatus getSessionStatus();

    void startSession();

    default void updateApiKey(String apiKey) {}

    default String getApiKey() { return ""; }

    byte[] getQrCodePng();

    String sendTextMessage(String phoneE164, String message);

    String sendPollMessage(String phoneE164, String questionText, List<String> options, boolean multipleAnswers);
}
