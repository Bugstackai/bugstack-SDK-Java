// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.time.Duration;
import java.util.Map;
import java.util.function.Function;

/**
 * How the SDK reports. Every setting has a default, and the API key, endpoint,
 * environment and release can come from the environment
 * ({@code BUGSTACK_API_KEY}, {@code BUGSTACK_ENDPOINT},
 * {@code BUGSTACK_ENVIRONMENT}, {@code BUGSTACK_RELEASE}).
 */
public final class BugstackOptions {
    public static final String DEFAULT_ENDPOINT = "https://dashboard.bugstack.ai/api/ingest/sdk";

    final String apiKey;
    final String endpoint;
    final String environment;
    final String release;
    final String framework;
    final String frameworkVersion;
    final boolean enabled;
    final boolean debug;
    final boolean captureUncaught;
    final Duration timeout;
    final int maxQueue;
    final Duration dedupWindow;
    final Function<BugstackEvent, BugstackEvent> beforeSend;
    final Transport transport;

    private BugstackOptions(Builder b) {
        this.apiKey = b.apiKey;
        this.endpoint = b.endpoint;
        this.environment = b.environment;
        this.release = b.release;
        this.framework = b.framework;
        this.frameworkVersion = b.frameworkVersion;
        this.enabled = b.enabled && b.apiKey != null && !b.apiKey.isEmpty();
        this.debug = b.debug;
        this.captureUncaught = b.captureUncaught;
        this.timeout = b.timeout;
        this.maxQueue = b.maxQueue;
        this.dedupWindow = b.dedupWindow;
        this.beforeSend = b.beforeSend;
        this.transport = b.transport;
    }

    public static Builder builder() {
        return new Builder(System.getenv());
    }

    static Builder builder(Map<String, String> env) {
        return new Builder(env);
    }

    public String apiKey() { return apiKey; }

    public String endpoint() { return endpoint; }

    public String environment() { return environment; }

    public String release() { return release; }

    /** False with no API key, so a missing key never breaks the application. */
    public boolean enabled() { return enabled; }

    public static final class Builder {
        private String apiKey;
        private String endpoint = DEFAULT_ENDPOINT;
        private String environment = "production";
        private String release;
        private String framework = "";
        private String frameworkVersion = "";
        private boolean enabled = true;
        private boolean debug = false;
        private boolean captureUncaught = true;
        private Duration timeout = Duration.ofSeconds(5);
        private int maxQueue = 100;
        private Duration dedupWindow = Duration.ofSeconds(60);
        private Function<BugstackEvent, BugstackEvent> beforeSend;
        private Transport transport;

        private Builder(Map<String, String> env) {
            apiKey = nonEmpty(env.get("BUGSTACK_API_KEY"));
            String e = nonEmpty(env.get("BUGSTACK_ENDPOINT"));
            if (e != null) endpoint = e;
            String envName = nonEmpty(env.get("BUGSTACK_ENVIRONMENT"));
            if (envName != null) environment = envName;
            release = nonEmpty(env.get("BUGSTACK_RELEASE"));
        }

        /** The project's API key from the Bugstack dashboard. Without one the SDK does nothing. */
        public Builder apiKey(String v) { apiKey = nonEmpty(v); return this; }

        public Builder endpoint(String v) { if (nonEmpty(v) != null) endpoint = v; return this; }

        public Builder environment(String v) { if (nonEmpty(v) != null) environment = v; return this; }

        /** The deployed version, e.g. a git SHA. */
        public Builder release(String v) { release = nonEmpty(v); return this; }

        /** Set by an integration (e.g. the Spring Boot starter); applications rarely need it. */
        public Builder framework(String name, String version) {
            framework = name == null ? "" : name;
            frameworkVersion = version == null ? "" : version;
            return this;
        }

        public Builder enabled(boolean v) { enabled = v; return this; }

        /** Log what the SDK sends and why it drops anything, to stderr. */
        public Builder debug(boolean v) { debug = v; return this; }

        /** Report exceptions that escape a thread (on by default). */
        public Builder captureUncaught(boolean v) { captureUncaught = v; return this; }

        public Builder timeout(Duration v) { if (v != null && !v.isNegative() && !v.isZero()) timeout = v; return this; }

        /** Events waiting to send; past this, new events are dropped rather than held. */
        public Builder maxQueue(int v) { if (v > 0) maxQueue = v; return this; }

        /** The same error (type and throwing frame) is sent once per window. */
        public Builder dedupWindow(Duration v) { if (v != null && !v.isNegative()) dedupWindow = v; return this; }

        /** Change an event before it is sent, or return null to drop it. */
        public Builder beforeSend(Function<BugstackEvent, BugstackEvent> v) { beforeSend = v; return this; }

        /** Replace the HTTP transport, for tests. */
        public Builder transport(Transport v) { transport = v; return this; }

        public BugstackOptions build() { return new BugstackOptions(this); }

        private static String nonEmpty(String v) {
            return v == null || v.trim().isEmpty() ? null : v.trim();
        }
    }
}
