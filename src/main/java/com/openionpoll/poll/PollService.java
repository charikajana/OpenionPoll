package com.openionpoll.poll;

import com.openionpoll.common.ApiException;
import com.openionpoll.distribution.DeliveryStatus;
import com.openionpoll.distribution.PollDistributionRepository;
import com.openionpoll.response.ResponseAnswerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class PollService {

    private final PollRepository pollRepository;
    private final PollDistributionRepository distributionRepository;
    private final ResponseAnswerRepository answerRepository;

    public PollService(
            PollRepository pollRepository,
            PollDistributionRepository distributionRepository,
            ResponseAnswerRepository answerRepository) {
        this.pollRepository = pollRepository;
        this.distributionRepository = distributionRepository;
        this.answerRepository = answerRepository;
    }

    public record CreateOptionDto(String optionText) {}
    public record CreateQuestionDto(String questionText, QuestionType questionType, List<CreateOptionDto> options) {}
    public record CreatePollDto(String title, String description, LocalDateTime expiresAt, List<CreateQuestionDto> questions) {}

    public record OptionStat(Long optionId, String optionText, long voteCount, double percentage) {}
    public record QuestionStat(Long questionId, String questionText, String questionType, List<OptionStat> options) {}
    public record GroupParticipation(String groupCode, long invited, long voted) {}
    public record PollAnalytics(
            Long pollId,
            String title,
            String status,
            long totalInvited,
            long totalSent,
            long totalFailed,
            long totalVoted,
            double responseRatePercent,
            List<QuestionStat> questions,
            List<GroupParticipation> groupBreakdown) {}

    @Transactional
    public Poll createPoll(CreatePollDto dto, String createdBy) {
        Poll poll = new Poll();
        poll.setTitle(dto.title().trim());
        poll.setDescription(dto.description());
        poll.setExpiresAt(dto.expiresAt());
        poll.setCreatedBy(createdBy);
        poll.setStatus(PollStatus.ACTIVE);

        int qOrder = 1;
        for (CreateQuestionDto qDto : dto.questions()) {
            Question q = new Question();
            q.setQuestionText(qDto.questionText().trim());
            q.setQuestionType(qDto.questionType() != null ? qDto.questionType() : QuestionType.SINGLE_CHOICE);
            q.setDisplayOrder(qOrder++);
            int oOrder = 1;
            for (CreateOptionDto oDto : qDto.options()) {
                QuestionOption opt = new QuestionOption();
                opt.setOptionText(oDto.optionText().trim());
                opt.setDisplayOrder(oOrder++);
                q.addOption(opt);
            }
            poll.addQuestion(q);
        }
        return pollRepository.save(poll);
    }

    public List<Poll> listPolls() {
        return pollRepository.findAllByOrderByCreatedAtDesc();
    }

    public Poll getPoll(Long pollId) {
        return pollRepository.findById(pollId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Poll not found: " + pollId));
    }

    @Transactional
    public Poll updateStatus(Long pollId, PollStatus status) {
        Poll poll = getPoll(pollId);
        poll.setStatus(status);
        return pollRepository.save(poll);
    }

    @Transactional
    public void deletePoll(Long pollId) {
        if (!pollRepository.existsById(pollId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Poll not found: " + pollId);
        }
        pollRepository.deleteById(pollId);
    }

    @Transactional(readOnly = true)
    public PollAnalytics getAnalytics(Long pollId, String groupCode) {
        Poll poll = getPoll(pollId);
        String filterGroup = (groupCode != null && !groupCode.isBlank() && !"ALL".equalsIgnoreCase(groupCode))
                ? groupCode.trim().toUpperCase()
                : null;

        long totalInvited = distributionRepository.countByPollId(pollId);
        long totalSent = distributionRepository.countByPollIdAndDeliveryStatus(pollId, DeliveryStatus.SENT);
        long totalFailed = distributionRepository.countByPollIdAndDeliveryStatus(pollId, DeliveryStatus.FAILED);
        long totalVoted = distributionRepository.countByPollIdAndHasVotedTrue(pollId);
        double rate = totalInvited == 0 ? 0.0 : Math.round((totalVoted * 1000.0) / totalInvited) / 10.0;

        Map<Long, Long> optionVotes = new HashMap<>();
        var voteRows = (filterGroup == null)
                ? answerRepository.countVotesByOption(pollId)
                : answerRepository.countVotesByOptionAndGroup(pollId, filterGroup);
        for (var row : voteRows) {
            optionVotes.put(row.getOptionId(), row.getVoteCount());
        }

        List<QuestionStat> questionStats = new ArrayList<>();
        for (Question q : poll.getQuestions()) {
            long qTotal = q.getOptions().stream()
                    .mapToLong(o -> optionVotes.getOrDefault(o.getId(), 0L))
                    .sum();
            List<OptionStat> optionStats = q.getOptions().stream()
                    .map(o -> {
                        long count = optionVotes.getOrDefault(o.getId(), 0L);
                        double pct = qTotal == 0 ? 0.0 : Math.round((count * 1000.0) / qTotal) / 10.0;
                        return new OptionStat(o.getId(), o.getOptionText(), count, pct);
                    })
                    .toList();
            questionStats.add(new QuestionStat(q.getId(), q.getQuestionText(), q.getQuestionType().name(), optionStats));
        }

        List<GroupParticipation> groups = answerRepository.getGroupParticipation(pollId).stream()
                .map(p -> new GroupParticipation(p.getGroupCode(), p.getInvitedCount(), p.getVotedCount()))
                .toList();

        return new PollAnalytics(
                poll.getId(),
                poll.getTitle(),
                poll.getStatus().name(),
                totalInvited,
                totalSent,
                totalFailed,
                totalVoted,
                rate,
                questionStats,
                groups
        );
    }
}
