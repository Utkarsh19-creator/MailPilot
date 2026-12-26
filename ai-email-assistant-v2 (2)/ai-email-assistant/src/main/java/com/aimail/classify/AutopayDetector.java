package com.aimail.classify;

import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic autopay / subscription detector. Deliberately NOT left to the AI: these mails are
 * always forced into IMPORTANT so the user can cancel before money is deducted.
 */
@Component
public class AutopayDetector {

    public record Info(boolean detected, boolean upcoming, String amount, String date) {
        public static Info none() {
            return new Info(false, false, null, null);
        }
    }

    private static final Pattern KEYWORDS = Pattern.compile(
            "(?i)\\b(auto[- ]?pay|auto[- ]?debit|auto[- ]?renew\\w*|e-?mandate|upi mandate|standing instruction|"
                    + "recurring (payment|charge|billing)|subscription (renewal|will renew|renews|is renewing)|"
                    + "will be (charged|debited|billed)|upcoming (payment|charge|debit)|"
                    + "free trial (ends|will end|is ending)|trial (ends|ending)|renews on|next billing|billing date|"
                    + "payment (due|reminder)|membership (renewal|renews)|mandate (created|registered|executed))\\b");

    private static final Pattern UPCOMING = Pattern.compile(
            "(?i)\\b(will be|upcoming|will renew|renews|is renewing|trial (ends|ending)|scheduled|due|reminder|next billing)\\b");

    private static final Pattern AMOUNT = Pattern.compile(
            "(?i)(₹|rs\\.?|inr|\\$|usd|€|eur|£|gbp)\\s?\\d[\\d,]*(?:\\.\\d{1,2})?");

    private static final String MON = "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*";
    private static final Pattern DATE = Pattern.compile(
            "(?i)\\b(\\d{1,2}(?:st|nd|rd|th)?[ \\-/]" + MON + "[ \\-/,]*\\d{0,4}|" + MON + "\\.? \\d{1,2}(?:st|nd|rd|th)?(?:,? \\d{4})?)\\b");

    public Info detect(String subject, String body) {
        String text = (subject == null ? "" : subject) + "\n" + (body == null ? "" : body);
        if (text.length() > 6000) text = text.substring(0, 6000);

        if (!KEYWORDS.matcher(text).find()) return Info.none();

        Matcher a = AMOUNT.matcher(text);
        String amount = a.find() ? a.group().trim() : null;
        Matcher d = DATE.matcher(text);
        String date = d.find() ? d.group().trim().replaceAll("[ ,]+$", "") : null;
        boolean upcoming = UPCOMING.matcher(text).find();
        return new Info(true, upcoming, amount, date);
    }
}
