package com.openionpoll;

import com.openionpoll.audience.AudienceService;
import com.openionpoll.common.ApiException;
import com.openionpoll.distribution.DistributionService;
import com.openionpoll.distribution.PollDistributionRepository;
import com.openionpoll.poll.Poll;
import com.openionpoll.poll.PollService;
import com.openionpoll.poll.QuestionType;
import com.openionpoll.response.ResponseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OpinionPollIntegrationTest {

    @Autowired
    private AudienceService audienceService;

    @Autowired
    private PollService pollService;

    @Autowired
    private DistributionService distributionService;

    @Autowired
    private PollDistributionRepository distributionRepository;

    @Autowired
    private ResponseService responseService;

    @Test
    void fullPollLifecycleAndDuplicateVotePrevention() {
        // 1. Register students in CSE and ECE
        audienceService.createOrUpdateContact("Alice", "+919800000001", "CSE01", List.of("CSE"));
        audienceService.createOrUpdateContact("Bob", "+919800000002", "ECE01", List.of("ECE"));

        // 2. Admin creates a poll
        var pollReq = new PollService.CreatePollDto(
                "Preferred Lab Timing",
                "Department opinion",
                null,
                List.of(new PollService.CreateQuestionDto(
                        "Which slot?",
                        QuestionType.SINGLE_CHOICE,
                        List.of(new PollService.CreateOptionDto("Morning"), new PollService.CreateOptionDto("Afternoon"))
                ))
        );
        Poll poll = pollService.createPoll(pollReq, "admin");
        assertNotNull(poll.getId());

        // 3. Distribute only to CSE
        int queued = distributionService.queueDistribution(poll.getId(), List.of("CSE"), false);
        assertEquals(1, queued);

        var distributions = distributionRepository.findByPollIdOrderByCreatedAtDesc(poll.getId());
        assertEquals(1, distributions.size());
        String token = distributions.get(0).getToken();

        // 4. Student opens poll and votes
        var view = responseService.getPollByToken(token);
        assertFalse(view.alreadyVoted());
        Long qId = view.questions().get(0).id();
        Long optId = view.questions().get(0).options().get(0).id();

        responseService.submitResponse(new ResponseService.SubmitPollRequest(
                token,
                List.of(new ResponseService.AnswerSubmission(qId, List.of(optId)))
        ));

        // 5. Duplicate vote must be rejected
        assertThrows(ApiException.class, () ->
                responseService.submitResponse(new ResponseService.SubmitPollRequest(
                        token,
                        List.of(new ResponseService.AnswerSubmission(qId, List.of(optId)))
                ))
        );

        // 6. Verify dashboard analytics (both ALL and CSE filter)
        var allAnalytics = pollService.getAnalytics(poll.getId(), "ALL");
        assertEquals(1, allAnalytics.totalVoted());

        var analytics = pollService.getAnalytics(poll.getId(), "CSE");
        assertEquals(1, analytics.totalInvited());
        assertEquals(1, analytics.totalVoted());
        assertEquals(100.0, analytics.responseRatePercent());
        assertEquals(1, analytics.questions().get(0).options().get(0).voteCount());
    }
}
