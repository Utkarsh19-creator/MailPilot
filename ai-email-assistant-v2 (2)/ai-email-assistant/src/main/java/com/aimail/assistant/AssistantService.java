package com.aimail.assistant;

import com.aimail.ai.AiService;
import com.aimail.model.AccountEntity;
import com.aimail.model.EmailEntity;
import com.aimail.repo.EmailRepo;
import com.aimail.web.Dtos.EmailDto;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** The "ask your inbox", "explain this risk" and "extract actions" features. */
@Service
public class AssistantService {
    private static final Set<String> STOP = Set.of("the", "and", "what", "when", "where", "which", "who", "did", "does",
            "was", "were", "last", "week", "month", "from", "about", "have", "has", "for", "with", "that", "this",
            "email", "emails", "mail", "mails", "send", "sent", "tell", "show", "any", "all", "are", "you", "me", "my");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault());

    public record Answer(String answer, List<EmailDto> sources, boolean aiUsed) {
    }

    private final EmailRepo emails;
    private final AiService ai;

    public AssistantService(EmailRepo emails, AiService ai) {
        this.emails = emails;
        this.ai = ai;
    }

    /** Keyword retrieval over your own mail, then the model answers from those emails only. */
    public Answer ask(AccountEntity acc, String question) {
        if (question == null || question.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ask a question first");
        }
        List<String> terms = Arrays.stream(question.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(t -> t.length() > 2 && !STOP.contains(t)).distinct().limit(6).toList();

        Map<Long, EmailEntity> byId = new HashMap<>();
        Map<Long, Integer> score = new HashMap<>();
        for (String t : terms) {
            for (EmailEntity e : emails.searchAll(acc.id, "%" + t + "%", PageRequest.of(0, 15)).getContent()) {
                byId.put(e.id, e);
                score.merge(e.id, 1, Integer::sum);
            }
        }
        List<EmailEntity> top = byId.values().stream()
                .sorted(Comparator.comparingInt((EmailEntity e) -> score.get(e.id)).reversed()
                        .thenComparing(e -> e.receivedAt, Comparator.reverseOrder()))
                .limit(10).toList();
        List<EmailDto> sources = top.stream().map(EmailDto::of).toList();

        if (top.isEmpty()) return new Answer("I couldn't find any emails matching that.", sources, false);
        if (!ai.enabled()) {
            return new Answer("The AI model isn't configured, so here are the emails that match your question.", sources, false);
        }
        StringBuilder ctx = new StringBuilder();
        for (EmailEntity e : top) {
            ctx.append("- ").append(DAY.format(e.receivedAt)).append(" | ").append(e.sender).append(" | ")
                    .append(e.subject).append(" | ").append(e.summary).append('\n');
        }
        String answer = ai.answer(question, ctx.toString());
        if (answer == null) return new Answer("The AI model didn't respond; here are the matching emails.", sources, false);
        return new Answer(answer, sources, true);
    }

    public String explain(EmailEntity e) {
        List<String> flags = e.flags == null || e.flags.isBlank() ? List.of() : Arrays.asList(e.flags.split("\\|"));
        return ai.explainRisk(e, flags);
    }

    /** Null when no model is available. */
    public JsonNode actions(EmailEntity e) {
        return ai.extractActions(e);
    }
}
