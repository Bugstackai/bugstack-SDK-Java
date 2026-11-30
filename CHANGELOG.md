# Changelog

## 1.0.0

First release under `ai.bugstack`.

- `bugstack-java`: `Bugstack.init`, `captureException` (with an optional
  request: route template, method, status), `flush`, `close`; exceptions that
  escape a thread; `beforeSend`; dedup of the same error for a minute; a
  bounded queue; retries on 5xx, 429 and network errors. No dependencies;
  Java 11 or later.
- `bugstack-spring-boot-starter`: configured from `bugstack.*`; reports a
  request that ends in a 5xx with Spring's matched route template, and never
  one the application answered with a 4xx. Spring Boot 3.

Replaces the unreleased 0.1.0 work (package `dev.bugstack`), which is kept in
this repository's history.
