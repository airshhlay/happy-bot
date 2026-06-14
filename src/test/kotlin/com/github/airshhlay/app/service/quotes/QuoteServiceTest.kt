package com.github.airshhlay.app.service.quotes

import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class QuoteServiceTest {

    private val repo = FakeQuoteRepository()
    private val service = QuoteService(repo) { Instant.parse("2026-01-01T00:00:00Z") }

    private fun replied(chatId: Long = 1L, messageId: Long = 10L, isBot: Boolean = false) =
        RepliedMessage(
            chatId = chatId,
            messageId = messageId,
            authorId = 99L,
            authorName = "Alice",
            authorIsBot = isBot,
            textContent = "we are never using kafka again",
        )

    @Test
    fun `addQuote with no reply returns NoReply and writes nothing`() {
        val result = service.addQuote(null, addedBy = 5L)
        assertTrue(result is AddResult.NoReply)
        assertEquals(0, repo.saveCount)
    }

    @Test
    fun `addQuote rejects bot messages`() {
        val result = service.addQuote(replied(isBot = true), addedBy = 5L)
        assertTrue(result is AddResult.RejectedBotMessage)
        assertEquals(0, repo.saveCount)
    }

    @Test
    fun `addQuote saves a new quote`() {
        val result = service.addQuote(replied(), addedBy = 5L)
        assertTrue(result is AddResult.Saved)
        assertEquals("Alice", (result as AddResult.Saved).quote.authorName)
        assertEquals(1, repo.count().toInt())
    }

    @Test
    fun `addQuote is idempotent by chat and message id`() {
        service.addQuote(replied(), addedBy = 5L)
        val again = service.addQuote(replied(), addedBy = 7L)
        assertTrue(again is AddResult.AlreadyExists)
        assertEquals(1, repo.count().toInt(), "duplicate must not create a second row")
    }

    @Test
    fun `randomQuote returns null on empty book and a stored quote otherwise`() {
        assertNull(service.randomQuote(1L))
        service.addQuote(replied(), addedBy = 5L)
        assertEquals(10L, service.randomQuote(1L)?.messageId)
    }

    @Test
    fun `page clamps offset into bounds and reports nav flags`() {
        repeat(3) { i -> service.addQuote(replied(messageId = (i + 1).toLong()), addedBy = 5L) }

        val first = service.page(1L, 0)
        assertEquals(3, first.total)
        assertEquals(0, first.offset)
        assertFalse(first.hasPrev)
        assertTrue(first.hasNext)

        val last = service.page(1L, 99) // out of range -> clamped to last index
        assertEquals(2, last.offset)
        assertTrue(last.hasPrev)
        assertFalse(last.hasNext)

        val negative = service.page(1L, -5) // clamped to 0
        assertEquals(0, negative.offset)
    }

    @Test
    fun `page on empty book returns null item`() {
        val page = service.page(1L, 0)
        assertEquals(0, page.total)
        assertNull(page.item)
        assertFalse(page.hasPrev)
        assertFalse(page.hasNext)
    }

    @Test
    fun `count is scoped per chat`() {
        service.addQuote(replied(chatId = 1L, messageId = 1L), addedBy = 5L)
        service.addQuote(replied(chatId = 2L, messageId = 1L), addedBy = 5L)
        assertEquals(1, service.page(1L, 0).total)
        assertEquals(1, service.page(2L, 0).total)
    }
}
