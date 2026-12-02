# lookalike-watch

Passive monitoring for lookalike and typosquat domains that impersonate a small business.
Point it at a domain like `acmedental.ca` and it watches for `acrnedental.ca`, `acmedental-ca.com`,
`acmedentai.ca`, `аcmedental.ca` (Cyrillic `а`), `acmedental-billing.com` and similar registrations, then
posts an alert to Discord.

It only looks at public signals: DNS lookups and Certificate Transparency logs. It never scans,
crawls, submits forms or contacts registrars.

![Sample Discord alert](docs/sample-alert.png)
<!-- Placeholder: replace docs/sample-alert.png with a screenshot of a real alert. -->

## Why lookalike domains matter

A small office rarely gets breached through a zero-day. It gets breached through an email that
looks like it came from someone it trusts.

- **Invoice and payment fraud.** An attacker registers `acmedentai.ca`, sets up MX records, and replies
  inside a real email thread with "updated banking details". The domain differs by one character, and
  the payment goes to the attacker. This is why a lookalike gaining **MX** is the highest-severity
  signal here.
- **Credential phishing.** `acmedental-portal.com` with a free TLS certificate hosts a copy of the
  office's login page. The certificate appears in Certificate Transparency minutes after issuance,
  often before the phishing email is even sent.
- **Customer-facing scams.** Patients or customers searching for the business land on a convincing
  copy that takes bookings or payments.

Spotting these early gives the business time to warn staff and customers, block the domain at the
mail gateway, and start a takedown with the registrar themselves.

## How it works

```
                 config/brands.yml
                        │
                        ▼
 ┌───────────────────────────────────┐      ┌──────────────────────────────┐
 │ Permutation generator (pure Java) │      │ Chrome CT log list (daily)   │
 │ 13 techniques, punycode IDNs      │      │ → pick Let's Encrypt shard   │
 └────────────────┬──────────────────┘      └──────────────┬───────────────┘
                  │ PERMUTATION candidates                 │
                  ▼                                        ▼
 ┌───────────────────────────────────┐      ┌──────────────────────────────┐
 │ PostgreSQL 16 (Flyway)            │      │ Static CT API tailer         │
 │ brands · candidates · observations│◄─────┤ verified checkpoint → full   │
 │ alerts · ct_log_state             │ CT_  │ data tiles → SANs → matcher  │
 └────────────────┬──────────────────┘ LOG  └──────────────────────────────┘
                  │
                  ▼
 ┌───────────────────────────────────┐
 │ Daily DNS check (rate-limited)    │
 │ A / MX / NS → state transitions   │
 └────────────────┬──────────────────┘
                  ▼
 ┌───────────────────────────────────┐
 │ Alerts: once per domain + reason  │──► Discord webhook (or log, in dry-run)
 └───────────────────────────────────┘
```

Two independent detectors feed one table of candidates:

1. **Generated permutations, checked in DNS.** Every configured brand is expanded into a few hundred
   lookalikes. A scheduled job resolves each one's A, MX and NS records. Alerts fire the first time a
   lookalike resolves, and again when it gains MX or A records.
2. **Certificate Transparency.** Every publicly trusted TLS certificate is logged. The tailer follows a
   Let's Encrypt tiled log in near real time and runs every name in every certificate through the
   similarity matcher. This catches lookalikes no permutation list would predict, such as
   `acmedental.ca.secure-login.xyz`.

CT hits are stored as candidates too, so the daily DNS check then tracks them like any other.

## Detection methods

**Permutations** (`permutation` package)

| Technique | `acmedental.ca` → |
|---|---|
| Omission, repetition, transposition | `acmdental.ca`, `accmedental.ca`, `acmedetnal.ca` |
| Adjacent key (QWERTY), vowel swap, bitsquatting | `acmedwntal.ca`, `acmadental.ca`, `acmedmntal.ca` |
| Hyphenation, subdomain insertion | `acme-dental.ca`, `acme.dental.ca` |
| TLD swap, embedded suffix | `acmedental.shop`, `acmedental-ca.com`, `acmedentalca.net` |
| Keyword combosquats | `acmedental-login.com`, `acmedental-billing.ca` |
| ASCII homoglyphs | `acrnedental.ca` (rn→m), `acmedenta1.ca` (l→1), `acmedentai.ca` (l→I) |
| Unicode homoglyphs (punycode) | `acmеdental.ca` = `xn--acmdental-i0h.ca` (Cyrillic е) |

Output is deterministic, deduplicated and sorted. The primary and allowlisted domains are always
excluded. DNS is case-insensitive, so the classic `l→I` trick is the same registration as `l→i`.

**Similarity matcher** (`match` package), used on CT names:

- Confusables skeleton in the style of Unicode TR39 (Cyrillic/Greek lookalikes, diacritics, `rn/m`,
  `vv/w`, `cl/d`, `0/o`, `1/l`).
- Restricted Damerau-Levenshtein distance on the registrable label. The threshold is configurable
  (default 1 edit), and edit matching is disabled for brands shorter than 5 characters.
- Combosquats: a brand word plus `login`, `billing`, `invoice`, `verify`, and similar.
- The brand name used as a subdomain of someone else's domain.

Every match carries a score and a readable reason, e.g. `1 edit from acmedental.ca: transposed 'nt'→'tn'`.
False-positive traps such as `accidental.ca`, `dental.ca` and `acmetools.com` are part of the test suite.

**Severity**

| Severity | Meaning |
|---|---|
| HIGH | Has MX: can send and receive email as the lookalike. Also: a visually identical (homoglyph) name got a TLS certificate. |
| MEDIUM | Resolves to an address, or a lookalike got a TLS certificate |
| LOW | Registered but only delegated (NS) or parked |

**Alert reasons:** `NEWLY_RESOLVING`, `GAINED_MX`, `GAINED_A`, `CT_CERTIFICATE`. Each one is sent at
most once per lookalike, enforced by a database unique constraint. SERVFAIL and timeouts are recorded
but never count as a state change.

## Quick start

Requirements: Docker with Compose v2.24+.

```bash
cp .env.example .env            # dry-run by default; add DISCORD_WEBHOOK_URL to go live
$EDITOR config/brands.yml       # your client's domain(s)
docker compose up --build
```

On startup the app syncs brands, generates permutations, runs one DNS check, and starts tailing CT.
In dry-run, alerts appear in the logs as `DRY-RUN ALERT [...]`.

To send real alerts, create a webhook in Discord (Server Settings → Integrations → Webhooks). Put it in
`.env` as `DISCORD_WEBHOOK_URL`, remove `dry-run` from `SPRING_PROFILES_ACTIVE`, and restart. Outside
dry-run, the app refuses to start without a webhook. Running the jar directly, `--dry-run` works as a
shorthand for the profile.

## Configuration

Brands (`config/brands.yml`, mounted read-only into the container):

```yaml
lookalike:
  brands:
    - name: Acme Dental
      primary-domain: acmedental.ca          # registrable domain
      allowlisted-domains: [acmedental.com]  # the client's own domains: never alerted
      keywords: [acmedental]                 # distinctive words for CT matching
```

Everything else has defaults in `src/main/resources/application.yml`. Override any of it with
environment variables (e.g. `LOOKALIKE_DNS_QPS=5`).

| Property | Default | Notes |
|---|---|---|
| `lookalike.dns.cron` | `0 0 6 * * *` | Daily DNS check (Spring cron, container time zone) |
| `lookalike.dns.resolver` / `port` | `1.1.1.1` / `53` | Recursive resolver to query |
| `lookalike.dns.qps` | `10` | Max DNS queries per second |
| `lookalike.dns.timeout` | `3s` | Per query |
| `lookalike.dns.run-on-startup` | `true` | One check right after boot |
| `lookalike.generator.tlds` / `keywords` | see yml | TLD swaps and combosquat words |
| `lookalike.matcher.max-edits` | `1` | Edit-distance threshold for CT matches |
| `lookalike.ct.enabled` | `true` | Certificate Transparency tailer |
| `lookalike.ct.operator` | `Let's Encrypt` | Whose tiled logs to follow |
| `lookalike.ct.log-count` | `1` | Logs to tail at once |
| `lookalike.ct.expiry-lookahead` | `90d` | Picks the expiry shard new certificates land in |
| `lookalike.ct.max-lag-tiles` | `20000` | Skip ahead after long downtime instead of replaying it |
| `DISCORD_WEBHOOK_URL` | (none) | Secret; `.env` only, never committed |

## Certificate Transparency details

- Implements the read path of the [Static CT API](https://c2sp.org/static-ct-api) ("tiled" logs).
  Logs are discovered from Chrome's published log list (`log_list.json`, v3 schema), and the list is
  refreshed daily.
- CT logs are sharded by certificate **expiry**. The tailer picks the operator's `usable` log whose
  interval covers "now + 90 days", which is where today's new certificates go. It moves to the next
  shard automatically.
- Each checkpoint's signature is verified against the log's key from the log list (RFC 6962 note
  signature, ECDSA P-256). This uses only the JDK, no BouncyCastle.
- Only full 256-entry data tiles are fetched. A Let's Encrypt log fills one in seconds, so the tailer
  waits for them instead of downloading partial tiles repeatedly. The position is saved after every
  tile, so a restart resumes exactly where it stopped.
- On first start the tailer begins at the log's current end; there is no historical backfill.
- Requests carry a descriptive User-Agent. Errors back off exponentially, up to 5 minutes.

## Development

```bash
./gradlew test       # unit + Testcontainers (needs Docker), no network
./gradlew liveTest   # real CT log list + live Let's Encrypt tiles (network)
```

- **Generator and matcher:** table-driven tests, pure Java.
- **DNS checker:** tested through a fake `DnsResolver`, never live DNS.
- **CT:** parsing tests use hand-built tiles, plus real tiles saved from a live Let's Encrypt log under
  `src/test/resources/ct/`.
- **Repositories:** tested against Postgres 16 in Testcontainers.

CI (GitHub Actions) runs four things on every PR:
- The unit and Testcontainers suite.
- The live CT test.
- A `docker compose up` end-to-end check that asserts dry-run alerts appear, and that none repeat
  after a restart.
- A Claude code review.

## Limitations

- Registrable-domain detection uses a short built-in list of two-level suffixes (`co.uk`, `on.ca`, ...),
  not the full Public Suffix List.
- Wildcard DNS on a parent zone can make subdomain-insertion candidates (`acme.dental.ca`) look live.
- CT coverage is one operator's current log. Certificates logged only to other operators' logs are missed.
- A failed Discord delivery is retried on the next DNS run. A CT sighting is only seen once, so if
  Discord is down at that moment, that CT alert is lost. It does stay in the database.

## Roadmap

- Web dashboard
- WHOIS/RDAP registration dates
- Screenshots of suspicious sites
- Visual logo similarity
- Multi-tenant client accounts
- Classic RFC 6962 log support (`get-entries`), via the existing `CtSource` interface
- Email reports
- Full Public Suffix List
- Merkle consistency/inclusion proofs for CT checkpoints and tiles
- Fetching stale partial tiles, for low-volume logs
- Optional single HTTP `HEAD` liveness check (off by default)
- Durable alert outbox with retries
