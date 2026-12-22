package com.openionpoll.response;

import com.openionpoll.common.ApiException;
import com.openionpoll.distribution.DeliveryStatus;
import com.openionpoll.distribution.DistributionWorker;
import com.openionpoll.distribution.PollDistribution;
import com.openionpoll.distribution.PollDistributionRepository;
import com.openionpoll.distribution.PollSentQuestion;
import com.openionpoll.distribution.PollSentQuestionRepository;
import com.openionpoll.distribution.WhatsAppGateway;
import com.openionpoll.poll.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ResponseService {

    private static final Logger log = LoggerFactory.getLogger(ResponseService.class);

    private final PollDistributionRepository distributionRepository;
    private final PollResponseRepository responseRepository;
    private final PollSentQuestionRepository sentQuestionRepository;
    private final WhatsAppGateway whatsAppGateway;

    public ResponseService(
            PollDistributionRepository distributionRepository,
            PollResponseRepository responseRepository,
            PollSentQuestionRepository sentQuestionRepository,
            WhatsAppGateway whatsAppGateway) {
        this.distributionRepository = distributionRepository;
        this.responseRepository = responseRepository;
        this.sentQuestionRepository = sentQuestionRepository;
        this.whatsAppGateway = whatsAppGateway;
    }

    public record PublicOptionDto(Long id, String optionText) {}
    public record PublicQuestionDto(Long id, String questionText, String questionType, List<PublicOptionDto> options) {}
    public record PublicPollView(Long pollId, String title, String description, String respondentName, boolean alreadyVoted, List<PublicQuestionDto> questions) {}
    public record AnswerSubmission(Long questionId, List<Long> selectedOptionIds) {}
    public record SubmitPollRequest(String token, List<AnswerSubmission> answers) {}

    @Transactional(readOnly = true)
    public PublicPollView getPollByToken(String token) {
        PollDistribution dist = distributionRepository.findByToken(token)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invalid or expired poll link"));

        Poll poll = dist.getPoll();
        validatePollOpen(poll);

        List<PublicQuestionDto> questions = poll.getQuestions().stream()
                .map(q -> new PublicQuestionDto(
                        q.getId(),
                        q.getQuestionText(),
                        q.getQuestionType().name(),
                        q.getOptions().stream()
                                .map(o -> new PublicOptionDto(o.getId(), o.getOptionText()))
                                .toList()))
                .toList();

        return new PublicPollView(
                poll.getId(),
                poll.getTitle(),
                poll.getDescription(),
                dist.getContact().getFullName(),
                dist.isHasVoted(),
                questions
        );
    }

    @Transactional
    public void submitResponse(SubmitPollRequest req) {
        PollDistribution dist = distributionRepository.findByTokenForUpdate(req.token())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invalid poll token"));

        if (dist.isHasVoted()) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already submitted your opinion for this poll");
        }

        Poll poll = dist.getPoll();
        validatePollOpen(poll);

        Map<Long, Question> questionMap = poll.getQuestions().stream()
                .collect(Collectors.toMap(Question::getId, q -> q));

        if (req.answers() == null || req.answers().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please select at least one answer");
        }

        PollResponse response = new PollResponse();
        response.setPoll(poll);
        response.setDistribution(dist);

        for (AnswerSubmission ans : req.answers()) {
            Question question = questionMap.get(ans.questionId());
            if (question == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid questionId: " + ans.questionId());
            }
            if (ans.selectedOptionIds() == null || ans.selectedOptionIds().isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Missing selection for question: " + question.getQuestionText());
            }
            if (question.getQuestionType() == QuestionType.SINGLE_CHOICE && ans.selectedOptionIds().size() > 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only one option allowed for: " + question.getQuestionText());
            }

            Map<Long, QuestionOption> optionMap = question.getOptions().stream()
                    .collect(Collectors.toMap(QuestionOption::getId, o -> o));

            for (Long optId : new HashSet<>(ans.selectedOptionIds())) {
                QuestionOption opt = optionMap.get(optId);
                if (opt == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid optionId: " + optId);
                }
                ResponseAnswer ra = new ResponseAnswer();
                ra.setQuestion(question);
                ra.setOption(opt);
                response.addAnswer(ra);
            }
        }

        responseRepository.save(response);
        dist.setHasVoted(true);
        distributionRepository.save(dist);
    }

    @Transactional
    public void recordWhatsAppPollVote(String pollMessageId, String voterChatId, List<String> selectedOptions) {
        if (pollMessageId == null || selectedOptions == null || selectedOptions.isEmpty()) {
            return;
        }
        Optional<PollSentQuestion> sentOpt = sentQuestionRepository.findByExternalMessageId(pollMessageId);
        if (sentOpt.isEmpty()) {
            log.warn("Received poll.vote for unknown pollMessageId={} from={}", pollMessageId, voterChatId);
            return;
        }

        PollSentQuestion sent = sentOpt.get();
        PollDistribution dist = sent.getDistribution();
        Poll poll = dist.getPoll();
        Question question = sent.getQuestion();

        if (poll.getStatus() != PollStatus.ACTIVE) {
            return;
        }

        PollResponse response = responseRepository.findByDistributionId(dist.getId()).orElseGet(() -> {
            PollResponse r = new PollResponse();
            r.setPoll(poll);
            r.setDistribution(dist);
            return r;
        });

        // Replace previous answers for this specific question if user updated their WhatsApp poll vote
        response.getAnswers().removeIf(a -> a.getQuestion().getId().equals(question.getId()));

        Map<String, QuestionOption> byText = question.getOptions().stream()
                .collect(Collectors.toMap(o -> o.getOptionText().trim().toLowerCase(), o -> o, (a, b) -> a));

        for (String optText : selectedOptions) {
            if (optText == null) continue;
            QuestionOption matched = byText.get(optText.trim().toLowerCase());
            if (matched != null) {
                ResponseAnswer ra = new ResponseAnswer();
                ra.setQuestion(question);
                ra.setOption(matched);
                response.addAnswer(ra);
            }
        }

        responseRepository.save(response);
        dist.setHasVoted(true);
        distributionRepository.save(dist);
        log.info("Recorded WhatsApp poll.vote for pollId={}, questionId={}, contact={}",
                poll.getId(), question.getId(), dist.getContact().getPhoneE164());
    }

    @Transactional
    public void recordWhatsAppTextReply(String fromChatId, String replyBody) {
        if (fromChatId == null || replyBody == null || replyBody.isBlank()) {
            return;
        }
        String phone = "+" + fromChatId.replaceAll("@.*$", "").replaceAll("[^0-9]", "");
        Optional<PollDistribution> distOpt = distributionRepository
                .findFirstByContactPhoneE164AndDeliveryStatusAndHasVotedFalseOrderBySentAtDesc(phone, DeliveryStatus.SENT);
        if (distOpt.isEmpty()) {
            return;
        }

        PollDistribution dist = distOpt.get();
        Poll poll = dist.getPoll();
        if (poll.getStatus() != PollStatus.ACTIVE) {
            return;
        }

        PollResponse response = responseRepository.findByDistributionId(dist.getId()).orElseGet(() -> {
            PollResponse r = new PollResponse();
            r.setPoll(poll);
            r.setDistribution(dist);
            return r;
        });

        Set<Long> answeredQuestionIds = response.getAnswers().stream()
                .map(a -> a.getQuestion().getId())
                .collect(Collectors.toSet());

        Optional<Question> currentOpt = poll.getQuestions().stream()
                .filter(q -> !answeredQuestionIds.contains(q.getId()))
                .findFirst();
        if (currentOpt.isEmpty()) {
            return;
        }

        Question currentQ = currentOpt.get();
        List<QuestionOption> selected = parseOptionSelection(currentQ, replyBody.trim());
        if (selected.isEmpty()) {
            try {
                whatsAppGateway.sendTextMessage(phone,
                        "Invalid choice. Please reply with a number from 1 to " + currentQ.getOptions().size() + ".");
            } catch (Exception ignored) {}
            return;
        }

        for (QuestionOption opt : selected) {
            ResponseAnswer ra = new ResponseAnswer();
            ra.setQuestion(currentQ);
            ra.setOption(opt);
            response.addAnswer(ra);
        }
        responseRepository.save(response);
        answeredQuestionIds.add(currentQ.getId());

        Optional<Question> nextOpt = poll.getQuestions().stream()
                .filter(q -> !answeredQuestionIds.contains(q.getId()))
                .findFirst();

        if (nextOpt.isPresent()) {
            Question nextQ = nextOpt.get();
            try {
                String msgId = whatsAppGateway.sendTextMessage(phone,
                        DistributionWorker.formatQuestionMessage(poll.getTitle(), nextQ, false));
                PollSentQuestion psq = new PollSentQuestion();
                psq.setDistribution(dist);
                psq.setQuestion(nextQ);
                psq.setExternalMessageId(msgId);
                sentQuestionRepository.save(psq);
            } catch (Exception ex) {
                log.warn("Failed sending next question to {}: {}", phone, ex.getMessage());
            }
        } else {
            dist.setHasVoted(true);
            distributionRepository.save(dist);
            try {
                whatsAppGateway.sendTextMessage(phone,
                        "Thank you! Your response for *" + poll.getTitle() + "* has been submitted.");
            } catch (Exception ignored) {}
        }
    }

    private List<QuestionOption> parseOptionSelection(Question q, String reply) {
        List<QuestionOption> opts = q.getOptions();
        List<QuestionOption> result = new ArrayList<>();
        String[] tokens = (q.getQuestionType() == QuestionType.MULTI_CHOICE)
                ? reply.split("[,\\s]+")
                : new String[]{reply};

        for (String token : tokens) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            try {
                int idx = Integer.parseInt(t);
                if (idx >= 1 && idx <= opts.size()) {
                    QuestionOption opt = opts.get(idx - 1);
                    if (!result.contains(opt)) result.add(opt);
                    continue;
                }
            } catch (NumberFormatException ignored) {}

            opts.stream()
                    .filter(o -> o.getOptionText().equalsIgnoreCase(t))
                    .findFirst()
                    .ifPresent(opt -> {
                        if (!result.contains(opt)) result.add(opt);
                    });
        }
        return result;
    }

    private void validatePollOpen(Poll poll) {
        if (poll.getStatus() != PollStatus.ACTIVE) {
            throw new ApiException(HttpStatus.GONE, "This poll is no longer active");
        }
        if (poll.getExpiresAt() != null && poll.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.GONE, "This poll has expired");
        }
    }
}
