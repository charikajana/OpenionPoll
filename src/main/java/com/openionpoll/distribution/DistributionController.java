package com.openionpoll.distribution;

import org.springframework.http.HttpStatus;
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

    @GetMapping("/whatsapp/status")
    public WhatsAppGateway.SessionStatus getWhatsAppStatus() {
        return whatsAppGateway.getSessionStatus();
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
