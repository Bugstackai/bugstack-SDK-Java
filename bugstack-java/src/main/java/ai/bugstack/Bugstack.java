// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

/**
 * The SDK's entry point.
 *
 * <pre>{@code
 * Bugstack.init(BugstackOptions.builder().apiKey("bsk_...").build());
 * try {
 *     risky();
 * } catch (Exception e) {
 *     Bugstack.captureException(e);
 *     throw e;
 * }
 * }</pre>
 *
 * Exceptions that escape a thread are reported on their own once initialized.
 * Every method is safe to call before {@link #init} or without an API key: it
 * does nothing.
 */
public final class Bugstack {
    private static volatile Client client;
    private static volatile boolean uncaughtInstalled;

    private Bugstack() {}

    /** Start reporting. Calling it again replaces the earlier settings. */
    public static synchronized void init(BugstackOptions options) {
        Client previous = client;
        client = new Client(options);
        if (previous != null) previous.close(1_000);
        if (options.captureUncaught && options.enabled && !uncaughtInstalled) {
            installUncaughtHandler();
            uncaughtInstalled = true;
        }
    }

    /** Start reporting with an API key and every other setting at its default. */
    public static void init(String apiKey) {
        init(BugstackOptions.builder().apiKey(apiKey).build());
    }

    /** Report an error. True when it was queued to send. */
    public static boolean captureException(Throwable error) {
        return captureException(error, null);
    }

    /** Report an error that happened while handling a request. */
    public static boolean captureException(Throwable error, RequestInfo request) {
        Client c = client;
        return c != null && c.capture(error, request);
    }

    /** Wait up to {@code timeoutMillis} for queued errors to send. True when nothing is left. */
    public static boolean flush(long timeoutMillis) {
        Client c = client;
        return c == null || c.flush(timeoutMillis);
    }

    /** Send what is queued (up to two seconds) and stop. */
    public static synchronized void close() {
        Client c = client;
        client = null;
        if (c != null) c.close(2_000);
    }

    public static boolean isEnabled() {
        Client c = client;
        return c != null && c.options().enabled;
    }

    private static void installUncaughtHandler() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                Client c = client;
                if (c != null && c.options().captureUncaught && c.capture(error, null)) c.flush(2_000);
            } catch (Throwable ignored) {
                // Reporting must never change how the thread dies.
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            } else {
                // What the JVM prints when no handler is set. ThreadGroup's own
                // method would find this handler again and recurse.
                System.err.print("Exception in thread \"" + thread.getName() + "\" ");
                error.printStackTrace(System.err);
            }
        });
    }
}
