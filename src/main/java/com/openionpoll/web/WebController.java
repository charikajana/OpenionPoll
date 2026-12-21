package com.openionpoll.web;

import com.openionpoll.audience.AudienceService;
import com.openionpoll.distribution.DistributionService;
import com.openionpoll.distribution.WhatsAppGateway;
import com.openionpoll.poll.PollService;
import com.openionpoll.response.ResponseService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
public class WebController {

    private final PollService pollService;
    private final AudienceService audienceService;
    private final DistributionService distributionService;
    private final WhatsAppGateway whatsAppGateway;
    private final ResponseService responseService;

    public WebController(
            PollService pollService,
            AudienceService audienceService,
            DistributionService distributionService,
            WhatsAppGateway whatsAppGateway,
            ResponseService responseService) {
        this.pollService = pollService;
        this.audienceService = audienceService;
        this.distributionService = distributionService;
        this.whatsAppGateway = whatsAppGateway;
        this.responseService = responseService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/admin/dashboard";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/admin/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("polls", pollService.listPolls());
        model.addAttribute("groups", audienceService.listGroups());
        model.addAttribute("contacts", audienceService.listContacts());
        model.addAttribute("waStatus", whatsAppGateway.getSessionStatus());
        return "admin/dashboard";
    }

    @GetMapping("/admin/polls/{pollId}")
    public String pollAnalytics(
            @PathVariable Long pollId,
            @RequestParam(required = false, defaultValue = "ALL") String group,
            Model model) {
        model.addAttribute("analytics", pollService.getAnalytics(pollId, group));
        model.addAttribute("groups", audienceService.listGroups());
        model.addAttribute("selectedGroup", group);
        model.addAttribute("distributions", distributionService.getDistributions(pollId));
        return "admin/poll_analytics";
    }

    @PostMapping("/admin/polls/{pollId}/distribute-web")
    public String distributeFromWeb(
            @PathVariable Long pollId,
            @RequestParam(required = false) List<String> targetGroups,
            @RequestParam(defaultValue = "false") boolean sendToAll) {
        distributionService.queueDistribution(pollId, targetGroups, sendToAll);
        return "redirect:/admin/polls/" + pollId + "?distributed=true";
    }

    @GetMapping("/vote")
    public String votePage(@RequestParam String token, Model model) {
        try {
            model.addAttribute("poll", responseService.getPollByToken(token));
            model.addAttribute("token", token);
        } catch (Exception ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "vote";
    }
}
