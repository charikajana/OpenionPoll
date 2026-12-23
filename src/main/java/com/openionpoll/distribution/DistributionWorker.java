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
    private final String baseUrl;
    private final int maxRetries;

    public DistributionWorker(
            PollDistributionRepository distributionRepository,
            PollSentQuestionRepository sentQuestionRepository,
            WhatsAppGateway whatsAppGateway,
            @Value("${app.base-url}") String baseUrl,
            @Value("${server.port:8080}") String serverPort,
            @Value("${app.whatsapp.max-retries:3}") int maxRetries) {
        this.distributionRepository = distributionRepository;
        this.sentQuestionRepository = sentQuestionRepository;
        this.whatsAppGateway = whatsAppGateway;
        this.baseUrl = resolveBaseUrl(baseUrl, serverPort);
        this.maxRetries = maxRetries;
    }

    private String resolveBaseUrl(String configured, String port) {
        if (configured != null && !configured.contains("localhost")) {
            return configured.replaceAll("/+$", "");
        }
        try {
            var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(1500);
            factory.setReadTimeout(1500);
            String ip = org.springframework.web.client.RestClient.builder().requestFactory(factory).build()
                    .get()
                    .uri("http://metadata.google.internal/computeMetadata/v1/instance/network-interfaces/0/access-configs/0/external-ip")
                    .header("Metadata-Flavor", "Google")
                    .retrieve()
                    .body(String.class);
            if (ip != null && !ip.isBlank()) {
                return "http://" + ip.trim() + ":" + port;
            }
        } catch (Exception ignored) {}
        return configured != null ? configured.replaceAll("/+$", "") : "http://localhost:8080";
    }

    private static final String[] SMILEYS = {"😄", "🙂", "😐", "🙁", "😞"};

    public static String formatAllQuestionsMessage(String pollTitle, List<Question> questions, String voteUrl) {
        StringBuilder sb = new StringBuilder();
        sb.append("*").append(pollTitle).append("*\n\n");
        for (int qi = 0; qi < questions.size(); qi++) {
            Question q = questions.get(qi);
            sb.append("Q").append(qi + 1).append(". ").append(q.getQuestionText()).append("\n");
            List<QuestionOption> opts = q.getOptions();
            boolean useSmileys = opts.size() == 5;
            for (int oi = 0; oi < opts.size(); oi++) {
                String prefix = useSmileys ? SMILEYS[oi] + " " : "";
                sb.append("  ").append(oi + 1).append(". ").append(prefix).append(opts.get(oi).getOptionText()).append("\n");
            }
            sb.append("\n");
        }
        sb.append("Tap here to rate with smileys:\n").append(voteUrl).append("\n\n");
        if (questions.size() == 1) {
            sb.append("Or reply with the option number (e.g., 1) to submit.");
        } else {
            sb.append("Or reply with one option number per question (e.g., 1,2) to submit.");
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
            String lastMsgId = null;
            for (Question q : questions) {
                List<String> optionTexts = q.getOptions().stream()
                        .map(QuestionOption::getOptionText)
                        .toList();
                boolean multi = q.getQuestionType() == com.openionpoll.poll.QuestionType.MULTI_CHOICE;
                String msgId = whatsAppGateway.sendPollMessage(phone, q.getQuestionText(), optionTexts, multi);
                lastMsgId = msgId;

                PollSentQuestion psq = new PollSentQuestion();
                psq.setDistribution(dist);
                psq.setQuestion(q);
                psq.setExternalMessageId(msgId);
                sentQuestionRepository.save(psq);
            }

            dist.setDeliveryStatus(DeliveryStatus.SENT);
            dist.setExternalMessageId(lastMsgId);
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
