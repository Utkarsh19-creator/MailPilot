package com.aimail.web;

import com.aimail.ai.AiService;
import com.aimail.demo.DemoService;
import com.aimail.gmail.GmailService;
import com.aimail.model.AccountEntity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

/** Public config for the login screen, plus demo mode (fake mailbox, no Google account needed). */
@RestController
@RequestMapping("/api")
public class DemoController {
    private final DemoService demo;
    private final CurrentAccount current;
    private final GmailService gmail;
    private final AiService ai;
    private final boolean demoEnabled;
    private final boolean kafka;
    private final boolean redis;

    public DemoController(DemoService demo, CurrentAccount current, GmailService gmail, AiService ai,
                          @Value("${app.demo-enabled:false}") boolean demoEnabled,
                          @Value("${app.kafka.enabled:false}") boolean kafka,
                          @Value("${app.redis.enabled:false}") boolean redis) {
        this.demo = demo;
        this.current = current;
        this.gmail = gmail;
        this.ai = ai;
        this.demoEnabled = demoEnabled;
        this.kafka = kafka;
        this.redis = redis;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("demoEnabled", demoEnabled);
        m.put("googleConfigured", gmail.configured());
        m.put("ai", ai.mode());
        m.put("aiModel", ai.enabled() ? ai.modelName() : null);
        m.put("kafka", kafka);
        m.put("redis", redis);
        return m;
    }

    @PostMapping("/demo/start")
    public ResponseEntity<Void> start(HttpSession session, HttpServletRequest req) {
        if (!demoEnabled) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        AccountEntity acc = demo.start();
        req.changeSessionId();
        session.setAttribute("accountId", acc.id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/demo/simulate")
    public Map<String, String> simulate(HttpSession session, @RequestParam(defaultValue = "boss") String type) throws Exception {
        AccountEntity acc = current.require(session);
        if (!acc.demo()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only available in demo mode");
        return Map.of("subject", demo.simulate(acc, type));
    }
}
