package com.github.airshhlay.app.service.quotes

import com.github.airshhlay.app.service.quotes.repository.Quote
import com.github.airshhlay.app.service.quotes.repository.QuoteRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Snapshot of the message a user replied to with /add_quote. Plain primitives so the
 * service stays free of Telegram types and is unit-testable without a bot.
 */
data class RepliedMessage(
    val chatId: Long,
    val messageId: Long,
    val authorId: Long?,
    val authorName: String?,
    val authorIsBot: Boolean,
    val textContent: String?,
)

/** Result of attempting to add a quote. */
sealed interface AddResult {
    data class Saved(val quote: Quote) : AddResult
    data class AlreadyExists(val quote: Quote) : AddResult
    data object RejectedBotMessage : AddResult
    data object NoReply : AddResult
}

/**
 * One page of the /quotes browser. Page size is fixed to 1 card; [offset] is a quote index
 * within [total]. [item] is null only when the book is empty.
 */
data class QuotePage(
    val item: Quote?,
    val offset: Int,
    val total: Int,
) {
    val hasPrev: Boolean get() = offset > 0
    val hasNext: Boolean get() = offset < total - 1
}

@Component
class QuoteService(
    private val quotes: QuoteRepository,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Clock seam for tests; defaults to wall-clock time. */
    private var clock: () -> Instant = Instant::now

    /** Test-only constructor allowing a fixed clock. */
    constructor(quotes: QuoteRepository, clock: () -> Instant) : this(quotes) {
        this.clock = clock
    }

    /**
     * Upsert-by-(chatId, messageId): re-quoting the same message is a no-op that reports
     * [AddResult.AlreadyExists]. A null [replied] means the command had no reply.
     */
    @Transactional
    fun addQuote(replied: RepliedMessage?, addedBy: Long): AddResult {
        if (replied == null) return AddResult.NoReply
        if (replied.authorIsBot) return AddResult.RejectedBotMessage

        val existing = quotes.findByChatIdAndMessageId(replied.chatId, replied.messageId)
        if (existing != null) return AddResult.AlreadyExists(existing)

        val saved = quotes.save(
            Quote(
                chatId = replied.chatId,
                messageId = replied.messageId,
                authorId = replied.authorId,
                authorName = replied.authorName,
                textContent = replied.textContent,
                addedById = addedBy,
                createdAt = clock().toString(),
            )
        )
        logger.info("Saved quote id={} chatId={} messageId={}", saved.id, saved.chatId, saved.messageId)
        return AddResult.Saved(saved)
    }

    fun randomQuote(chatId: Long): Quote? = quotes.findRandom(chatId)

    /**
     * One-card page. [offset] is clamped into `[0, total-1]` so stale/foreign callback data
     * can never page out of bounds; an empty book yields a null item at offset 0.
     */
    fun page(chatId: Long, offset: Int): QuotePage {
        val total = quotes.countByChatId(chatId).toInt()
        if (total == 0) return QuotePage(item = null, offset = 0, total = 0)
        val clamped = offset.coerceIn(0, total - 1)
        val item = quotes.findByChatIdOrderByIdDesc(chatId, PageRequest.of(clamped, 1)).firstOrNull()
        return QuotePage(item = item, offset = clamped, total = total)
    }

    fun byId(id: Long): Quote? = quotes.findById(id).orElse(null)
}
