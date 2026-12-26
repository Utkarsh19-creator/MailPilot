package com.aimail.privacy;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedactorTest {
    @Test
    void masksValidCardNumbers() {
        String out = Redactor.redact("Pay with 4111 1111 1111 1111 today");
        assertFalse(out.contains("4111"));
        assertTrue(out.contains("[card]"));
    }

    @Test
    void keepsNonCardNumbers() {
        String out = Redactor.redact("Order 4021234567890123 shipped");
        assertTrue(out.contains("4021234567890123"));
    }

    @Test
    void masksOtpCvvAadhaarPanAndPasswords() {
        assertFalse(Redactor.redact("Your OTP is 482913").contains("482913"));
        assertFalse(Redactor.redact("cvv: 123").contains("123"));
        assertFalse(Redactor.redact("Aadhaar 1234 5678 9012").contains("5678"));
        assertFalse(Redactor.redact("PAN ABCDE1234F").contains("ABCDE1234F"));
        assertFalse(Redactor.redact("password is hunter2").contains("hunter2"));
    }

    @Test
    void keepsEmailAddressesAndPlainText() {
        String t = "Reply to rahul@acme.com about the meeting on Tuesday";
        assertEquals(t, Redactor.redact(t));
    }

    @Test
    void luhn() {
        assertTrue(Redactor.luhn("4111111111111111"));
        assertFalse(Redactor.luhn("4111111111111112"));
    }
}
