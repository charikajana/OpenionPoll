package com.openionpoll.distribution;

public interface WhatsAppGateway {
    record SessionStatus(boolean connected, String status, String message) {}

    SessionStatus getSessionStatus();

    void startSession();

    default void updateApiKey(String apiKey) {}

    byte[] getQrCodePng();

    String sendTextMessage(String phoneE164, String message);
}
