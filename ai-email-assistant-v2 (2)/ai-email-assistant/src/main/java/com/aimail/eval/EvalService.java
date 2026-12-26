package com.aimail.eval;

import com.aimail.ai.AiService;
import com.aimail.classify.ClassifierService;
import com.aimail.gmail.RawMail;
import com.aimail.infra.KeyValueStore;
import com.aimail.model.Category;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Measures the classifier on a hand-labelled set of emails (resources/eval/labelled-emails.json) and stores
 * the report. Run it with the offline rules and again with the AI to show the difference.
 */
@Service
public class EvalService {
    private static final String KEY = "eval:last";

    public record Sample(String from, String subject, String body, Category expected,
                         boolean spam, boolean unsub, boolean promoTab) {
    }

    private final ClassifierService classifier;
    private final AiService ai;
    private final KeyValueStore kv;
    private final ObjectMapper om;

    public EvalService(ClassifierService classifier, AiService ai, KeyValueStore kv, ObjectMapper om) {
        this.classifier = classifier;
        this.ai = ai;
        this.kv = kv;
        this.om = om;
    }

    public Optional<String> last() {
        return kv.get(KEY);
    }

    public String run() throws IOException, InterruptedException, ExecutionException {
        List<Sample> samples = load();
        List<ClassifierService.Result> results = new ArrayList<>();
        try (ExecutorService ex = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ClassifierService.Result>> futures = new ArrayList<>();
            for (int i = 0; i < samples.size(); i++) {
                Sample s = samples.get(i);
                RawMail m = toMail(s, i);
                futures.add(ex.submit(() -> classifier.evaluate(m)));
            }
            for (Future<ClassifierService.Result> f : futures) results.add(f.get());
        }

        List<Category> expected = samples.stream().map(Sample::expected).toList();
        List<Category> predicted = results.stream().map(ClassifierService.Result::category).toList();
        EvalMetrics.Report report = EvalMetrics.compute(expected, predicted);

        List<Map<String, String>> misses = new ArrayList<>();
        for (int i = 0; i < samples.size() && misses.size() < 10; i++) {
            if (expected.get(i) != predicted.get(i)) {
                misses.add(Map.of("subject", samples.get(i).subject(), "expected", expected.get(i).name(),
                        "predicted", predicted.get(i).name(), "reason", String.valueOf(results.get(i).reason())));
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", ai.mode());
        out.put("model", ai.enabled() ? ai.modelName() : "offline rules");
        out.put("ranAt", Instant.now().toString());
        out.put("report", report);
        out.put("misses", misses);
        String json = om.writeValueAsString(out);
        kv.put(KEY, json, Duration.ofDays(30));
        return json;
    }

    private List<Sample> load() throws IOException {
        try (InputStream in = new ClassPathResource("eval/labelled-emails.json").getInputStream()) {
            return om.readValue(in, new TypeReference<List<Sample>>() {
            });
        }
    }

    private static RawMail toMail(Sample s, int i) {
        List<String> labels = s.spam() ? List.of("SPAM") : s.promoTab() ? List.of("CATEGORY_PROMOTIONS") : List.of();
        List<String> links = new ArrayList<>();
        for (String w : (s.body() == null ? "" : s.body()).split("\\s+")) {
            if (w.startsWith("http://") || w.startsWith("https://")) links.add(w.replaceAll("[.,)]+$", ""));
        }
        String body = s.body() == null ? "" : s.body();
        return new RawMail("eval-" + i, "t" + i, s.from(), s.subject(), body.length() > 100 ? body.substring(0, 100) : body,
                body, Instant.now(), s.unsub() ? "<https://example.com/unsubscribe>" : null, null, labels, links);
    }
}
