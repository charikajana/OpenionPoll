package com.openionpoll.response;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public/polls")
public class PublicPollController {

    private final ResponseService responseService;

    public PublicPollController(ResponseService responseService) {
        this.responseService = responseService;
    }

    public record SubmitReq(@NotBlank String token, @NotEmpty List<ResponseService.AnswerSubmission> answers) {}
    public record SingleAnswerReq(@NotBlank String token, Long questionId, @NotEmpty List<Long> selectedOptionIds) {}

    @GetMapping("/by-token/{token}")
    public ResponseService.PublicPollView getByToken(@PathVariable String token) {
        return responseService.getPollByToken(token);
    }

    @PostMapping("/answer")
    public Map<String, String> submitSingleAnswer(@Valid @RequestBody SingleAnswerReq req) {
        responseService.submitSingleAnswer(req.token(), req.questionId(), req.selectedOptionIds());
        return Map.of("message", "Saved");
    }

    @PostMapping("/submit")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> submit(@Valid @RequestBody SubmitReq req) {
        responseService.submitResponse(new ResponseService.SubmitPollRequest(req.token(), req.answers()));
        return Map.of("message", "Thank you! Your opinion has been recorded.");
    }
}
