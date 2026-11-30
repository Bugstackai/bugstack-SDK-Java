// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** POSTs a payload to the ingest endpoint with the project's API key. */
final class HttpTransport implements Transport {
    private final HttpClient http;
    private final URI endpoint;
    private final String apiKey;
    private final Duration timeout;

    HttpTransport(String endpoint, String apiKey, Duration timeout) {
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
        this.endpoint = URI.create(endpoint);
        this.apiKey = apiKey;
        this.timeout = timeout;
    }

    @Override
    public int send(String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("X-BugStack-API-Key", apiKey)
                .header("X-BugStack-SDK-Version", Version.VALUE)
                .header("User-Agent", "bugstack-java/" + Version.VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
