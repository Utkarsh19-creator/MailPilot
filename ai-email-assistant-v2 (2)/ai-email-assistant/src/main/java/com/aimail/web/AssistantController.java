package com.aimail.web;

import com.aimail.assistant.AssistantService;
import com.aimail.model.AccountEntity;
import com.aimail.model.EmailEntity;
import com.aimail.repo.EmailRepo;
import com.aimail.web.Dtos.AskRequest;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AssistantController {
    private final CurrentAccount current;
    private final AssistantService assistant;
    private final EmailRepo emails;

    public AssistantController(CurrentAccount current, AssistantService assistant, EmailRepo emails) {
        this.current = current;
        this.assistant = assistant;
        this.emails = emails;
    }

    @PostMapping("/ask")
    public AssistantService.Answer ask(HttpSession s, @RequestBody AskRequest req) {
        return assistant.ask(current.require(s), req.question());
    }

    @PostMapping("/emails/{id}/explain")
    public Map<String, String> explain(HttpSession s, @PathVariable Long id) {
        return Map.of("explanation", assistant.explain(find(s, id)));
    }

    @PostMapping("/emails/{id}/actions")
    public Map<String, Object> actions(HttpSession s, @PathVariable Long id) {
        JsonNode a = assistant.actions(find(s, id));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("available", a != null);
        out.put("actions", a);
        return out;
    }

    private EmailEntity find(HttpSession s, Long id) {
        AccountEntity acc = current.require(s);
        return emails.findByIdAndAccountId(id, acc.id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
