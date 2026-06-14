package com.github.airshhlay.app.telegram.handlers

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.service.quotes.FakeQuoteRepository
import com.github.airshhlay.app.service.quotes.QuoteService
import com.github.airshhlay.app.service.quotes.RepliedMessage
import com.github.kotlintelegrambot.entities.CallbackQuery
import com.github.kotlintelegrambot.entities.Chat
import com.github.kotlintelegrambot.entities.InlineKeyboardMarkup
import com.github.kotlintelegrambot.entities.Message
import com.github.kotlintelegrambot.entities.User
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** Records every gateway call so handler behaviour can be asserted without a real bot. */
class RecordingBot(private val forwardSucceeds: Boolean = true) : BotGateway {
    data class Forward(val chatId: Long, val fromChatId: Long, val messageId: Long)

    val messages = mutableListOf<Pair<Long, String>>()
    val forwards = mutableListOf<Forward>()
    val cards = mutableListOf<Pair<Long, String>>()
    val edits = mutableListOf<Triple<Long, Long, String>>()
    val deletes = mutableListOf<Pair<Long, Long>>()
    val answers = mutableListOf<Pair<String, String?>>()

    override fun sendMessage(chatId: Long, text: String): Boolean {
        messages += chatId to text; return true
    }

    override fun forwardMessage(chatId: Long, fromChatId: Long, messageId: Long): Boolean {
        forwards += Forward(chatId, fromChatId, messageId); return forwardSucceeds
    }

    override fun sendCard(chatId: Long, text: String, markup: InlineKeyboardMarkup): Boolean {
        cards += chatId to text; return true
    }

    override fun editCard(chatId: Long, messageId: Long, text: String, markup: InlineKeyboardMarkup): Boolean {
        edits += Triple(chatId, messageId, text); return true
    }

    override fun deleteMessage(chatId: Long, messageId: Long): Boolean {
        deletes += chatId to messageId; return true
    }

    override fun answerCallback(callbackId: String, text: String?) {
        answers += callbackId to text
    }
}

class QuotesHandlerTest {

    private val chatId = 555L
    private val repo = FakeQuoteRepository()
    private val service = QuoteService(repo) { Instant.parse("2026-01-01T00:00:00Z") }
    private val handler = QuotesHandler(TelegramProperties(), service)

    private fun user(id: Long, isBot: Boolean = false) =
        User(id = id, isBot = isBot, firstName = "Alice")

    private fun chat() = Chat(id = chatId, type = "group")

    private fun message(from: User? = user(1L), reply: Message? = null) =
        Message(messageId = 100L, from = from, date = 0, chat = chat(), replyToMessage = reply)

    private fun repliedMsg(messageId: Long = 42L, from: User? = user(99L)) =
        Message(messageId = messageId, from = from, date = 0, chat = chat(), text = "we are never using kafka again")

    @Test
    fun `add_quote with no reply prompts the user and saves nothing`() {
        val bot = RecordingBot()
        handler.handleAdd(message(reply = null), bot)
        assertEquals(0, repo.count().toInt())
        assertTrue(bot.messages.single().second.contains("Reply to a message"))
    }

    @Test
    fun `add_quote on a bot message is rejected`() {
        val bot = RecordingBot()
        handler.handleAdd(message(reply = repliedMsg(from = user(7L, isBot = true))), bot)
        assertEquals(0, repo.count().toInt())
        assertTrue(bot.messages.single().second.contains("humans"))
    }

    @Test
    fun `add_quote saves and confirms with the new id`() {
        val bot = RecordingBot()
        handler.handleAdd(message(reply = repliedMsg(messageId = 42L)), bot)
        assertEquals(1, repo.count().toInt())
        assertTrue(bot.messages.single().second.contains("saved"))
    }

    @Test
    fun `quote forwards the stored original message`() {
        seed(messageId = 42L)
        val bot = RecordingBot()
        handler.handleRandom(message(), bot)

        val fwd = bot.forwards.single()
        assertEquals(chatId, fwd.chatId)
        assertEquals(chatId, fwd.fromChatId)
        assertEquals(42L, fwd.messageId)
        assertTrue(bot.messages.isEmpty(), "successful forward should not send a fallback")
    }

    @Test
    fun `quote falls back to the stored snippet when forwarding fails`() {
        seed(messageId = 42L)
        val bot = RecordingBot(forwardSucceeds = false)
        handler.handleRandom(message(), bot)

        assertEquals(1, bot.forwards.size)
        assertTrue(bot.messages.single().second.contains("kafka"), "fallback should use stored snippet")
    }

    @Test
    fun `quote on empty book prompts instead of forwarding`() {
        val bot = RecordingBot()
        handler.handleRandom(message(), bot)
        assertTrue(bot.forwards.isEmpty())
        assertTrue(bot.messages.single().second.contains("No quotes yet"))
    }

    @Test
    fun `delete_quote is a no-op gag that never writes`() {
        seed(messageId = 1L)
        val before = repo.count()
        val bot = RecordingBot()
        handler.handleDeleteGag(message(), bot)
        assertEquals(before, repo.count())
        assertEquals(0, bot.deletes.size, "gag must not delete anything")
        assertTrue(bot.messages.single().second.contains("forever"))
    }

    @Test
    fun `callback nav edits the card in place`() {
        seed(messageId = 1L)
        seed(messageId = 2L)
        val bot = RecordingBot()
        handler.handleCallback(callback("q:nav:1"), bot)
        assertEquals(1, bot.edits.size)
        assertEquals(1, bot.answers.size)
    }

    @Test
    fun `callback forward forwards the original and answers`() {
        val id = seed(messageId = 42L)
        val bot = RecordingBot()
        handler.handleCallback(callback("q:fwd:$id"), bot)
        assertEquals(42L, bot.forwards.single().messageId)
        assertEquals("Forwarded!", bot.answers.single().second)
    }

    @Test
    fun `callback close deletes the browser card`() {
        val bot = RecordingBot()
        handler.handleCallback(callback("q:close"), bot)
        assertEquals(1, bot.deletes.size)
    }

    @Test
    fun `foreign callback payloads are ignored`() {
        val bot = RecordingBot()
        handler.handleCallback(callback("booking:cancel:1"), bot)
        assertTrue(bot.answers.isEmpty())
        assertTrue(bot.edits.isEmpty())
        assertTrue(bot.forwards.isEmpty())
    }

    @Test
    fun `chat allowlist blocks disallowed chats`() {
        val restricted = QuotesHandler(TelegramProperties(allowedChatIds = listOf(999L)), service)
        val bot = RecordingBot()
        restricted.handleAdd(message(reply = repliedMsg()), bot)
        assertFalse(restricted.isChatAllowed(chatId))
        assertTrue(bot.messages.isEmpty(), "blocked chat gets no reply")
    }

    @Test
    fun `add_quote in a DM is rejected with group-only notice and saves nothing`() {
        val dm = Message(messageId = 100L, from = user(1L), date = 0, chat = Chat(id = 1L, type = "private"),
            replyToMessage = repliedMsg())
        val bot = RecordingBot()
        handler.handleAdd(dm, bot)
        assertEquals(0, repo.count().toInt())
        assertTrue(bot.messages.single().second.contains("group chats"))
    }

    @Test
    fun `quote in a DM does not forward`() {
        seed(messageId = 42L)
        val dm = Message(messageId = 100L, from = user(1L), date = 0, chat = Chat(id = 1L, type = "private"))
        val bot = RecordingBot()
        handler.handleRandom(dm, bot)
        assertTrue(bot.forwards.isEmpty(), "DMs must never forward quotes")
        assertTrue(bot.messages.single().second.contains("group chats"))
    }

    // --- helpers ---

    private fun seed(messageId: Long): Long {
        val result = service.addQuote(
            RepliedMessage(
                chatId = chatId,
                messageId = messageId,
                authorId = 99L,
                authorName = "Alice",
                authorIsBot = false,
                textContent = "we are never using kafka again",
            ),
            addedBy = 1L,
        )
        return (result as com.github.airshhlay.app.service.quotes.AddResult.Saved).quote.id!!
    }

    private fun callback(data: String) = CallbackQuery(
        id = "cb-1",
        from = user(1L),
        message = Message(messageId = 200L, from = user(1L), date = 0, chat = chat()),
        data = data,
        chatInstance = "ci-1",
    )
}
