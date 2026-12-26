package com.aimail.subs;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Minimal iCalendar writer: an all-day event on the charge date with alerts 3 days and 1 day before. */
public final class Ics {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private Ics() {
    }

    public static String reminder(String uid, String title, LocalDate chargeDate, String description, Instant now) {
        StringBuilder b = new StringBuilder();
        line(b, "BEGIN:VCALENDAR");
        line(b, "VERSION:2.0");
        line(b, "PRODID:-//MailPilot//Subscription Guard//EN");
        line(b, "CALSCALE:GREGORIAN");
        line(b, "METHOD:PUBLISH");
        line(b, "BEGIN:VEVENT");
        line(b, "UID:" + escape(uid));
        line(b, "DTSTAMP:" + STAMP.format(now));
        line(b, "DTSTART;VALUE=DATE:" + DateTimeFormatter.BASIC_ISO_DATE.format(chargeDate));
        line(b, "DTEND;VALUE=DATE:" + DateTimeFormatter.BASIC_ISO_DATE.format(chargeDate.plusDays(1)));
        line(b, "SUMMARY:" + escape(title));
        line(b, "DESCRIPTION:" + escape(description));
        alarm(b, "-P3D", "Charge in 3 days: " + title);
        alarm(b, "-P1D", "Charge tomorrow: " + title);
        line(b, "END:VEVENT");
        line(b, "END:VCALENDAR");
        return b.toString();
    }

    private static void alarm(StringBuilder b, String trigger, String text) {
        line(b, "BEGIN:VALARM");
        line(b, "ACTION:DISPLAY");
        line(b, "DESCRIPTION:" + escape(text));
        line(b, "TRIGGER:" + trigger);
        line(b, "END:VALARM");
    }

    private static void line(StringBuilder b, String s) {
        b.append(s).append("\r\n");
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r", "").replace("\n", "\\n");
    }
}
