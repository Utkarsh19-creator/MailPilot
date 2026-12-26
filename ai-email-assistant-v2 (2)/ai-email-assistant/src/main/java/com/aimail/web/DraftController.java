package com.aimail.web;

import com.aimail.draft.DraftService;
import com.aimail.model.AccountEntity;
import com.aimail.model.DraftReply;
import com.aimail.model.EmailEntity;
import com.aimail.repo.EmailRepo;
import com.aimail.web.Dtos.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class DraftController {
    private final CurrentAccount current;
    private final DraftService drafts;
    private final EmailRepo emails;

    public DraftController(CurrentAccount current, DraftService drafts, EmailRepo emails) {
        this.current = current;
        this.drafts = drafts;
        this.emails = emails;
    }

    @GetMapping("/drafts")
    public List<DraftDto> pending(HttpSession s) {
        AccountEntity acc = current.require(s);
        return drafts.pending(acc.id).stream()
                .map(d -> DraftDto.of(d, emails.findById(d.emailId).orElse(null))).toList();
    }

    @PostMapping("/emails/{emailId}/draft/regenerate")
    public DraftDto regenerate(HttpSession s, @PathVariable Long emailId, @RequestBody(required = false) RegenerateRequest req) {
        AccountEntity acc = current.require(s);
        EmailEntity e = emails.findByIdAndAccountId(emailId, acc.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        DraftReply d = drafts.generate(acc, e, req == null ? null : req.tone(), req == null ? null : req.notes())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "This sender doesn't accept replies"));
        return DraftDto.of(d, e);
    }

    @PutMapping("/drafts/{id}")
    public DraftDto edit(HttpSession s, @PathVariable Long id, @RequestBody EditRequest req) {
        AccountEntity acc = current.require(s);
        DraftReply d = drafts.edit(acc, id, req.body());
        return DraftDto.of(d, emails.findById(d.emailId).orElse(null));
    }

    /** The only endpoint that sends mail. Body must contain "confirmed": true. */
    @PostMapping("/drafts/{id}/send")
    public ResponseEntity<Void> send(HttpSession s, @PathVariable Long id, @RequestBody SendRequest req) {
        drafts.send(current.require(s), id, req.body(), req.confirmed());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/drafts/{id}/discard")
    public ResponseEntity<Void> discard(HttpSession s, @PathVariable Long id) {
        drafts.discard(current.require(s), id);
        return ResponseEntity.noContent().build();
    }
}
