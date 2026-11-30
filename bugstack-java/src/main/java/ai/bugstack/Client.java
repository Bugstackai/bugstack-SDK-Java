// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Builds events and sends them from one background thread. Never throws into
 * the application: every failure is dropped (and logged when debug is on).
 */
final class Client {
    static final int MAX_STACK = 128_000;
    static final int MAX_MESSAGE = 16_000;
    private static final int MAX_ATTEMPTS = 3;

    private final BugstackOptions options;
    private final Transport transport;
    private final BlockingQueue<String> queue;
    private final AtomicInteger pending = new AtomicInteger();
    private final Map<String, Long> lastSent = new ConcurrentHashMap<>();
    private final Thread worker;
    private volatile boolean closed;

    Client(BugstackOptions options) {
        this.options = options;
        this.transport = options.transport != null
                ? options.transport
                : new HttpTransport(options.endpoint, options.apiKey == null ? "" : options.apiKey, options.timeout);
        this.queue = new ArrayBlockingQueue<>(options.maxQueue);
        this.worker = new Thread(this::run, "bugstack-transport");
        this.worker.setDaemon(true);
        if (options.enabled) this.worker.start();
    }

    BugstackOptions options() { return options; }

    /** Queue one error. True when it was queued; false when disabled, dropped or deduplicated. */
    boolean capture(Throwable error, RequestInfo request) {
        if (!options.enabled || closed || error == null) return false;
        try {
            String type = error.getClass().getName();
            String key = dedupKey(error);
            long now = System.currentTimeMillis();
            Long previous = lastSent.get(key);
            if (previous != null && now - previous < options.dedupWindow.toMillis()) {
                debug("dropped a repeat of " + type + " inside the dedup window");
                return false;
            }
            // Many JDK exceptions carry no message (ConcurrentModificationException, a
            // bare NullPointerException); the class name then reads as the message,
            // the way Throwable.toString() does.
            String message = error.getMessage() == null || error.getMessage().isEmpty() ? type : error.getMessage();
            BugstackEvent event = new BugstackEvent(
                    type,
                    cap(message, MAX_MESSAGE),
                    cap(stackText(error), MAX_STACK),
                    request,
                    Instant.ofEpochMilli(now).toString());
            if (options.release != null) event.metadata().put("release", options.release);
            if (options.beforeSend != null) {
                event = options.beforeSend.apply(event);
                if (event == null) {
                    debug("beforeSend dropped " + type);
                    return false;
                }
            }
            String json = Json.write(payload(event, error));
            pending.incrementAndGet();
            if (!queue.offer(json)) {
                pending.decrementAndGet();
                debug("queue full (" + options.maxQueue + "); dropped " + type);
                return false;
            }
            lastSent.put(key, now);
            if (lastSent.size() > 1_000) lastSent.clear();
            return true;
        } catch (RuntimeException e) {
            debug("could not capture: " + e);
            return false;
        }
    }

    /** Wait until every queued event was sent or given up on, at most {@code timeoutMillis}. */
    boolean flush(long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (pending.get() > 0) {
            if (System.currentTimeMillis() >= deadline) return false;
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    void close(long timeoutMillis) {
        flush(timeoutMillis);
        closed = true;
        worker.interrupt();
    }

    Map<String, Object> payload(BugstackEvent event, Throwable error) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("message", event.message());
        err.put("name", event.exceptionType());
        err.put("errorType", event.exceptionType());
        err.put("stackTrace", event.stackTrace());
        // No `file` / `function`: ingest turns them into a single line-less
        // frame, which then stands in for the whole stack. The throwing frame
        // is often the JDK's own (ArrayList, ImmutableCollections), and the
        // stack text already names every application frame with its line.

        Map<String, Object> env = new LinkedHashMap<>();
        env.put("language", "java");
        env.put("languageVersion", System.getProperty("java.version", ""));
        env.put("framework", options.framework);
        env.put("frameworkVersion", options.frameworkVersion);
        env.put("os", System.getProperty("os.name", "") + " " + System.getProperty("os.version", ""));
        env.put("sdkVersion", Version.VALUE);
        env.put("environment", options.environment);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("apiKey", options.apiKey);
        body.put("error", err);
        body.put("environment", env);
        body.put("timestamp", event.timestamp());
        RequestInfo req = event.request();
        if (req != null) {
            Map<String, Object> r = new LinkedHashMap<>();
            if (req.route() != null) r.put("route", req.route());
            if (req.method() != null) r.put("method", req.method());
            if (req.statusCode() != null) r.put("statusCode", req.statusCode());
            body.put("request", r);
        }
        if (!event.metadata().isEmpty()) body.put("metadata", new LinkedHashMap<>(event.metadata()));
        return body;
    }

    private void run() {
        while (!closed) {
            String json;
            try {
                json = queue.take();
            } catch (InterruptedException e) {
                return;
            }
            try {
                send(json);
            } finally {
                pending.decrementAndGet();
            }
        }
    }

    private void send(String json) {
        long backoff = 500;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                int status = transport.send(json);
                if (status >= 200 && status < 300) {
                    debug("sent (" + status + ")");
                    return;
                }
                if (status != 429 && status < 500) {
                    // A 4xx is the server refusing this event (a bad key, a bad payload): retrying cannot help.
                    debug("refused (" + status + "); not retried");
                    return;
                }
                debug("attempt " + attempt + " answered " + status);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                debug("attempt " + attempt + " failed: " + e);
            }
            if (attempt < MAX_ATTEMPTS) {
                try {
                    Thread.sleep(backoff);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                backoff *= 2;
            }
        }
    }

    static String stackText(Throwable error) {
        StringWriter out = new StringWriter();
        try (PrintWriter w = new PrintWriter(out)) {
            error.printStackTrace(w);
        }
        return out.toString();
    }

    private static StackTraceElement firstFrame(Throwable error) {
        StackTraceElement[] frames = error.getStackTrace();
        return frames != null && frames.length > 0 ? frames[0] : null;
    }

    private static String dedupKey(Throwable error) {
        StackTraceElement top = firstFrame(error);
        return error.getClass().getName() + "|" + (top == null ? "" : top.toString());
    }

    private static String cap(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private void debug(String message) {
        if (options.debug) System.err.println("[bugstack] " + message);
    }
}
