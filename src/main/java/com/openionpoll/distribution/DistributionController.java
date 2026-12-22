package com.openionpoll.distribution;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class DistributionController {

    private final DistributionService distributionService;
    private final WhatsAppGateway whatsAppGateway;

    public DistributionController(DistributionService distributionService, WhatsAppGateway whatsAppGateway) {
        this.distributionService = distributionService;
        this.whatsAppGateway = whatsAppGateway;
    }

    public record DistributeRequest(List<String> targetGroups, boolean sendToAll) {}
    public record ApiKeyRequest(String apiKey) {}

    @GetMapping("/whatsapp/status")
    public WhatsAppGateway.SessionStatus getWhatsAppStatus() {
        return whatsAppGateway.getSessionStatus();
    }

    @PostMapping("/whatsapp/api-key")
    public WhatsAppGateway.SessionStatus updateWhatsAppApiKey(@RequestBody ApiKeyRequest req) {
        whatsAppGateway.updateApiKey(req.apiKey());
        return whatsAppGateway.getSessionStatus();
    }

    @GetMapping("/whatsapp/api-key")
    public Map<String, String> getWhatsAppApiKey() {
        String key = whatsAppGateway.getApiKey();
        return Map.of("apiKey", key != null ? key : "");
    }

    @PostMapping("/whatsapp/start")
    public WhatsAppGateway.SessionStatus startWhatsAppSession() {
        try {
            whatsAppGateway.startSession();
        } catch (Exception ignored) {
            // Status check below will report the exact state
        }
        return whatsAppGateway.getSessionStatus();
    }

    @GetMapping(value = "/whatsapp/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getWhatsAppQr() {
        try {
            byte[] png = whatsAppGateway.getQrCodePng();
            if (png == null || png.length == 0) {
                return ResponseEntity.noContent().build();
            }
            return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(png);
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    @PostMapping("/polls/{pollId}/distribute")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> distribute(@PathVariable Long pollId, @RequestBody DistributeRequest req) {
        int queued = distributionService.queueDistribution(pollId, req.targetGroups(), req.sendToAll());
        return Map.of("pollId", pollId, "queuedRecipients", queued);
    }

    @GetMapping("/polls/{pollId}/distributions")
    public List<PollDistribution> listDistributions(@PathVariable Long pollId) {
        return distributionService.getDistributions(pollId);
    }
}
