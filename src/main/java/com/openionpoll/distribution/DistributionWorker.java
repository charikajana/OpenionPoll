package com.openionpoll.distribution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Component
public class DistributionWorker {

    private static final Logger log = LoggerFactory.getLogger(DistributionWorker.class);

    private final PollDistributionRepository distributionRepository;
    private final WhatsAppGateway whatsAppGateway;
    private final String baseUrl;
    private final int maxRetries;

    public DistributionWorker(
            PollDistributionRepository distributionRepository,
            WhatsAppGateway whatsAppGateway,
            @Value("${app.base-url}") String baseUrl,
            @Value("${app.whatsapp.max-retries:3}") int maxRetries) {
        this.distributionRepository = distributionRepository;
        this.whatsAppGateway = whatsAppGateway;
        this.baseUrl = baseUrl;
        this.maxRetries = maxRetries;
    }

    @Scheduled(fixedDelayString = "${app.whatsapp.dispatch-delay-ms:4000}")
    @Transactional
    public void processNextPending() {
        Optional<PollDistribution> opt = distributionRepository
                .findFirstByDeliveryStatusAndRetryCountLessThanOrderByCreatedAtAsc(DeliveryStatus.PENDING, maxRetries);
        if (opt.isEmpty()) {
            return;
        }

        PollDistribution dist = opt.get();
        String voteUrl = baseUrl + "/vote?token=" + dist.getToken();
        String message = String.format(
                "Hello %s,\nYou are invited to share your opinion on: *%s*\n\nVote here: %s",
                dist.getContact().getFullName(),
                dist.getPoll().getTitle(),
                voteUrl
        );

        try {
            String msgId = whatsAppGateway.sendTextMessage(dist.getContact().getPhoneE164(), message);
            dist.setDeliveryStatus(DeliveryStatus.SENT);
            dist.setExternalMessageId(msgId);
            dist.setSentAt(LocalDateTime.now());
            dist.setErrorMessage(null);
        } catch (Exception ex) {
            log.warn("WhatsApp send failed for {}: {}", dist.getContact().getPhoneE164(), ex.getMessage());
            int retries = dist.getRetryCount() + 1;
            dist.setRetryCount(retries);
            dist.setErrorMessage(ex.getMessage());
            if (retries >= maxRetries) {
                dist.setDeliveryStatus(DeliveryStatus.FAILED);
            }
        }
        distributionRepository.save(dist);
    }
}
