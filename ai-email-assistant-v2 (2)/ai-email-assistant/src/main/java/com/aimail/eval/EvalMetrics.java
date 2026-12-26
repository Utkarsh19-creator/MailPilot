package com.aimail.eval;

import com.aimail.model.Category;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Accuracy numbers for the classifier. Pure code, no Spring. */
public final class EvalMetrics {

    public record ClassStats(double precision, double recall, double f1, int support) {
    }

    /**
     * falseTrashRate  = good mail (not TRASH) that was predicted TRASH / all good mail. The number that matters most.
     * unsafeTrashes   = IMPORTANT mail predicted TRASH (the worst possible mistake).
     */
    public record Report(int total, int correct, double accuracy, double falseTrashRate, int unsafeTrashes,
                         Map<String, ClassStats> perClass, Map<String, Map<String, Integer>> confusion) {
    }

    private EvalMetrics() {
    }

    public static Report compute(List<Category> expected, List<Category> predicted) {
        if (expected.size() != predicted.size()) throw new IllegalArgumentException("size mismatch");
        int n = expected.size(), correct = 0, good = 0, falseTrash = 0, unsafe = 0;

        Map<String, Map<String, Integer>> confusion = new LinkedHashMap<>();
        for (Category c : Category.values()) {
            Map<String, Integer> row = new LinkedHashMap<>();
            for (Category p : Category.values()) row.put(p.name(), 0);
            confusion.put(c.name(), row);
        }
        for (int i = 0; i < n; i++) {
            Category e = expected.get(i), p = predicted.get(i);
            confusion.get(e.name()).merge(p.name(), 1, Integer::sum);
            if (e == p) correct++;
            if (e != Category.TRASH) {
                good++;
                if (p == Category.TRASH) falseTrash++;
            }
            if (e == Category.IMPORTANT && p == Category.TRASH) unsafe++;
        }

        Map<String, ClassStats> per = new LinkedHashMap<>();
        for (Category c : Category.values()) {
            int tp = confusion.get(c.name()).get(c.name());
            int support = confusion.get(c.name()).values().stream().mapToInt(Integer::intValue).sum();
            int predictedAsC = 0;
            for (Category other : Category.values()) predictedAsC += confusion.get(other.name()).get(c.name());
            double precision = predictedAsC == 0 ? 0 : (double) tp / predictedAsC;
            double recall = support == 0 ? 0 : (double) tp / support;
            double f1 = precision + recall == 0 ? 0 : 2 * precision * recall / (precision + recall);
            per.put(c.name(), new ClassStats(round(precision), round(recall), round(f1), support));
        }
        return new Report(n, correct, n == 0 ? 0 : round((double) correct / n),
                good == 0 ? 0 : round((double) falseTrash / good), unsafe, per, confusion);
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
