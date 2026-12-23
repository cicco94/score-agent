package com.nextnstream.score_agent.logging;

import java.util.regex.Pattern;

/** Removes credentials from values that are about to be logged. */
final class LogSanitizer {

    private static final Pattern SECRET_PARAMETER = Pattern.compile(
            "([^=&?#]*(?:token|key|secret|password|pwd|auth|code|signature)[^=&?#]*)=[^&#]*",
            Pattern.CASE_INSENSITIVE);

    private LogSanitizer() {
    }

    /** Masks the value of query parameters whose name suggests a credential; {@code null} stays {@code null}. */
    static String maskQuery(final String urlOrQuery) {
        return urlOrQuery == null ? null : SECRET_PARAMETER.matcher(urlOrQuery).replaceAll("$1=***");
    }
}
