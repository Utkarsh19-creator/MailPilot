package com.aimail.web;

import com.aimail.model.AccountEntity;
import com.aimail.repo.AccountRepo;
import com.aimail.sync.EmailSyncService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * Receiver for Google Cloud Pub/Sub push messages from Gmail "watch". Gmail tells us "this mailbox changed";
 * we start a sync right away instead of waiting for the next poll. Protected by a shared secret in the URL:
 * configure the Pub/Sub push endpoint as  https://your-host/gmail/push?token=<GMAIL_PUSH_TOKEN>
 */
@RestController
public class PushController {
    private final AccountRepo accounts;
    private final EmailSyncService sync;
    private final ObjectMapper om;
    private final String token;

    public PushController(AccountRepo accounts, EmailSyncService sync, ObjectMapper om,
                          @Value("${app.gmail.push-token:}") String token) {
        this.accounts = accounts;
        this.sync = sync;
        this.om = om;
        this.token = token;
    }

    @PostMapping("/gmail/push")
    public ResponseEntity<Void> push(@RequestParam(defaultValue = "") String token, @RequestBody JsonNode body) {
        if (this.token.isBlank() || !MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8), this.token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        try {
            String data = body.path("message").path("data").asText("");
            JsonNode n = om.readTree(Base64.getDecoder().decode(data));
            accounts.findByEmail(n.path("emailAddress").asText("")).ifPresent((AccountEntity a) -> sync.syncAsync(a));
        } catch (Exception ignored) {
            // malformed push: acknowledge anyway so Pub/Sub does not retry forever
        }
        return ResponseEntity.noContent().build();
    }
}
