package com.agy.util;

import java.util.regex.Pattern;

/**
 * Redacts common API keys, OAuth tokens, and secret headers from diagnostic logs
 * and splash screen log tails before writing or displaying them.
 */
public final class SecretRedactor {

    private static final Pattern BEARER_PATTERN = Pattern.compile(
            "(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]{8,}");

    private static final Pattern HEADER_KEY_PATTERN = Pattern.compile(
            "(?i)((?:x-goog-api-key|x-api-key|authorization)\\s*[:=]\\s*['\"]?)([^\\s'\",;}]{8,})");

    private static final Pattern QUERY_KEY_PATTERN = Pattern.compile(
            "(?i)([?&](?:api_key|key|access_token|token)=)([^&\\s'\"#]{8,})");

    private static final Pattern TOKEN_PREFIX_PATTERN = Pattern.compile(
            "(?:\\bsk-[A-Za-z0-9_-]{12,}"
                    + "|\\bAIza[0-9A-Za-z_-]{20,}"
                    + "|\\bnvapi-[A-Za-z0-9_-]{12,}"
                    + "|\\bgsk_[A-Za-z0-9_-]{12,}"
                    + "|\\bya29\\.[0-9A-Za-z_.-]{16,}"
                    + "|\\b1//[0-9A-Za-z_-]{16,}"
                    + "|\\bhf_[A-Za-z0-9]{16,}"
                    + "|\\bxai-[A-Za-z0-9_-]{16,}"
                    + "|\\bcsk-[A-Za-z0-9_-]{16,}"
                    + "|\\bfw_[A-Za-z0-9_-]{16,}"
                    + "|\\bgh[po]_[A-Za-z0-9]{20,})");

    private SecretRedactor() {
    }

    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String s = BEARER_PATTERN.matcher(text).replaceAll("$1[REDACTED]");
        s = HEADER_KEY_PATTERN.matcher(s).replaceAll("$1[REDACTED]");
        s = QUERY_KEY_PATTERN.matcher(s).replaceAll("$1[REDACTED]");
        return TOKEN_PREFIX_PATTERN.matcher(s).replaceAll("[REDACTED]");
    }
}
