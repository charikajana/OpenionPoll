package com.openionpoll.distribution;

public interface WhatsAppGateway {
    record SessionStatus(boolean connected, String status, String message) {}

    SessionStatus getSessionStatus();

    String sendTextMessage(String phoneE164, String message);
}
