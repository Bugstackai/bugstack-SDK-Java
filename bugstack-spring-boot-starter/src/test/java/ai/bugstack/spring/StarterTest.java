package ai.bugstack.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.bugstack.Bugstack;
import ai.bugstack.Transport;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties = {"bugstack.api-key=bsk_test", "bugstack.environment=test", "bugstack.release=r42", "bugstack.capture-uncaught=false"})
@AutoConfigureMockMvc
class StarterTest {
    static final List<String> SENT = new CopyOnWriteArrayList<>();

    static class NotFound extends RuntimeException {
        NotFound(String m) { super(m); }
    }

    static class Upstream extends RuntimeException {
        Upstream(String m) { super(m); }
    }

    // Spring Boot's test scan skips classes nested in a test class, so the controller is imported.
    @SpringBootApplication
    @org.springframework.context.annotation.Import(Orders.class)
    static class App {
        @Bean
        Transport recordingTransport() {
            return json -> {
                SENT.add(json);
                return 202;
            };
        }
    }

    @RestController
    static class Orders {
        @GetMapping("/api/orders/{id}/total")
        String total(@PathVariable("id") String id) {
            Object order = null;
            return order.toString() + id;
        }

        @GetMapping("/api/orders/{id}/missing")
        String missing(@PathVariable("id") String id) {
            throw new NotFound("no order " + id);
        }

        @GetMapping("/api/orders/{id}/upstream")
        String upstream(@PathVariable("id") String id) {
            throw new Upstream("carrier timed out for " + id);
        }

        @GetMapping("/api/orders/{id}/rejected")
        String rejected(@PathVariable("id") String id) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bad id " + id);
        }

        @ExceptionHandler(NotFound.class)
        ResponseEntity<String> notFound(NotFound e) {
            return ResponseEntity.status(404).body(e.getMessage());
        }

        @ExceptionHandler(Upstream.class)
        ResponseEntity<String> upstream(Upstream e) {
            return ResponseEntity.status(502).body("try later");
        }
    }

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void clear() {
        Bugstack.flush(2_000);
        SENT.clear();
    }

    @Test
    void reportsAnUnhandledExceptionWithTheRouteTemplate() {
        assertThrows(Exception.class, () -> mvc.perform(get("/api/orders/A-17/total")));
        assertTrue(Bugstack.flush(5_000));
        assertEquals(1, SENT.size());
        String json = SENT.get(0);
        assertTrue(json.contains("\"name\":\"java.lang.NullPointerException\""), json);
        assertTrue(json.contains("\"route\":\"/api/orders/{id}/total\""), json);
        assertTrue(json.contains("\"method\":\"GET\""), json);
        assertTrue(json.contains("\"statusCode\":500"), json);
        assertTrue(json.contains("\"framework\":\"spring-boot\""), json);
        assertTrue(json.contains("\"environment\":\"test\""), json);
        assertTrue(json.contains("\"release\":\"r42\""), json);
        assertTrue(json.contains("StarterTest$Orders.total(StarterTest.java:"), json);
        // The URL's id never reaches the payload.
        assertTrue(!json.contains("A-17"), json);
    }

    @Test
    void reportsAnExceptionTheAppAnsweredWithA5xx() throws Exception {
        mvc.perform(get("/api/orders/7/upstream")).andExpect(status().isBadGateway());
        assertTrue(Bugstack.flush(5_000));
        assertEquals(1, SENT.size());
        assertTrue(SENT.get(0).contains("\"statusCode\":502"), SENT.get(0));
        assertTrue(SENT.get(0).contains("StarterTest$Upstream"), SENT.get(0));
    }

    @Test
    void doesNotReportWhatTheAppAnsweredWithA4xx() throws Exception {
        mvc.perform(get("/api/orders/7/missing")).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/7/rejected")).andExpect(status().isBadRequest());
        mvc.perform(get("/no/such/route"));
        assertTrue(Bugstack.flush(5_000));
        assertEquals(List.of(), SENT);
    }
}
