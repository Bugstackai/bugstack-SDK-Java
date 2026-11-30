// SPDX-License-Identifier: Apache-2.0
package ai.bugstack.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code bugstack.*} in application.properties / application.yml. Each falls
 * back to its environment variable ({@code BUGSTACK_API_KEY} and so on).
 */
@ConfigurationProperties(prefix = "bugstack")
public class BugstackProperties {
    /** The project's API key from the Bugstack dashboard. Without one nothing is sent. */
    private String apiKey;
    private String endpoint;
    private String environment;
    /** The deployed version, e.g. a git SHA. */
    private String release;
    private boolean enabled = true;
    private boolean debug = false;
    /** Report exceptions that escape a thread outside a request. */
    private boolean captureUncaught = true;

    public String getApiKey() { return apiKey; }

    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getEndpoint() { return endpoint; }

    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

    public String getEnvironment() { return environment; }

    public void setEnvironment(String environment) { this.environment = environment; }

    public String getRelease() { return release; }

    public void setRelease(String release) { this.release = release; }

    public boolean isEnabled() { return enabled; }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public boolean isDebug() { return debug; }

    public void setDebug(boolean debug) { this.debug = debug; }

    public boolean isCaptureUncaught() { return captureUncaught; }

    public void setCaptureUncaught(boolean captureUncaught) { this.captureUncaught = captureUncaught; }
}
