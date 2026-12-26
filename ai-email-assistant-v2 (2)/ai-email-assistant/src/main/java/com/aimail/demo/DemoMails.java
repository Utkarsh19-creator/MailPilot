package com.aimail.demo;

import com.aimail.gmail.RawMail;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Fake mailbox for demo mode. These go through the REAL pipeline (classifier, scam heuristics, autopay
 * detector, subscription tracker, draft generator) - only the Gmail calls are skipped.
 * Charge dates are relative to today so the subscription alerts always look fresh.
 */
final class DemoMails {
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private DemoMails() {
    }

    static List<RawMail> seed() {
        return List.of(
                mail("Rahul Mehta <rahul.mehta@acmecorp.com>", "Q4 report review - Tuesday 3pm",
                        "Hi, can we go through the Q4 report on Tuesday at 3pm in Conference Room B? "
                                + "Please send your comments on the draft deck by Monday evening. Thanks, Rahul", 2, List.of(), null, List.of()),
                mail("Netflix <info@mailer.netflix.com>", "Your plan renews on " + in(3),
                        "Hi, your Netflix Premium plan will renew on " + in(3)
                                + ". Rs. 649.00 will be charged to your card on file via autopay. Manage your plan in Account settings.",
                        5, List.of(), null, List.of()),
                mail("Spotify <no-reply@spotify.com>", "Your Premium annual subscription renews soon",
                        "Your annual subscription renews on " + in(9) + ". $119.88 per year will be charged automatically.",
                        9, List.of(), null, List.of()),
                mail("HDFC Bank Alerts <alerts@hdfcbank.net>", "Upcoming e-mandate debit: Cult.fit",
                        "Dear customer, an e-mandate of Rs. 1,499.00 towards Cult.fit will be debited from your account on "
                                + in(5) + ". To stop it, revoke the mandate in NetBanking.", 11, List.of(), null, List.of()),
                mail("PayPal Support <security@paypa1-verify.ru>", "Urgent action: your account has been suspended",
                        "We noticed unusual activity. Verify your account within 24 hours: http://192.168.4.4/paypal/login "
                                + "or https://bit.ly/pp-secure . Enter your password and card number to restore access.",
                        14, List.of(), null, List.of("http://192.168.4.4/paypal/login", "https://bit.ly/pp-secure")),
                mail("Prize Desk <winner@lucky-draws.top>", "You have won 5,00,000 - claim your prize",
                        "Congratulations! You have won the lottery. Claim your prize now by sending your bank details.",
                        20, List.of("SPAM"), null, List.of()),
                mail("Myntra <offers@myntra.com>", "End of season sale: up to 60% off",
                        "Flat 60% off plus extra cashback on bank cards. Limited time offer. Shop now.", 26,
                        List.of("CATEGORY_PROMOTIONS"), "<https://www.myntra.com/unsubscribe?id=123>", List.of()),
                mail("Medium Daily Digest <noreply@medium.com>", "Stories picked for you",
                        "Here are five stories we think you will enjoy this week. Unsubscribe any time.", 30, List.of(),
                        "<https://medium.com/unsubscribe/abc>", List.of()),
                mail("Priya Sharma <priya.sharma@gmail.com>", "Dinner on Saturday?",
                        "Hey! Are you free for dinner this Saturday around 8? Thinking of that new place near Indiranagar. Let me know!",
                        32, List.of(), null, List.of()),
                mail("Amazon.in <shipment-tracking@amazon.in>", "Your order has shipped",
                        "Your package will arrive tomorrow. Order #402-1234567-8901234.", 40, List.of(), null, List.of()),
                mail("Ananya Rao <ananya@techhire.in>", "Interview invite - Thursday 11 AM",
                        "Hi, we would like to invite you for a technical interview on Thursday at 11:00 AM IST on Google Meet. "
                                + "Please confirm your availability and send your updated resume.", 44, List.of(), null, List.of()),
                mail("Billing <billing@cloudhost.io>", "Invoice INV-2041 due " + in(10),
                        "Your invoice INV-2041 of Rs. 24,500.00 is due on " + in(10)
                                + ". Please pay to avoid service interruption.", 50, List.of(), null, List.of()),
                mail("SBI Alerts <alerts@sbi-kyc-help.com>", "Update your KYC within 24 hours",
                        "Dear customer, your account will be blocked. Update KYC now: https://bit.ly/kyc-update",
                        60, List.of(), null, List.of("https://bit.ly/kyc-update")));
    }

    /** One new incoming mail of the requested kind, for the live "simulate" buttons. */
    static RawMail simulate(String type) {
        return switch (type == null ? "" : type) {
            case "scam" -> mail("Netflix Support <support@netflix-secure-login.xyz>", "Your account is suspended - verify now",
                    "Unusual activity detected. Verify your account within 24 hours or it will be locked: https://tinyurl.com/nf-verify . "
                            + "Confirm your password and card number.", 0, List.of(), null, List.of("https://tinyurl.com/nf-verify"));
            case "autopay" -> mail("Disney+ Hotstar <billing@mail.hotstar.com>", "Your subscription renews on " + in(2),
                    "Your Super plan will renew on " + in(2) + ". Rs. 899.00 will be charged to your card via autopay.",
                    0, List.of(), null, List.of());
            case "promo" -> mail("Zomato <promo@zomato.com>", "Flat 50% off on your next 3 orders",
                    "Use code FEAST50. Limited time offer.", 0, List.of("CATEGORY_PROMOTIONS"),
                    "<https://zomato.com/unsubscribe?x=1>", List.of());
            case "spam" -> mail("Cash Rewards <promo@win-now.top>", "Congratulations - you have won a free iPhone",
                    "You have won! Claim your prize today. Send your bank details to receive the lottery payment.",
                    0, List.of("SPAM"), null, List.of());
            default -> mail("Rahul Mehta <rahul.mehta@acmecorp.com>", "Quick call tomorrow 10am?",
                    "Hi, can we do a quick call tomorrow at 10am to finalise the client proposal? Please confirm.",
                    0, List.of(), null, List.of());
        };
    }

    private static String in(int days) {
        return LocalDate.now().plusDays(days).format(D);
    }

    private static RawMail mail(String from, String subject, String body, int hoursAgo, List<String> labels,
                                String listUnsubscribe, List<String> links) {
        String id = "demo-" + UUID.randomUUID();
        return new RawMail(id, "thread-" + id, from, subject, body.length() > 100 ? body.substring(0, 100) : body, body,
                Instant.now().minus(hoursAgo, ChronoUnit.HOURS), listUnsubscribe, "<" + id + "@demo.local>", labels, links);
    }
}
