package ai.bugstack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ClientTest {
    static final class Recording implements Transport {
        final List<String> sent = new CopyOnWriteArrayList<>();
        final AtomicInteger calls = new AtomicInteger();
        volatile int[] statuses = {202};

        @Override
        public int send(String json) {
            int n = calls.getAndIncrement();
            sent.add(json);
            return statuses[Math.min(n, statuses.length - 1)];
        }
    }

    private static BugstackOptions.Builder options(Transport t) {
        return BugstackOptions.builder(Collections.emptyMap()).apiKey("bsk_test").transport(t);
    }

    private static Throwable thrown() {
        try {
            Object o = null;
            o.toString();
        } catch (NullPointerException e) {
            return e;
        }
        throw new AssertionError("unreachable");
    }

    @Test
    void sendsTheErrorInTheIngestShape() {
        Recording t = new Recording();
        Client c = new Client(options(t).environment("staging").release("abc123").build());
        assertTrue(c.capture(thrown(), new RequestInfo("/api/orders/{id}", "GET", 500)));
        assertTrue(c.flush(2_000));
        assertEquals(1, t.sent.size());
        String json = t.sent.get(0);
        assertTrue(json.contains("\"name\":\"java.lang.NullPointerException\""), json);
        assertTrue(json.contains("\"stackTrace\":\"java.lang.NullPointerException"), json);
        assertTrue(json.contains("\\tat ai.bugstack.ClientTest.thrown(ClientTest.java:"), json);
        assertTrue(json.contains("\"language\":\"java\""), json);
        assertTrue(json.contains("\"environment\":\"staging\""), json);
        assertTrue(json.contains("\"request\":{\"route\":\"/api/orders/{id}\",\"method\":\"GET\",\"statusCode\":500}"), json);
        assertTrue(json.contains("\"metadata\":{\"release\":\"abc123\"}"), json);
        // The stack text carries every frame; a lone file/function would replace it downstream.
        assertFalse(json.contains("\"function\":"), json);
        assertFalse(json.contains("\"file\":"), json);
        c.close(500);
    }

    @Test
    void doesNothingWithoutAnApiKey() {
        Recording t = new Recording();
        Client c = new Client(BugstackOptions.builder(Collections.emptyMap()).transport(t).build());
        assertFalse(c.capture(thrown(), null));
        assertTrue(c.flush(100));
        assertEquals(0, t.calls.get());
    }

    @Test
    void readsTheKeyAndSettingsFromTheEnvironment() {
        BugstackOptions o = BugstackOptions.builder(Map.of(
                "BUGSTACK_API_KEY", "bsk_env",
                "BUGSTACK_ENDPOINT", "http://localhost:9/ingest",
                "BUGSTACK_ENVIRONMENT", "dev",
                "BUGSTACK_RELEASE", "r1")).build();
        assertTrue(o.enabled());
        assertEquals("bsk_env", o.apiKey());
        assertEquals("http://localhost:9/ingest", o.endpoint());
        assertEquals("dev", o.environment());
        assertEquals("r1", o.release());
    }

    @Test
    void sendsARepeatOnceInsideTheDedupWindow() {
        Recording t = new Recording();
        Client c = new Client(options(t).build());
        Throwable e = thrown();
        assertTrue(c.capture(e, null));
        assertFalse(c.capture(e, null));
        c.flush(2_000);
        assertEquals(1, t.sent.size());
        Client noDedup = new Client(options(t).dedupWindow(Duration.ZERO).build());
        assertTrue(noDedup.capture(e, null));
        assertTrue(noDedup.capture(e, null));
        noDedup.flush(2_000);
        assertEquals(3, t.sent.size());
    }

    @Test
    void beforeSendCanEditOrDrop() {
        Recording t = new Recording();
        Client c = new Client(options(t).beforeSend(ev -> {
            if (ev.message().contains("drop")) return null;
            ev.setMessage("scrubbed");
            ev.metadata().put("tenant", "t-1");
            return ev;
        }).dedupWindow(Duration.ZERO).build());
        assertFalse(c.capture(new IllegalStateException("please drop me"), null));
        assertTrue(c.capture(new IllegalStateException("card 4111"), null));
        c.flush(2_000);
        assertEquals(1, t.sent.size());
        assertTrue(t.sent.get(0).contains("\"message\":\"scrubbed\""));
        assertTrue(t.sent.get(0).contains("\"tenant\":\"t-1\""));
        assertFalse(t.sent.get(0).contains("4111\""));
    }

    @Test
    void retriesAServerErrorAndGivesUpOnARefusal() {
        Recording retry = new Recording();
        retry.statuses = new int[] {503, 202};
        Client c = new Client(options(retry).build());
        c.capture(thrown(), null);
        assertTrue(c.flush(5_000));
        assertEquals(2, retry.calls.get());

        Recording refused = new Recording();
        refused.statuses = new int[] {401};
        Client r = new Client(options(refused).build());
        r.capture(thrown(), null);
        assertTrue(r.flush(5_000));
        assertEquals(1, refused.calls.get());
    }

    @Test
    void dropsRatherThanHoldsWhenTheQueueIsFull() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        Transport blocked = json -> {
            release.await(5, TimeUnit.SECONDS);
            return 202;
        };
        Client c = new Client(options(blocked).maxQueue(1).dedupWindow(Duration.ZERO).build());
        int queued = 0;
        for (int i = 0; i < 5; i++) if (c.capture(new RuntimeException("e" + i), null)) queued++;
        assertTrue(queued < 5, "some events must be dropped, queued=" + queued);
        release.countDown();
        assertTrue(c.flush(5_000));
    }

    @Test
    void neverThrowsIntoTheApplication() {
        Transport broken = json -> {
            throw new java.io.IOException("connection refused");
        };
        Client c = new Client(options(broken).beforeSend(ev -> ev).build());
        assertTrue(c.capture(thrown(), null));
        assertTrue(c.flush(10_000));
        Client badHook = new Client(options(new Recording()).beforeSend(ev -> {
            throw new IllegalStateException("hook bug");
        }).build());
        assertFalse(badHook.capture(thrown(), null));
    }

    @Test
    void anExceptionWithNoMessageIsNamedByItsClass() {
        Recording t = new Recording();
        Client c = new Client(options(t).build());
        c.capture(new java.util.ConcurrentModificationException(), null);
        c.flush(2_000);
        assertTrue(t.sent.get(0).contains("\"message\":\"java.util.ConcurrentModificationException\""), t.sent.get(0));
    }

    @Test
    void capsTheMessageAndStack() {
        Recording t = new Recording();
        Client c = new Client(options(t).build());
        c.capture(new RuntimeException("x".repeat(20_000)), null);
        c.flush(2_000);
        String json = t.sent.get(0);
        int start = json.indexOf("\"message\":\"") + 11;
        int end = json.indexOf('"', start);
        assertEquals(Client.MAX_MESSAGE, end - start);
    }
}
