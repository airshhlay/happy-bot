# PRD: /scrape Telegram Command with Daily Price/Value Monitoring

## 1. Introduction / Overview

Add a `/scrape` Telegram command that lets the allowlisted user register a web page to monitor along with a trigger condition (e.g. "price drops below 59.99"). When the command is invoked, a new `LlmService` module calls the Kimi API (via direct HTTP with OkHttp) to analyse the page and produce a **well-formed, executable** scrape spec (CSS/XPath selectors + post-processing rules). The spec plus a structured trigger condition are persisted in a new `scrape_targets` table.

A new `ScrapeRunner` module executes a daily scheduled job that fetches each active target with Jsoup, applies the stored spec (no LLM required at run time), evaluates the trigger, and notifies the user via Telegram when the condition is met.

This solves the problem of having to manually re-check product pages / arbitrary web pages for value changes.

## 2. Goals

- Let the user register a new scrape target in one Telegram message using `/scrape <name> <url> <trigger>`.
- One-time LLM analysis per target: Kimi identifies selectors at creation time; daily runs are pure Jsoup + rule evaluation.
- Reliable daily evaluation of all active targets, one after another (sequential).
- Deliver a Telegram notification in the specified format when a trigger condition is satisfied.
- Keep the user in control: failed scrapes notify on every failure so broken selectors are visible.

## 3. User Stories

### US-001: Add `scrape_targets` table and schema
**Description:** As a developer, I need a persistent table to store scrape targets so they survive restarts.

**Acceptance Criteria:**
- [x] Add `scrape_targets` table to `src/main/resources/schema.sql` with columns: `id INTEGER PRIMARY KEY AUTOINCREMENT`, `name TEXT NOT NULL`, `url TEXT NOT NULL`, `scrape_details TEXT NOT NULL` (JSON), `trigger_condition TEXT NOT NULL` (JSON), `is_active INTEGER NOT NULL DEFAULT 1`, `created_at TEXT NOT NULL`.
- [x] Spring Data JDBC entity + repository created under `app/repository/`.
- [x] App starts cleanly against fresh `./data/happy.db`.
- [x] Typecheck / `./gradlew build` passes.

### US-002: Define structured scrape spec and trigger condition types
**Description:** As a developer, I need Kotlin data classes for the JSON persisted in `scrape_details` and `trigger_condition` so daily execution does not need the LLM.

**Acceptance Criteria:**
- [x] `ScrapeSpec` data class: `{ fields: Map<String, FieldSpec> }` where `FieldSpec = { selector: String (CSS), attribute: String? (null = text), regex: String?, transform: "NUMBER" | "TRIM" | "NONE" }`.
- [x] `TriggerCondition` data class: `{ left: Value, operator: Operator, right: Value }` where `Value` is a sealed type `FieldRef(name: String)` or `Literal(kind: "NUMBER" | "STRING", value: String)` and `Operator ∈ {EQ, LT, LTE, GT, GTE}`.
- [x] Jackson serializes/deserializes both cleanly (round-trip unit test).
- [x] Typecheck passes.

### US-003: `LlmService` — Kimi client + scrape analysis agent
**Description:** As a developer, I need a service that calls Kimi to produce a `ScrapeSpec` and a `TriggerCondition` from a URL + raw trigger phrase.

**Acceptance Criteria:**
- [x] New module/package `app/llm/` with `KimiClient` (OkHttp, reads `KIMI_API_KEY` from env, base URL configurable).
- [x] `ScrapeAnalysisAgent.analyse(url, triggerPhrase): AnalysisResult(spec, trigger)`.
- [x] Agent fetches the HTML (Jsoup), sends a trimmed/summarised DOM plus user intent to Kimi, receives JSON matching the `ScrapeSpec` + `TriggerCondition` schemas.
- [x] Validates the JSON against the Kotlin types; rejects with a clear error if malformed.
- [x] Unit test with a mocked `KimiClient` confirming a canned response parses into valid objects.
- [x] Typecheck passes.

### US-003a: Extract `LlmClient` interface and add Gemini implementation
**Description:** As a developer, I want `ScrapeAnalysisAgent` to depend on a provider-agnostic `LlmClient` interface so we can swap between Kimi and Gemini via config. Gemini becomes the new default using the free tier.

**Acceptance Criteria:**
- [ ] Rename the existing `KimiClient` interface (in `app/llm/KimiClient.kt`) to a shared `LlmClient` interface with the same `complete(systemPrompt, userPrompt): String` signature. Move it to `app/llm/LlmClient.kt`.
- [ ] Keep `OkHttpKimiClient` as an `LlmClient` implementation (unchanged request/response shape).
- [ ] Add `OkHttpGeminiClient : LlmClient` in `app/llm/GeminiClient.kt` that calls the Google Generative Language REST API:
  - Endpoint: `{baseUrl}/v1beta/models/{model}:generateContent?key={apiKey}` (base default `https://generativelanguage.googleapis.com`).
  - Request body uses `contents` (role `user`) + `systemInstruction` + `generationConfig { temperature: 0, responseMimeType: "application/json" }`.
  - Extracts the first candidate's `content.parts[0].text` and returns it.
  - Non-2xx / missing text throws with a clear message (mirrors Kimi client error style).
- [ ] `ScrapeAnalysisAgent` depends on `LlmClient` (not `KimiClient` directly). No behavioural change to the agent.
- [ ] Provider selection: add `app.llm.provider` property (`gemini` | `kimi`, **default `gemini`**). A single `@Configuration` bean produces exactly one `LlmClient` based on this property, reading the appropriate env vars/model config. Only one provider is active at runtime.
- [ ] Env additions: `GEMINI_API_KEY`, `GEMINI_API_BASE_URL` (optional, default above), `GEMINI_MODEL` (default `gemini-2.0-flash`). `application.properties` wires these under `app.llm.gemini.*`.
- [ ] `application.properties` sets `app.llm.provider=gemini` as the default so the app runs against Gemini out of the box.
- [ ] Unit test: mocked `LlmClient` returning a canned JSON string still parses into valid `ScrapeSpec` + `TriggerCondition` via `ScrapeAnalysisAgent` (existing Kimi-oriented test renamed/generalised; no separate Gemini unit test per scope decision).
- [ ] `./gradlew build` passes; existing Kimi test still green.

### US-004: `/scrape` Telegram command handler
**Description:** As the allowlisted user, I want to send `/scrape <name> <url> <trigger>` and get confirmation that the job is registered.

**Acceptance Criteria:**
- [x] Parser accepts the documented format. `<name>` and `<trigger>` may contain spaces — accept the example syntax with angle brackets `<...>` as delimiters. URL is the middle token.
- [x] On success: call `ScrapeAnalysisAgent`, persist a row with `is_active=1`, reply `Registered job #<id> "<name>". I'll check daily.`
- [x] On parse failure: reply with usage help that includes the **anchor convention**: the trigger phrase works best when it names the current observed value (e.g. `the price is currently $59.99, alert when it drops below $50`). The anchor tells the LLM which DOM node to lock onto; the "alert when" clause becomes the trigger condition.
- [x] On LLM/fetch failure: reply `Sorry, I couldn't analyse that page: <reason>`. No row inserted.
- [x] Only responds to the user id in `telegram.ash` (existing allowlist reused).
- [x] Typecheck passes.

### US-005: `ScrapeRunner` — execute a stored spec
**Description:** As a developer, I need to run a stored `ScrapeSpec` against a URL without any LLM call and get a `Map<String, Any>` of field values.

**Acceptance Criteria:**
- [x] `ScrapeRunner.run(url, spec): Map<String, Any>` using Jsoup for fetch + selection.
- [x] Applies `attribute`, `regex`, and `transform` (`NUMBER` parses to Double, `TRIM` strips whitespace, `NONE` leaves string).
- [x] Throws typed `ScrapeException` on HTTP error, selector miss, or transform failure.
- [x] Unit tests against a static HTML fixture covering: text extract, attribute extract, regex extract, NUMBER transform, missing selector.
- [x] Typecheck passes.

### US-006: Trigger evaluator
**Description:** As a developer, I need to evaluate a `TriggerCondition` against a scraped field map.

**Acceptance Criteria:**
- [x] `TriggerEvaluator.evaluate(cond, fields): Boolean`.
- [x] Resolves `FieldRef` via the field map; `Literal` by its declared kind.
- [x] Numeric comparisons require both sides to resolve to Double; string `EQ` works on strings; mixed-type comparison throws `TriggerEvaluationException`.
- [x] Unit tests for all five operators, FieldRef vs Literal on either side, and a type-mismatch case.
- [x] Typecheck passes.

### US-007: Daily scheduled run
**Description:** As the user, I want all active scrape targets checked once per day automatically.

**Acceptance Criteria:**
- [ ] `@Scheduled` job (cron configurable via `app.scrape.cron`, default `0 0 9 * * *` Asia/Singapore) iterates `is_active=1` rows **sequentially**.
- [ ] For each row: run spec → evaluate trigger → if true, send Telegram notification (see US-008).
- [ ] On any scrape or evaluation failure: send a failure notification to the user (see US-009). Continue to the next target.
- [ ] Uses existing `@EnableScheduling` in `AppConfig`.
- [ ] Integration test that manually invokes the runner with an in-memory SQLite and an HTTP mock.
- [ ] Typecheck passes.

### US-008: Trigger-met notification
**Description:** As the user, I want a clear Telegram message when my trigger fires.

**Acceptance Criteria:**
- [ ] Message format:
  ```
  Your job <name> has met trigger conditions: <original trigger phrase>:
  <URL>
  <field_name>=<value> (for each field in the spec)
  ```
- [ ] Store the original raw trigger phrase on the row (add `trigger_phrase TEXT NOT NULL` column) so the notification can echo it verbatim.
- [ ] Unit test on the formatter.
- [ ] Typecheck passes.

### US-009: Per-failure notification
**Description:** As the user, I want to know every time a scrape fails so I can fix or delete the job.

**Acceptance Criteria:**
- [ ] On any `ScrapeException` / `TriggerEvaluationException`, send: `Scrape job #<id> "<name>" failed: <reason>`.
- [ ] Failure never halts the daily loop; remaining targets still run.
- [ ] Typecheck passes.

## 4. Functional Requirements

- FR-1: The bot must accept `/scrape <name> <url> <trigger>` from the allowlisted user only, using `<...>` angle-bracket delimiters.
- FR-2: On receipt, the system must call the Kimi API (HTTP/OkHttp, key from `KIMI_API_KEY`) to produce a `ScrapeSpec` and `TriggerCondition`, fetching the target URL with Jsoup to supply DOM context.
- FR-3: The system must persist `id, name, url, scrape_details (JSON), trigger_condition (JSON), trigger_phrase, is_active, created_at` to `scrape_targets`.
- FR-4: `ScrapeSpec` must be self-contained JSON executable by code alone (CSS selector + optional attribute, regex, transform) with no LLM at run time.
- FR-5: `TriggerCondition` must support operators `EQ, LT, LTE, GT, GTE` and allow each side to be either a field reference or a typed literal (`NUMBER` or `STRING`).
- FR-6: A scheduled daily job (configurable cron, default 09:00 Asia/Singapore) must run all `is_active=1` targets sequentially.
- FR-7: On trigger match, send the formatted notification specified in US-008 to the allowlisted user.
- FR-8: On any failure, send the formatted failure notification specified in US-009 and continue.
- FR-9: The daily job must not call the LLM for any stored target.
- FR-10: The app must support swapping LLM providers (Kimi or Gemini) via the `app.llm.provider` property without code changes. Default is `gemini`. Exactly one provider is active per runtime.
- FR-11: `ScrapeAnalysisAgent` must depend on a provider-agnostic `LlmClient` interface; no direct references to Kimi- or Gemini-specific types outside `app/llm/`.

## 5. Non-Goals (Out of Scope)

- No `/scrapes` list, `/unscrape`, pause/resume, or edit commands — DB-managed for now.
- No JavaScript-rendered page support (Jsoup only; no headless browser).
- No multi-user support; the existing single-user allowlist stands.
- No historical value tracking, charts, or trigger-match logs.
- No rate-limit handling / backoff beyond a single attempt per target per day.
- No automatic deactivation after repeated failures.
- No retries within a day.

## 6. Technical Considerations

- **LLM clients:** OkHttp + Jackson. Shared `LlmClient` interface in `app/llm/`; `OkHttpKimiClient` and `OkHttpGeminiClient` implementations. Base URL + key from env loaded via existing `.env` import.
  - Kimi: `KIMI_API_BASE_URL`, `KIMI_API_KEY`, `KIMI_MODEL`.
  - Gemini: `GEMINI_API_BASE_URL` (default `https://generativelanguage.googleapis.com`), `GEMINI_API_KEY`, `GEMINI_MODEL` (default `gemini-2.0-flash`, free tier).
  - Provider selected by `app.llm.provider` (default `gemini`).
- **HTML analysis for LLM:** Trim DOM before sending — strip `<script>`, `<style>`, comments; cap size (e.g., 60 KB) to control token usage.
- **Jsoup** is the single fetch/parse library for both analysis-time DOM trimming and daily execution.
- **Concurrency:** sequential loop (per user decision 3B). Use the existing Spring task scheduler.
- **Timezone:** cron runs in Asia/Singapore; configure via `spring.task.scheduling` or an explicit `ZoneId` on the `@Scheduled` bean wrapper.
- **Module layout:**
  - `app/llm/LlmClient.kt` (interface), `app/llm/KimiClient.kt`, `app/llm/GeminiClient.kt`, `app/llm/ScrapeAnalysisAgent.kt`
  - `app/scrape/ScrapeRunner.kt`, `app/scrape/TriggerEvaluator.kt`, `app/scrape/ScrapeSpec.kt`, `app/scrape/TriggerCondition.kt`, `app/scrape/DailyScrapeJob.kt`
  - `app/repository/ScrapeTargetRepository.kt`, `app/repository/ScrapeTarget.kt`
  - `app/telegram/commands/ScrapeCommand.kt` (called from existing `MessageHandler`)
- **Dependencies to add:** `org.jsoup:jsoup`, `com.fasterxml.jackson.module:jackson-module-kotlin` (if not already transitive).
- **Env additions:** `KIMI_API_KEY`, `KIMI_API_BASE_URL`, `GEMINI_API_KEY`, optional `GEMINI_API_BASE_URL`, `GEMINI_MODEL`, `APP_SCRAPE_CRON`, `APP_LLM_PROVIDER` (default `gemini`).

## 7. Success Metrics

- A new `/scrape` command results in a persisted row and a confirmation reply within 15s on the Raspberry Pi.
- Daily run processes all active targets to completion with no silent failures (every failure produces a Telegram message).
- Zero LLM calls during the daily run (verifiable via logs / Kimi dashboard).
- A sample Cotton On-style page with a numeric price trigger fires correctly in an integration test against a static HTML fixture.

## 8. Open Questions

- Should the `<trigger>` phrase allow field references explicitly (e.g. `<price LT 59.99>`) or always be natural language that Kimi translates? Current assumption: natural language; Kimi translates.
- What happens if Kimi returns a spec the runner can't execute on day 1 (e.g., selector misses immediately)? Current assumption: the user finds out via the failure notification on the next daily run; they then delete the row in the DB.
- If the same URL is registered twice with different triggers, do we dedupe? Current assumption: no — each registration is independent.
