package com.aimail.eval;

import static org.junit.jupiter.api.Assertions.*;

import com.aimail.model.Category;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvalMetricsTest {
    @Test
    void computesAccuracyAndFalseTrashRate() {
        var expected = List.of(Category.IMPORTANT, Category.IMPORTANT, Category.PROMOTIONAL, Category.TRASH);
        var predicted = List.of(Category.IMPORTANT, Category.TRASH, Category.PROMOTIONAL, Category.TRASH);
        var r = EvalMetrics.compute(expected, predicted);
        assertEquals(4, r.total());
        assertEquals(3, r.correct());
        assertEquals(0.75, r.accuracy());
        assertEquals(0.333, r.falseTrashRate());   // 1 of 3 good mails was trashed
        assertEquals(1, r.unsafeTrashes());
        assertEquals(0.5, r.perClass().get("TRASH").precision());
        assertEquals(1.0, r.perClass().get("TRASH").recall());
        assertEquals(1, r.confusion().get("IMPORTANT").get("TRASH"));
    }

    @Test
    void perfectScore() {
        var l = List.of(Category.IMPORTANT, Category.DOUBTFUL);
        var r = EvalMetrics.compute(l, l);
        assertEquals(1.0, r.accuracy());
        assertEquals(0.0, r.falseTrashRate());
        assertEquals(0, r.unsafeTrashes());
    }
}
