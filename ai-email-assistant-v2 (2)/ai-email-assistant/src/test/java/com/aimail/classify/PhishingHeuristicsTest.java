package com.aimail.classify;

import static org.junit.jupiter.api.Assertions.*;

import com.aimail.gmail.RawMail;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhishingHeuristicsTest {
    private final PhishingHeuristics p = new PhishingHeuristics();

    private static RawMail mail(String from, String subject, String body, List<String> links) {
        return new RawMail("1", "t", from, subject, "", body, Instant.now(), null, null, List.of(), links);
    }

    @Test
    void flagsObviousPhishing() {
        var flags = p.check(mail("PayPal Support <x@evil-mail.ru>", "Urgent action: account suspended",
                "Verify your account now. Confirm your password.", List.of("http://192.168.4.4/login", "https://bit.ly/abc")));
        assertTrue(flags.size() >= 4, flags.toString());
    }

    @Test
    void cleanMailHasNoFlags() {
        assertTrue(p.check(mail("Priya <priya@gmail.com>", "Notes", "see you soon", List.of("https://docs.google.com/x"))).isEmpty());
    }

    @Test
    void addressHelpers() {
        assertEquals("priya@gmail.com", Addr.email("Priya <Priya@Gmail.com>"));
        assertTrue(Addr.isNoReply("Bank <no-reply@bank.com>"));
    }
}
