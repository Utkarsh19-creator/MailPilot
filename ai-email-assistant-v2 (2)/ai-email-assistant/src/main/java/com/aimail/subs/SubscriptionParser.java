package com.aimail.subs;

import com.aimail.model.Subscription.Period;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure text -> value helpers for the subscription tracker (no Spring, easy to unit test). */
public final class SubscriptionParser {

    public record Money(BigDecimal value, String currency) {
    }

    private static final Pattern NUMBER = Pattern.compile("(\\d[\\d,]*(?:\\.\\d{1,2})?)");
    private static final Pattern DMY = Pattern.compile(
            "(?i)(\\d{1,2})(?:st|nd|rd|th)?[ \\-/,]+([a-z]{3,9})\\.?(?:[ \\-/,]+(\\d{2,4}))?");
    private static final Pattern MDY = Pattern.compile(
            "(?i)([a-z]{3,9})\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?");
    private static final Pattern YEARLY = Pattern.compile(
            "(?i)\\b(annual|annually|yearly|per year|/\\s?year|every year|12[- ]month)\\b");
    private static final Pattern WEEKLY = Pattern.compile("(?i)\\b(weekly|per week|/\\s?week)\\b");
    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("jan", 1), Map.entry("feb", 2), Map.entry("mar", 3), Map.entry("apr", 4),
            Map.entry("may", 5), Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("aug", 8),
            Map.entry("sep", 9), Map.entry("oct", 10), Map.entry("nov", 11), Map.entry("dec", 12));
    private static final Set<String> SECOND_LEVEL = Set.of("co", "com", "org", "net", "ac", "gov");

    private SubscriptionParser() {
    }

    public static Money parseAmount(String s) {
        if (s == null || s.isBlank()) return null;
        Matcher m = NUMBER.matcher(s);
        if (!m.find()) return null;
        BigDecimal value = new BigDecimal(m.group(1).replace(",", ""));
        String l = s.toLowerCase(Locale.ROOT);
        String cur;
        if (l.contains("₹") || l.startsWith("rs") || l.contains("inr")) cur = "INR";
        else if (l.contains("€") || l.contains("eur")) cur = "EUR";
        else if (l.contains("£") || l.contains("gbp")) cur = "GBP";
        else cur = "USD";
        return new Money(value, cur);
    }

    /** Parses "5 Dec 2026", "Jan 15, 2027", "10 Jan". A missing year means the next occurrence. */
    public static LocalDate parseDate(String s, LocalDate today) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        try {
            if (Character.isDigit(t.charAt(0))) {
                Matcher m = DMY.matcher(t);
                if (m.find()) {
                    Integer month = month(m.group(2));
                    if (month != null) return build(Integer.parseInt(m.group(1)), month, m.group(3), today);
                }
            }
            Matcher m = MDY.matcher(t);
            if (m.find()) {
                Integer month = month(m.group(1));
                if (month != null) return build(Integer.parseInt(m.group(2)), month, m.group(3), today);
            }
        } catch (DateTimeException | NumberFormatException ignored) {
            // fall through
        }
        return null;
    }

    public static Period detectPeriod(String text) {
        if (text == null) return Period.MONTHLY;
        if (YEARLY.matcher(text).find()) return Period.YEARLY;
        if (WEEKLY.matcher(text).find()) return Period.WEEKLY;
        return Period.MONTHLY;
    }

    public static BigDecimal monthlyEquivalent(BigDecimal amount, Period p) {
        if (amount == null) return BigDecimal.ZERO;
        return switch (p) {
            case YEARLY -> amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            case WEEKLY -> amount.multiply(BigDecimal.valueOf(52)).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            case MONTHLY -> amount.setScale(2, RoundingMode.HALF_UP);
        };
    }

    /** "alerts@mailer.netflix.com" -> "netflix.com". */
    public static String merchantKey(String senderEmail) {
        if (senderEmail == null) return "";
        int at = senderEmail.lastIndexOf('@');
        if (at < 0) return senderEmail.toLowerCase(Locale.ROOT);
        String[] parts = senderEmail.substring(at + 1).toLowerCase(Locale.ROOT).split("\\.");
        int n = parts.length;
        if (n <= 2) return String.join(".", parts);
        boolean cc = parts[n - 1].length() == 2 && SECOND_LEVEL.contains(parts[n - 2]);
        int keep = cc ? 3 : 2;
        return String.join(".", java.util.Arrays.copyOfRange(parts, n - keep, n));
    }

    private static Integer month(String word) {
        String w = word.toLowerCase(Locale.ROOT);
        return w.length() < 3 ? null : MONTHS.get(w.substring(0, 3));
    }

    private static LocalDate build(int day, int month, String yearText, LocalDate today) {
        if (yearText != null) {
            int y = Integer.parseInt(yearText);
            if (y < 100) y += 2000;
            return LocalDate.of(y, month, day);
        }
        LocalDate c = LocalDate.of(today.getYear(), month, day);
        return c.isBefore(today.minusDays(30)) ? c.plusYears(1) : c;
    }
}
