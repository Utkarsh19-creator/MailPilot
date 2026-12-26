package com.aimail.subs;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class IcsTest {
    @Test
    void buildsAllDayEventWithTwoAlarms() {
        String ics = Ics.reminder("uid-1", "Cancel Netflix; or keep", LocalDate.of(2027, 1, 3), "line1\nline2",
                Instant.parse("2026-12-26T00:00:00Z"));
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"));
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270103\r\n"));
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270104\r\n"));
        assertTrue(ics.contains("SUMMARY:Cancel Netflix\\; or keep\r\n"));
        assertTrue(ics.contains("TRIGGER:-P3D"));
        assertTrue(ics.contains("TRIGGER:-P1D"));
        assertTrue(ics.contains("DESCRIPTION:line1\\nline2"));
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"));
    }
}
