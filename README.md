# Bugstack Java SDK

Reports your Java application's errors to [Bugstack](https://bugstack.ai),
which finds the cause in your repository and opens a pull request with the fix.

- `bugstack-java`: the core. No dependencies, Java 11 or later.
- `bugstack-spring-boot-starter`: add it to a Spring Boot 3 app and set the key.
  Every request that ends in a 5xx is reported with the route template Spring
  matched (`/api/orders/{id}`), which Bugstack uses to find the code that
  handled it.

## Spring Boot

```xml
<dependency>
  <groupId>ai.bugstack</groupId>
  <artifactId>bugstack-spring-boot-starter</artifactId>
  <version>1.0.0</version>
</dependency>
```

```properties
bugstack.api-key=${BUGSTACK_API_KEY}
```

Gradle: `implementation("ai.bugstack:bugstack-spring-boot-starter:1.0.0")`.

That is all. What it reports:

- an exception that escapes a controller;
- an exception your `@ExceptionHandler` answers with a 5xx.

What it does not report: an exception you answer with a 4xx (validation, not
found), or a request no route matched.

| Property | Default | |
|---|---|---|
| `bugstack.api-key` | `BUGSTACK_API_KEY` | Without a key nothing is sent and the app runs as before. |
| `bugstack.environment` | `BUGSTACK_ENVIRONMENT`, else `production` | |
| `bugstack.release` | `BUGSTACK_RELEASE` | The deployed version, e.g. a git SHA. |
| `bugstack.endpoint` | `BUGSTACK_ENDPOINT`, else Bugstack's | |
| `bugstack.enabled` | `true` | |
| `bugstack.capture-uncaught` | `true` | Also report exceptions that escape a thread outside a request. |
| `bugstack.debug` | `false` | Log what is sent, and why anything is dropped, to stderr. |

## Any Java application

```xml
<dependency>
  <groupId>ai.bugstack</groupId>
  <artifactId>bugstack-java</artifactId>
  <version>1.0.0</version>
</dependency>
```

```java
import ai.bugstack.Bugstack;
import ai.bugstack.BugstackOptions;
import ai.bugstack.RequestInfo;

Bugstack.init(BugstackOptions.builder()
        .apiKey(System.getenv("BUGSTACK_API_KEY"))
        .release(System.getenv("GIT_SHA"))
        .build());

try {
    handle(request);
} catch (Exception e) {
    // The route TEMPLATE, never the URL: one bug, not one per id.
    Bugstack.captureException(e, RequestInfo.of("/api/orders/{id}", "GET"));
    throw e;
}
```

Exceptions that escape a thread are reported on their own once initialized
(the handler you had before keeps running). `Bugstack.flush(millis)` waits for
queued errors to send; `Bugstack.close()` sends what is left and stops.

Change or drop an event before it is sent:

```java
BugstackOptions.builder()
        .beforeSend(event -> event.message().contains("card") ? null : event)
        .build();
```

## How it sends

One background thread POSTs each error (the message, the exception's class,
the stack trace as the JVM prints it, the route, method and status) to
Bugstack with your key in the `X-BugStack-API-Key` header. A 5xx, a 429 or a
network error is retried twice; a 4xx is not. The same error (class and
throwing frame) is sent once a minute. At most 100 errors wait to send; past
that new ones are dropped rather than held. Nothing it does throws into your
application.

## License

Apache-2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
