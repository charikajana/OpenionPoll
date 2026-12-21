package com.openionpoll.response;

import com.openionpoll.common.ApiException;
import com.openionpoll.distribution.PollDistribution;
import com.openionpoll.distribution.PollDistributionRepository;
import com.openionpoll.poll.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ResponseService {

    private final PollDistributionRepository distributionRepository;
    private final PollResponseRepository responseRepository;

    public ResponseService(
            PollDistributionRepository distributionRepository,
            PollResponseRepository responseRepository) {
        this.distributionRepository = distributionRepository;
        this.responseRepository = responseRepository;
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

    private void validatePollOpen(Poll poll) {
        if (poll.getStatus() != PollStatus.ACTIVE) {
            throw new ApiException(HttpStatus.GONE, "This poll is no longer active");
        }
        if (poll.getExpiresAt() != null && poll.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.GONE, "This poll has expired");
        }
    }
}
