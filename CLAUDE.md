# happy-bot

A personal Telegram helper bot for Ashleigh. Kotlin + Spring Boot 4 app that polls Telegram and replies to a single allowlisted user.

## Stack
- Kotlin 2.2 on JDK 17, Spring Boot 4.0 (`spring-boot-starter-web`, `spring-boot-starter-data-jdbc`)
- SQLite via `org.xerial:sqlite-jdbc` (db at `./data/happy.db`)
- `io.github.kotlin-telegram-bot.kotlin-telegram-bot:telegram:6.2.0` (long polling)
- OkHttp (reserved for outbound HTTP)
- Gradle Kotlin DSL

## Layout
- `src/main/kotlin/com/github/airshhlay/app/`
  - `AshiesHappyBot.kt` — `@SpringBootApplication` entrypoint
  - `telegram/TelegramBotService.kt` — bot init (`@PostConstruct`), starts polling on `ApplicationReadyEvent`; `MessageHandler` filters messages by `telegram.ash` user id
  - `service/SentimentAnalysis.kt` — empty package stub
  - `controller/AssistantController.kt` — `/health`, `/ask` REST endpoints on :8080
  - `config/AppConfig.kt` — `@EnableScheduling`, `TelegramProperties(botToken, ash)`
  - `config/SqliteDialectConfig.kt` — JDBC dialect wiring for SQLite
- `src/main/resources/schema.sql` — `happy_things(id, text_content)`
- `src/main/resources/application.properties` — loads `.env`, SQLite datasource, schema init

## Config
Env vars (via `.env`, imported by `spring.config.import`):
- `TELEGRAM_BOT_TOKEN` — bot token from BotFather
- `TELEGRAM_USER_ID` — the only user id the bot responds to (single-user/admin features)
- `TELEGRAM_ALLOWED_CHAT_IDS` — comma-separated group chat ids the Quotes module is allowed in. Empty (default) = any group chat.

## Run
- Local: `./gradlew bootRun`
- Tests: `./gradlew test`
- Build jar: `./gradlew bootJar`
- Docker: `docker compose up` (image `ghcr.io/airshhlay/happy-bot:latest`, arm64, mounts `./data` and `./logs`)

## Logging conventions
- Use SLF4J (`LoggerFactory.getLogger(javaClass)`); no `println`.
- Log on all critical paths: inbound Telegram messages, command parse results, outbound replies, LLM requests (model + prompt size) and responses (size), and persistence side effects (e.g. saved row id).
- Log errors only at the top-level entrypoint of each user-facing flow (e.g. `MessageHandler.respondToAshleigh`, top of a command handler like `ScrapeCommandHandler.handle`). Inner helpers should let exceptions bubble up instead of logging + rethrowing — keeps noise low and stack traces single-sourced.
- Use parameterized logging (`logger.info("x={}", x)`), not string concatenation. Pass the `Throwable` as the last argument to `logger.error`.
- Prefer `info` for normal flow, `warn` for recoverable issues (bad user input, retries), `error` for unexpected failures with a stack trace.
- Don't log secrets (bot token, API keys) or full LLM prompts/responses by default — log sizes/identifiers instead.

## Notes
- Only one user is allowed to interact — hardcoded filter by `telegram.ash`.
- Currently replies "hello" to any text; real handlers go in `MessageHandler.respondToAshleigh`.
- `SentimentAnalysis.kt` is an empty placeholder for a planned feature.
- Deployment target is a Raspberry Pi (arm64 image in compose).

### Quotes module
- Commands: `/add_quote` (reply to a human's message to save it), `/quote` (forward a random saved quote), `/quotes` (paginated inline-keyboard browser), `/delete_quote` (intentional gag — never deletes anything; quotes are forever).
- **Group-only by design**: private chats get a "group chats only" notice and nothing runs. Gated on chat type + the `telegram.allowed-chat-ids` allowlist, *not* `telegram.ash`.
- **BotFather privacy mode must be DISABLED** (`/setprivacy` → Disable) so the bot can see the replied-to message in groups. Without this, `/add_quote` has no reply context.
- Quotes are re-forwarded from the stored `(chat_id, message_id)`, so the original message must still exist; if it was deleted the bot falls back to the stored text snapshot.
