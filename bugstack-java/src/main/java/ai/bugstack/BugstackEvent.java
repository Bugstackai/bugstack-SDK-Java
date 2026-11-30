// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One error as it will be sent. A {@code beforeSend} hook receives it and may
 * change the message or metadata, or return null to drop it.
 */
public final class BugstackEvent {
    private final String exceptionType;
    private String message;
    private final String stackTrace;
    private final RequestInfo request;
    private final String timestamp;
    private final Map<String, Object> metadata = new LinkedHashMap<>();

    BugstackEvent(String exceptionType, String message, String stackTrace, RequestInfo request, String timestamp) {
        this.exceptionType = exceptionType;
        this.message = message;
        this.stackTrace = stackTrace;
        this.request = request;
        this.timestamp = timestamp;
    }

    /** The exception's class name, e.g. {@code java.lang.NullPointerException}. */
    public String exceptionType() { return exceptionType; }

    public String message() { return message; }

    public void setMessage(String message) { this.message = message == null ? "" : message; }

    /** The stack trace as the JVM prints it, causes included. */
    public String stackTrace() { return stackTrace; }

    /** The request it happened in, or null. */
    public RequestInfo request() { return request; }

    public String timestamp() { return timestamp; }

    /** Extra key/value pairs sent with the event. */
    public Map<String, Object> metadata() { return metadata; }
}
