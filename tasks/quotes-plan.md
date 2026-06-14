# Quotes module — implementation & UI plan

Branch: `feat/quotes` · Stack: Kotlin 2.2 / Spring Boot 4 / kotlin-telegram-bot 6.2.0 / SQLite (Spring Data JDBC).
Extends the existing `happy-bot` app — no new process.

## 1. Scope & commands

| Command | Trigger | Behaviour |
|---|---|---|
| `add_quote` | reply to a message **from another human** | Persist a pointer to that message; confirm. |
| `quote` | any | Pick a random stored quote and **forward** the original message into the chat. |
| `quotes` | any | Paginated browser (inline keyboard); user pages and taps to forward one. |
| `delete_quote` | any | No-op gag: replies that nothing can be deleted. |

### Key behavioural decision — group vs. single-user allowlist
The current bot hard-filters every interaction to `telegram.ash` (`TelegramProperties.ash`). Quotes is inherently **multi-user in a group** ("reply to a message by other users", "send it to the group"). So:

- **Strictly group-only: DMs/private chats are never served.** Every command and callback first checks `chat.type ∈ {group, supergroup}`; private chats get a one-line "group chats only" notice and nothing else runs.
- Quote commands must **not** be ash-only. Gate them on **chat type (group)** + an optional **allowed chat id(s)** allowlist, not user id.
- Add `telegram.allowed-chat-ids: List<Long>` (or reuse a single `telegram.group-id`) to `TelegramProperties`. Default empty = any *group* chat. Keep `ash` for admin-only things (none here yet).
- This is the one cross-cutting change to existing code; everything else is additive.

## 2. "Forward" semantics

Telegram has two relevant primitives:

- `forwardMessage(chatId, fromChatId, messageId)` → shows the **"Forwarded from <author>"** header. This is what the user asked for ("appear as a forward").
- `copyMessage(...)` → no forward header (fallback only).

We therefore must store **`from_chat_id` + `message_id`** so we can re-forward the *original* message later. We also store a text snippet/author for the `quotes` browser previews and as a graceful fallback if the original was deleted (forward then fails → send the stored snippet with an apology).

kotlin-telegram-bot exposes `bot.forwardMessage(chatId = ChatId.fromId(...), fromChatId = ChatId.fromId(...), messageId = ...)`.

## 3. Data model

`schema.sql` — add:

```sql
CREATE TABLE IF NOT EXISTS quotes (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    chat_id         INTEGER NOT NULL,        -- group the quote belongs to (from_chat_id)
    message_id      INTEGER NOT NULL,        -- original message id, used to re-forward
    author_id       INTEGER,                 -- original author user id
    author_name     TEXT,                    -- display name snapshot (for previews)
    text_content    TEXT,                    -- snapshot of text/caption (preview + fallback)
    added_by_id     INTEGER NOT NULL,        -- who ran /add_quote
    created_at      TEXT    NOT NULL DEFAULT (datetime('now'))
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_quotes_chat_msg ON quotes (chat_id, message_id);
```

Unique `(chat_id, message_id)` makes `add_quote` idempotent (re-quoting the same message is a no-op/“already saved”).

Entity + repository (mirror the booking repo pattern):

```kotlin
// service/quotes/repository/Quote.kt
@Table("quotes")
data class Quote(
    @Id val id: Long? = null,
    val chatId: Long,
    val messageId: Long,
    val authorId: Long?,
    val authorName: String?,
    val textContent: String?,
    val addedById: Long,
    val createdAt: String,
)

// service/quotes/repository/QuoteRepository.kt
interface QuoteRepository : CrudRepository<Quote, Long> {
    fun findByChatIdAndMessageId(chatId: Long, messageId: Long): Quote?
    @Query("SELECT * FROM quotes WHERE chat_id = :chatId ORDER BY RANDOM() LIMIT 1")
    fun findRandom(chatId: Long): Quote?
    fun findByChatIdOrderByIdDesc(chatId: Long, pageable: Pageable): List<Quote>  // paging
    fun countByChatId(chatId: Long): Long
}
```

`RANDOM()` in SQL is fine at this scale (single small group). No service-side shuffling needed.

## 4. Components

```
service/quotes/
  QuoteService.kt              # business logic, transactional, no Telegram types
  repository/Quote.kt
  repository/QuoteRepository.kt
telegram/handlers/Quotes.kt    # QuotesHandler — Telegram wiring only
telegram/keyboard/Keyboard.kt  # extend existing file: quotesPageKeyboard(...)
```

`QuoteService` (pure-ish; takes primitives, returns results — unit-testable without a bot):
- `addQuote(replied: RepliedMessage, addedBy: Long): AddResult` → `Saved(id)` / `AlreadyExists` / `RejectedBotMessage` / `NoReply`.
- `randomQuote(chatId): Quote?`
- `page(chatId, offset, size): QuotePage` (items + total + hasPrev/hasNext).

`QuotesHandler` registers commands and translates Telegram <-> service:

```kotlin
fun registerCommands(d: Dispatcher) {
    d.command("add_quote")    { handleAdd(message, bot) }
    d.command("quote")        { handleRandom(message, bot) }
    d.command("quotes")       { handleBrowse(message, bot) }
    d.command("delete_quote") { handleDeleteGag(message, bot) }
    d.callbackQuery { handleCallback(callbackQuery, bot) }   // paging + forward taps
}
```

Wire into `TelegramBotService.initBot()` (the dispatch block currently left as a comment):
```kotlin
dispatch { quotesHandler.registerCommands(this) }
```

## 5. Command logic & validation

### `add_quote`
1. Require `message.replyToMessage` — else reply usage: *"Reply to a message with /add_quote to save it."*
2. Reject if the replied message is from this bot: `replyToMessage.from?.isBot == true` (and/or `id == botSelfId`). → *"I can only quote humans, not myself 🙂"*
3. Build snapshot: author id/name, `replyToMessage.text ?: caption`, `chat.id`, `replyToMessage.messageId`.
4. `QuoteService.addQuote` → upsert by `(chat_id, message_id)`. Log saved row id (per logging conventions).
5. Reply: *"Quote #<id> saved — <author>."* / *"Already in the book 📖"*.

### `quote`
1. `randomQuote(chatId)`; if null → *"No quotes yet. Reply to a message with /add_quote."*
2. `bot.forwardMessage(chatId, fromChatId = quote.chatId, messageId = quote.messageId)`.
3. On failure (original deleted / bot lost access) → send fallback: *"“<text_content>” — <author>"* and log a `warn`.

### `quotes` (browser)
- Page size 1 (cleanest for a "forward this one" flow) — each page is one quote preview + nav.
- Message body: index + author + snippet, e.g. `Quote 3/27\n<author>: "<snippet…>"`.
- Inline keyboard (see §6). Callback data encodes action + offset/id.
- Paging edits the same message (`editMessageText` + `editMessageReplyMarkup`); "Forward" forwards the original into the chat (separate message) and answers the callback.

### `delete_quote`
- Intentional gag. Always: *"Sorry — no quote can ever be deleted. They're forever. 🪦"* Persists nothing. (Document clearly so a future reader doesn't "fix" it.)

## 6. UI / UX (Telegram)

**`/add_quote` →** ✅ inline confirmation quoting the author.

**`/quote` →** the original message appears as a native *Forwarded from <author>* bubble.

**`/quotes` →** single-card browser with inline keyboard:

```
Quote 3 / 27
Alice: "we are never using kafka again"

[ ◀ Prev ]  [ 3/27 ]  [ Next ▶ ]
[        ↪ Forward to group        ]
[              ✕ Close             ]
```

- `◀ / ▶` edit the card in place (wrap or disable at ends).
- `3/27` is a no-op label (answer callback silently).
- `↪ Forward` forwards the original into the chat, then answers *"Forwarded!"*.
- `✕ Close` deletes the browser message.

Callback data format (≤64 bytes): `q:<action>:<offset>` e.g. `q:nav:3`, `q:fwd:42` (42 = quote id), `q:close`. Parse defensively; ignore stale/foreign payloads.

## 7. Edge cases
- Replied message has no text (photo/sticker/voice): still quotable — forward works on any type; `text_content` stores caption or a type tag (`[photo]`) for previews.
- Original deleted before `/quote`: forward throws → fallback snippet + `warn`.
- Concurrent `/add_quote` on same message: unique index → second is `AlreadyExists`.
- Empty book: friendly prompts everywhere.
- Privacy mode: BotFather privacy must be **disabled** so the bot can see group messages it's replying-to context. Document in README/run notes.

## 8. Testing (follow `.claude/skills/tdd`)
- `QuoteServiceTest`: add/upsert/reject-bot/no-reply, random selection, paging math (offset clamping, hasPrev/hasNext), count. Use a fake/in-memory `QuoteRepository`.
- `QuotesCallbackTest`: callback-data parse/round-trip + nav clamping.
- Handler-level: a recording fake bot asserting `forwardMessage` called with the stored `(fromChatId, messageId)`; deletion-gag asserts no repository writes.
- Reuse the `RecordingRepository`/fake patterns from the removed scrape tests as a reference for style.

## 9. Step order
1. `schema.sql` table + entity + repository (+ repo test).
2. `QuoteService` + tests.
3. `QuotesHandler` `add_quote` / `quote` (forward) + tests.
4. `TelegramProperties` chat allowlist; wire handler into `TelegramBotService`.
5. `quotes` browser: keyboard + callback handler + tests.
6. `delete_quote` gag.
7. README/run notes: disable BotFather privacy mode, set group id.

## 10. Out of scope (note for later)
Cross-chat quoting, quote search/tags, attribution editing, per-user quote limits.
