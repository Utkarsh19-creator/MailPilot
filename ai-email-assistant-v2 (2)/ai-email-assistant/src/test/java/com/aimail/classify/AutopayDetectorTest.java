package com.aimail.classify;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AutopayDetectorTest {
    private final AutopayDetector d = new AutopayDetector();

    @Test
    void detectsRenewalWithAmountAndDate() {
        var i = d.detect("Your Netflix subscription renews on 5 Dec 2026", "Rs. 649.00 will be charged to your card via autopay.");
        assertTrue(i.detected());
        assertTrue(i.upcoming());
        assertEquals("Rs. 649.00", i.amount());
        assertEquals("5 Dec 2026", i.date());
    }

    @Test
    void detectsTrialEnding() {
        assertTrue(d.detect("Free trial ends soon", "Your free trial ends on March 3. $9.99 will be billed.").detected());
    }

    @Test
    void ignoresNormalMail() {
        assertFalse(d.detect("Lunch tomorrow?", "Are you free at 1pm?").detected());
    }
}
