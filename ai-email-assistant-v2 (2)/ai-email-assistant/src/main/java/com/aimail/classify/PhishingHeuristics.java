package com.aimail.classify;

import com.aimail.gmail.RawMail;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Cheap, explainable scam signals. Two or more flags pushes a mail to DOUBTFUL. */
@Component
public class PhishingHeuristics {

    private static final Pattern URGENCY = Pattern.compile(
            "(?i)(verify your (account|identity)|account (has been )?(suspended|locked|limited|blocked)|"
                    + "urgent action|act now|within 24 hours|unusual (sign-in|activity)|final notice)");
    private static final Pattern CREDENTIALS = Pattern.compile(
            "(?i)(enter|confirm|update|share) your (password|otp|pin|card number|cvv|net ?banking)");
    private static final Pattern IP_HOST = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Set<String> SHORTENERS =
            Set.of("bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy", "shorturl.at");
    private static final List<String> BRANDS = List.of(
            "paypal", "google", "amazon", "microsoft", "apple", "netflix", "hdfc", "sbi", "icici", "axis", "paytm");

    public List<String> check(RawMail m) {
        List<String> flags = new ArrayList<>();
        String text = m.subject() + "\n" + m.body();

        if (URGENCY.matcher(text).find()) flags.add("Urgent or threatening language");
        if (CREDENTIALS.matcher(text).find()) flags.add("Asks for passwords, OTP or card details");

        boolean ip = false, shortened = false;
        for (String link : m.links()) {
            try {
                String host = URI.create(link).getHost();
                if (host == null) continue;
                host = host.toLowerCase(Locale.ROOT);
                if (IP_HOST.matcher(host).matches()) ip = true;
                if (SHORTENERS.contains(host)) shortened = true;
            } catch (IllegalArgumentException ignored) {
                // malformed link - ignore
            }
        }
        if (ip) flags.add("Link points to a raw IP address");
        if (shortened) flags.add("Contains a shortened link");

        String name = Addr.name(m.from()).toLowerCase(Locale.ROOT);
        String domain = Addr.domain(m.from());
        for (String brand : BRANDS) {
            if (name.contains(brand) && !domain.contains(brand)) {
                flags.add("Sender name claims '" + brand + "' but the address is " + domain);
                break;
            }
        }
        return flags;
    }
}
