package ai.bugstack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class BugstackTest {
    @AfterEach
    void stop() {
        Bugstack.close();
    }

    @Test
    void isSafeBeforeInit() {
        assertFalse(Bugstack.captureException(new RuntimeException("early")));
        assertTrue(Bugstack.flush(10));
        assertFalse(Bugstack.isEnabled());
    }

    @Test
    void postsToTheEndpointWithTheKeyHeader() throws Exception {
        List<Map<String, String>> got = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/ingest/sdk", ex -> {
            try (InputStream in = ex.getRequestBody()) {
                got.add(Map.of(
                        "key", String.valueOf(ex.getRequestHeaders().getFirst("X-BugStack-API-Key")),
                        "type", String.valueOf(ex.getRequestHeaders().getFirst("Content-Type")),
                        "body", new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            }
            ex.sendResponseHeaders(202, -1);
            ex.close();
        });
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/ingest/sdk";
            Bugstack.init(BugstackOptions.builder(Collections.emptyMap())
                    .apiKey("bsk_live_test")
                    .endpoint(endpoint)
                    .captureUncaught(false)
                    .build());
            assertTrue(Bugstack.isEnabled());
            assertTrue(Bugstack.captureException(new IllegalArgumentException("bad quantity"), RequestInfo.of("/api/v1/imports", "POST")));
            assertTrue(Bugstack.flush(5_000));
            assertEquals(1, got.size());
            assertEquals("bsk_live_test", got.get(0).get("key"));
            assertEquals("application/json", got.get(0).get("type"));
            assertTrue(got.get(0).get("body").contains("\"message\":\"bad quantity\""));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsAnExceptionThatEscapesAThreadAndKeepsThePreviousHandler() throws Exception {
        List<String> sent = new CopyOnWriteArrayList<>();
        List<String> previousSaw = new CopyOnWriteArrayList<>();
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> previousSaw.add(e.getMessage()));
        try {
            Bugstack.init(BugstackOptions.builder(Collections.emptyMap())
                    .apiKey("bsk_test")
                    .transport(json -> {
                        sent.add(json);
                        return 202;
                    })
                    .build());
            Thread t = new Thread(() -> {
                throw new IllegalStateException("worker died");
            });
            t.start();
            t.join(5_000);
            assertTrue(Bugstack.flush(5_000));
            assertEquals(1, sent.size());
            assertTrue(sent.get(0).contains("worker died"));
            assertEquals(List.of("worker died"), previousSaw);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before);
        }
    }
}
