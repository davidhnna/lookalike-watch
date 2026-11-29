# lookalike-watch

Passive lookalike/typosquat domain monitor for small businesses. Java 21, Gradle Kotlin DSL,
Spring Boot 3 (scheduling + JdbcTemplate), PostgreSQL 16 + Flyway, dnsjava, Discord alerts.

## Hard rules
- No JPA/Hibernate. Data access is JdbcTemplate with explicit SQL.
- Passive only: DNS lookups and public Certificate Transparency data. No port scans, crawling,
  form submission, registrar contact, or takedown requests. The optional HTTP HEAD liveness check
  stays off by default.
- No new dependencies beyond: Spring Boot starters (jdbc, test), Flyway, PostgreSQL driver,
  dnsjava, JUnit 5, AssertJ, Testcontainers. BouncyCastle only with explicit owner approval.
- Secrets (Discord webhook) come from env vars; never commit them. `.env.example` lists keys only.

## Code
- Pure logic (permutation generator, similarity matcher, CT tile parser) has no Spring or network
  dependencies and is unit-tested table-driven.
- Network edges sit behind interfaces (`DnsResolver`, `CtSource`, alert sender) so tests use fakes.
- Deterministic output: no reliance on HashMap/HashSet iteration order in anything persisted or
  alerted.
- Never alert twice for the same candidate + reason (enforced by a DB unique constraint).

## Review focus
Correctness of domain/IDN handling, CT binary parsing bounds checks, SQL upsert/dedupe semantics,
rate limiting/backoff, and secret handling. Skip formatting nits.
