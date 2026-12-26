package com.aimail.subs;

import static org.junit.jupiter.api.Assertions.*;

import com.aimail.model.Subscription.Period;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SubscriptionParserTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    @Test
    void parsesAmountsAndCurrencies() {
        var m = SubscriptionParser.parseAmount("Rs. 1,499.00");
        assertEquals(new BigDecimal("1499.00"), m.value());
        assertEquals("INR", m.currency());
        assertEquals("USD", SubscriptionParser.parseAmount("$9.99").currency());
        assertEquals("EUR", SubscriptionParser.parseAmount("€12").currency());
        assertNull(SubscriptionParser.parseAmount("no money here"));
    }

    @Test
    void parsesDates() {
        assertEquals(LocalDate.of(2026, 12, 5), SubscriptionParser.parseDate("5 Dec 2026", TODAY));
        assertEquals(LocalDate.of(2027, 1, 15), SubscriptionParser.parseDate("Jan 15, 2027", TODAY));
        assertEquals(LocalDate.of(2027, 1, 10), SubscriptionParser.parseDate("10 Jan", TODAY)); // next occurrence
        assertEquals(LocalDate.of(2026, 12, 30), SubscriptionParser.parseDate("30th December", TODAY));
        assertNull(SubscriptionParser.parseDate("soon", TODAY));
        assertNull(SubscriptionParser.parseDate("31 Feb 2027", TODAY));
    }

    @Test
    void periodAndMonthlyEquivalent() {
        assertEquals(Period.YEARLY, SubscriptionParser.detectPeriod("$119.88 per year"));
        assertEquals(Period.MONTHLY, SubscriptionParser.detectPeriod("renews monthly"));
        assertEquals(new BigDecimal("10.00"), SubscriptionParser.monthlyEquivalent(new BigDecimal("120"), Period.YEARLY));
        assertEquals(new BigDecimal("649.00"), SubscriptionParser.monthlyEquivalent(new BigDecimal("649"), Period.MONTHLY));
    }

    @Test
    void merchantKey() {
        assertEquals("netflix.com", SubscriptionParser.merchantKey("info@mailer.netflix.com"));
        assertEquals("hdfcbank.net", SubscriptionParser.merchantKey("alerts@hdfcbank.net"));
        assertEquals("tata.co.in", SubscriptionParser.merchantKey("x@mail.tata.co.in"));
    }
}
