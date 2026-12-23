package com.openionpoll.poll;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin/polls")
public class PollController {

    private final PollService pollService;

    public PollController(PollService pollService) {
        this.pollService = pollService;
    }

    public record OptionReq(@NotBlank String optionText) {}
    public record QuestionReq(@NotBlank String questionText, QuestionType questionType, @NotEmpty List<@Valid OptionReq> options) {}
    public record CreatePollReq(@NotBlank String title, String description, LocalDateTime expiresAt, @NotEmpty List<@Valid QuestionReq> questions) {}
    public record StatusReq(PollStatus status) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Poll createPoll(@Valid @RequestBody CreatePollReq req, Authentication auth) {
        var dto = new PollService.CreatePollDto(
                req.title(),
                req.description(),
                req.expiresAt(),
                req.questions().stream()
                        .map(q -> new PollService.CreateQuestionDto(
                                q.questionText(),
                                q.questionType(),
                                q.options().stream().map(o -> new PollService.CreateOptionDto(o.optionText())).toList()))
                        .toList()
        );
        return pollService.createPoll(dto, auth != null ? auth.getName() : "admin");
    }

    @GetMapping
    public List<Poll> listPolls() {
        return pollService.listPolls();
    }

    @PatchMapping("/{pollId}/status")
    public Poll updateStatus(@PathVariable Long pollId, @RequestBody StatusReq req) {
        return pollService.updateStatus(pollId, req.status());
    }

    @DeleteMapping("/{pollId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePoll(@PathVariable Long pollId) {
        pollService.deletePoll(pollId);
    }

    @GetMapping("/{pollId}/analytics")
    public PollService.PollAnalytics getAnalytics(
            @PathVariable Long pollId,
            @RequestParam(required = false) String groupCode) {
        return pollService.getAnalytics(pollId, groupCode);
    }
}
