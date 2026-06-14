package com.github.airshhlay.app.service.quotes.repository

import org.springframework.data.domain.Pageable
import org.springframework.data.jdbc.repository.query.Query
import org.springframework.data.repository.CrudRepository

interface QuoteRepository : CrudRepository<Quote, Long> {

    /** Used to make add_quote idempotent via the unique (chat_id, message_id) index. */
    fun findByChatIdAndMessageId(chatId: Long, messageId: Long): Quote?

    /** Random pick for /quote. RANDOM() is fine at this scale (single small group). */
    @Query("SELECT * FROM quotes WHERE chat_id = :chatId ORDER BY RANDOM() LIMIT 1")
    fun findRandom(chatId: Long): Quote?

    /** Paging for the /quotes browser (newest first). */
    fun findByChatIdOrderByIdDesc(chatId: Long, pageable: Pageable): List<Quote>

    fun countByChatId(chatId: Long): Long
}
