package com.openionpoll.distribution;

import com.openionpoll.poll.Question;
import com.openionpoll.poll.QuestionOption;
import com.openionpoll.poll.QuestionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Component
public class DistributionWorker {

    private static final Logger log = LoggerFactory.getLogger(DistributionWorker.class);

    private final PollDistributionRepository distributionRepository;
    private final PollSentQuestionRepository sentQuestionRepository;
    private final WhatsAppGateway whatsAppGateway;
    private final int maxRetries;

    public DistributionWorker(
            PollDistributionRepository distributionRepository,
            PollSentQuestionRepository sentQuestionRepository,
            WhatsAppGateway whatsAppGateway,
            @Value("${app.whatsapp.max-retries:3}") int maxRetries) {
        this.distributionRepository = distributionRepository;
        this.sentQuestionRepository = sentQuestionRepository;
        this.whatsAppGateway = whatsAppGateway;
        this.maxRetries = maxRetries;
    }

    public static String formatQuestionMessage(String pollTitle, Question q, boolean includeHeader) {
        StringBuilder sb = new StringBuilder();
        if (includeHeader) {
            sb.append("*").append(pollTitle).append("*\n\n");
        }
        sb.append(q.getQuestionText()).append("\n\n");
        List<QuestionOption> opts = q.getOptions();
        for (int i = 0; i < opts.size(); i++) {
            sb.append(i + 1).append(". ").append(opts.get(i).getOptionText()).append("\n");
        }
        sb.append("\nReply with the option number");
        if (q.getQuestionType() == QuestionType.MULTI_CHOICE) {
            sb.append("s (e.g., 1,2)");
        } else {
            sb.append(" (e.g., 1)");
        }
        sb.append(" to submit your response.");
        return sb.toString();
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
        String phone = dist.getContact().getPhoneE164();
        List<Question> questions = dist.getPoll().getQuestions();
        if (questions.isEmpty()) {
            dist.setDeliveryStatus(DeliveryStatus.FAILED);
            dist.setErrorMessage("Poll has no questions");
            distributionRepository.save(dist);
            return;
        }

        try {
            // Send the first question as a numbered WhatsApp text message (no "View votes" link)
            Question firstQuestion = questions.get(0);
            String msg = formatQuestionMessage(dist.getPoll().getTitle(), firstQuestion, true);
            String msgId = whatsAppGateway.sendTextMessage(phone, msg);

            PollSentQuestion psq = new PollSentQuestion();
            psq.setDistribution(dist);
            psq.setQuestion(firstQuestion);
            psq.setExternalMessageId(msgId);
            sentQuestionRepository.save(psq);

            dist.setDeliveryStatus(DeliveryStatus.SENT);
            dist.setExternalMessageId(msgId);
            dist.setSentAt(LocalDateTime.now());
            dist.setErrorMessage(null);
        } catch (Exception ex) {
            log.warn("WhatsApp send failed for {}: {}", phone, ex.getMessage());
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
