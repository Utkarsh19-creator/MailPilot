package com.aimail.classify;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small helpers for "Name <user@host>" headers. */
public final class Addr {
    private static final Pattern ANGLE = Pattern.compile("<([^>]+)>");
    private static final Pattern NOREPLY =
            Pattern.compile("(?i)(no-?reply|do-?not-?reply|mailer-daemon|notifications?@|bounce)");

    private Addr() {
    }

    public static String email(String from) {
        if (from == null) return "";
        Matcher m = ANGLE.matcher(from);
        String e = m.find() ? m.group(1) : from;
        return e.trim().toLowerCase(Locale.ROOT);
    }

    public static String name(String from) {
        if (from == null) return "";
        int i = from.indexOf('<');
        String n = i > 0 ? from.substring(0, i) : from;
        return n.replace("\"", "").trim();
    }

    public static String domain(String from) {
        String e = email(from);
        int at = e.lastIndexOf('@');
        return at >= 0 ? e.substring(at + 1) : "";
    }

    public static boolean isNoReply(String from) {
        return NOREPLY.matcher(email(from)).find();
    }
}
