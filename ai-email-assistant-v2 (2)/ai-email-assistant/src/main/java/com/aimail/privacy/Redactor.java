package com.aimail.privacy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes secrets from text BEFORE it is sent to any language model: card numbers (Luhn-checked),
 * OTPs, CVVs, Aadhaar numbers, PAN, and "password is ..." strings. Email addresses are kept because
 * replies need them.
 */
public final class Redactor {
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]?){12,18}\\d\\b");
    private static final Pattern OTP = Pattern.compile(
            "(?i)\\b(otp|one[- ]time (?:password|code)|verification code|security code|passcode)\\b([^\\d\\n]{0,25})(\\d{4,8})\\b");
    private static final Pattern AADHAAR = Pattern.compile("\\b\\d{4}\\s\\d{4}\\s\\d{4}\\b");
    private static final Pattern PAN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern CVV = Pattern.compile("(?i)\\bcvv2?\\s*[:=-]?\\s*\\d{3,4}\\b");
    private static final Pattern SECRET = Pattern.compile("(?i)\\b(password|passcode|pin)\\s*(?:is|:|=)\\s*\\S+");

    private Redactor() {
    }

    public static String redact(String text) {
        if (text == null || text.isEmpty()) return text;
        String t = OTP.matcher(text).replaceAll("$1$2[otp]");
        t = CVV.matcher(t).replaceAll("cvv [cvv]");
        t = SECRET.matcher(t).replaceAll("$1 [secret]");
        t = redactCards(t);
        t = AADHAAR.matcher(t).replaceAll("[id-number]");
        t = PAN.matcher(t).replaceAll("[pan]");
        return t;
    }

    private static String redactCards(String text) {
        Matcher m = CARD.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String digits = m.group().replaceAll("[^0-9]", "");
            boolean card = digits.length() >= 13 && digits.length() <= 19 && luhn(digits);
            m.appendReplacement(out, Matcher.quoteReplacement(card ? "[card]" : m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    static boolean luhn(String digits) {
        int sum = 0;
        boolean alt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (alt) {
                d *= 2;
                if (d > 9) d -= 9;
            }
            sum += d;
            alt = !alt;
        }
        return sum % 10 == 0;
    }
}
