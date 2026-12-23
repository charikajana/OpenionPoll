package com.openionpoll.audience;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AudienceController {

    private final AudienceService audienceService;

    public AudienceController(AudienceService audienceService) {
        this.audienceService = audienceService;
    }

    public record CreateGroupRequest(@NotBlank String code, @NotBlank String name) {}
    public record CreateContactRequest(
            @NotBlank String fullName,
            @NotBlank String phoneE164,
            String rollNumber,
            List<String> groupCodes) {}

    @GetMapping("/groups")
    public List<AudienceGroup> listGroups() {
        return audienceService.listGroups();
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    public AudienceGroup createGroup(@Valid @RequestBody CreateGroupRequest req) {
        return audienceService.createGroup(req.code(), req.name());
    }

    @GetMapping("/contacts")
    public List<Contact> listContacts() {
        return audienceService.listContacts();
    }

    @PostMapping("/contacts")
    @ResponseStatus(HttpStatus.CREATED)
    public Contact createContact(@Valid @RequestBody CreateContactRequest req) {
        return audienceService.createOrUpdateContact(req.fullName(), req.phoneE164(), req.rollNumber(), req.groupCodes());
    }

    @PostMapping("/contacts/import")
    public Map<String, Object> importContacts(@RequestParam("file") MultipartFile file) {
        int imported = audienceService.importContactsFile(file);
        return Map.of("importedCount", imported);
    }

    @GetMapping(value = "/contacts/sample-csv", produces = "text/csv")
    public org.springframework.http.ResponseEntity<String> sampleCsv() {
        String csv = "Full Name,Phone,Roll Number,Group\n"
                + "Rahul Sharma,+919876543210,21CS001,CSE\n"
                + "Priya Nair,+919876543211,21EC002,ECE\n";
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=students_sample.csv")
                .body(csv);
    }
}
