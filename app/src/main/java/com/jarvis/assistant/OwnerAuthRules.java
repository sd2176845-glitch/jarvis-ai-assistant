package com.jarvis.assistant;

/** Pure input and error-display rules for M01 owner authentication. */
public final class OwnerAuthRules {
    private OwnerAuthRules() { }

    public static String normalizePhone(String value) {
        return value == null ? "" : value.trim();
    }

    /** Accepts international E.164 syntax only; country-specific provider rules still apply. */
    public static boolean isValidE164Phone(String value) {
        return value != null && value.matches("^\\\\+[1-9][0-9]{7,14}$");
    }

    /** Appwrite phone-token verification UI currently expects a six-digit code. */
    public static boolean isValidOtp(String value) {
        return value != null && value.matches("^[0-9]{6}$");
    }

    /**
     * Provider exception messages are intentionally not shown: they can contain
     * implementation details or echoed request data. Keep UI errors generic.
     */
    public static String safeAuthenticationError() {
        return "Authentication could not be completed. Check your connection and Appwrite sign-in setup, then try again.";
    }
}
