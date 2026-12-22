package com.openionpoll.distribution;

import com.openionpoll.poll.Question;
import com.openionpoll.poll.QuestionOption;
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

    public static String formatAllQuestionsMessage(String pollTitle, List<Question> questions) {
        StringBuilder sb = new StringBuilder();
        sb.append("*").append(pollTitle).append("*\n\n");
        for (int qi = 0; qi < questions.size(); qi++) {
            Question q = questions.get(qi);
            sb.append("Q").append(qi + 1).append(". ").append(q.getQuestionText()).append("\n");
            List<QuestionOption> opts = q.getOptions();
            for (int oi = 0; oi < opts.size(); oi++) {
                sb.append("  ").append(oi + 1).append(". ").append(opts.get(oi).getOptionText()).append("\n");
            }
            sb.append("\n");
        }
        if (questions.size() == 1) {
            sb.append("Reply with the option number (e.g., 1) to submit.");
        } else {
            sb.append("Reply with one option number per question (e.g., 1,2 or Q1:1 Q2:2) to submit.");
        }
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
            String msg = formatAllQuestionsMessage(dist.getPoll().getTitle(), questions);
            String msgId = whatsAppGateway.sendTextMessage(phone, msg);

            for (Question q : questions) {
                PollSentQuestion psq = new PollSentQuestion();
                psq.setDistribution(dist);
                psq.setQuestion(q);
                psq.setExternalMessageId(msgId);
                sentQuestionRepository.save(psq);
            }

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
