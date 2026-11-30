// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.io.IOException;

/**
 * Sends one JSON payload and answers the HTTP status. The SDK's own is
 * {@link HttpTransport}; a test can pass its own through
 * {@link BugstackOptions.Builder#transport(Transport)}.
 */
public interface Transport {
    int send(String json) throws IOException, InterruptedException;
}
