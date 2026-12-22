package com.openionpoll.response;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public/whatsapp")
public class WhatsAppWebhookController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookController.class);
    private final ResponseService responseService;

    public WhatsAppWebhookController(ResponseService responseService) {
        this.responseService = responseService;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> handleWebhook(@RequestBody Map<String, Object> body) {
        String event = String.valueOf(body.getOrDefault("event", ""));
        Object payloadObj = body.get("payload");
        if (!(payloadObj instanceof Map<?, ?> payload)) {
            return ResponseEntity.ok().build();
        }

        if ("message".equalsIgnoreCase(event)) {
            boolean fromMe = Boolean.TRUE.equals(payload.get("fromMe"));
            if (!fromMe) {
                String from = payload.get("from") != null ? String.valueOf(payload.get("from")) : null;
                String text = payload.get("body") != null ? String.valueOf(payload.get("body")) : null;
                log.debug("WAHA message webhook: from={}, text={}", from, text);
                responseService.recordWhatsAppTextReply(from, text);
            }
            return ResponseEntity.ok().build();
        }

        if ("poll.vote".equalsIgnoreCase(event)) {
            Object voteObj = payload.get("vote");
            if (voteObj instanceof Map<?, ?> vote) {
                String pollMsgId = extractPollMessageId(vote, payload);
                String from = vote.get("from") != null ? String.valueOf(vote.get("from")) : null;
                List<String> selectedOptions = extractSelectedOptions(vote.get("selectedOptions"));
                log.debug("WAHA poll.vote webhook: pollMsgId={}, from={}, selected={}", pollMsgId, from, selectedOptions);
                responseService.recordWhatsAppPollVote(pollMsgId, from, selectedOptions);
            }
        }
        return ResponseEntity.ok().build();
    }

    private String extractPollMessageId(Map<?, ?> vote, Map<?, ?> payload) {
        if (vote.get("id") != null) return String.valueOf(vote.get("id"));
        if (payload.get("poll") instanceof Map<?, ?> pollMap && pollMap.get("id") != null) {
            return String.valueOf(pollMap.get("id"));
        }
        return null;
    }

    private List<String> extractSelectedOptions(Object obj) {
        if (obj instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
