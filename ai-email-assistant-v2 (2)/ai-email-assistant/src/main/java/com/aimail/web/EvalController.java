package com.aimail.web;

import com.aimail.eval.EvalService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Accuracy dashboard data: how well does the classifier do on a labelled test set? */
@RestController
@RequestMapping("/api/eval")
public class EvalController {
    private final CurrentAccount current;
    private final EvalService eval;

    public EvalController(CurrentAccount current, EvalService eval) {
        this.current = current;
        this.eval = eval;
    }

    @GetMapping
    public ResponseEntity<String> last(HttpSession s) {
        current.require(s);
        return json(eval.last().orElse("null"));
    }

    @PostMapping("/run")
    public ResponseEntity<String> run(HttpSession s) throws Exception {
        current.require(s);
        return json(eval.run());
    }

    private static ResponseEntity<String> json(String body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
