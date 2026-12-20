package com.jarvis.assistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class OwnerAuthRulesTest {
    @Test public void normalizesPhoneWhitespaceWithoutChangingDigits() {
        assertEquals("+919876543210", OwnerAuthRules.normalizePhone("  +919876543210  "));
        assertEquals("", OwnerAuthRules.normalizePhone(null));
    }

    @Test public void acceptsOnlyE164PhoneSyntax() {
        assertTrue(OwnerAuthRules.isValidE164Phone("+919876543210"));
        assertTrue(OwnerAuthRules.isValidE164Phone("+12025550123"));
        assertFalse(OwnerAuthRules.isValidE164Phone("9876543210"));
        assertFalse(OwnerAuthRules.isValidE164Phone("+0123456789"));
        assertFalse(OwnerAuthRules.isValidE164Phone("+91 9876543210"));
        assertFalse(OwnerAuthRules.isValidE164Phone("+123"));
        assertFalse(OwnerAuthRules.isValidE164Phone(null));
    }

    @Test public void acceptsOnlySixDigitOtpForCurrentFlow() {
        assertTrue(OwnerAuthRules.isValidOtp("123456"));
        assertFalse(OwnerAuthRules.isValidOtp("12345"));
        assertFalse(OwnerAuthRules.isValidOtp("1234567"));
        assertFalse(OwnerAuthRules.isValidOtp("12a456"));
        assertFalse(OwnerAuthRules.isValidOtp(null));
    }

    @Test public void authenticationErrorIsGenericAndContainsNoProviderPayload() {
        String message = OwnerAuthRules.safeAuthenticationError();
        assertTrue(message.contains("Authentication could not be completed"));
        assertFalse(message.contains("token"));
        assertFalse(message.contains("cookie"));
        assertFalse(message.contains("secret"));
    }
}
