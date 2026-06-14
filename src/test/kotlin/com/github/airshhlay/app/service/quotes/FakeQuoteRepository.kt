package com.github.airshhlay.app.service.quotes

import com.github.airshhlay.app.service.quotes.repository.Quote
import com.github.airshhlay.app.service.quotes.repository.QuoteRepository
import org.springframework.data.domain.Pageable
import java.util.Optional

/**
 * In-memory [QuoteRepository] for unit tests. Mirrors the relevant Spring Data semantics:
 * auto-increment ids, save-with-id = upsert, newest-first paging.
 */
class FakeQuoteRepository : QuoteRepository {
    val store = LinkedHashMap<Long, Quote>()
    private var seq = 0L
    var saveCount = 0
        private set

    override fun findByChatIdAndMessageId(chatId: Long, messageId: Long): Quote? =
        store.values.firstOrNull { it.chatId == chatId && it.messageId == messageId }

    override fun findRandom(chatId: Long): Quote? =
        store.values.filter { it.chatId == chatId }.randomOrNull()

    override fun findByChatIdOrderByIdDesc(chatId: Long, pageable: Pageable): List<Quote> {
        val sorted = store.values.filter { it.chatId == chatId }.sortedByDescending { it.id }
        val from = (pageable.pageNumber * pageable.pageSize).coerceAtMost(sorted.size)
        val to = (from + pageable.pageSize).coerceAtMost(sorted.size)
        return sorted.subList(from, to)
    }

    override fun countByChatId(chatId: Long): Long =
        store.values.count { it.chatId == chatId }.toLong()

    override fun <S : Quote> save(entity: S): S {
        saveCount++
        @Suppress("UNCHECKED_CAST")
        val withId = (if (entity.id == null) entity.copy(id = ++seq) else entity) as S
        store[withId.id!!] = withId
        return withId
    }

    override fun findById(id: Long): Optional<Quote> = Optional.ofNullable(store[id])

    // ---- unused CrudRepository surface ----
    override fun <S : Quote> saveAll(entities: Iterable<S>): Iterable<S> = entities.map { save(it) }
    override fun existsById(id: Long): Boolean = store.containsKey(id)
    override fun findAll(): Iterable<Quote> = store.values.toList()
    override fun findAllById(ids: Iterable<Long>): Iterable<Quote> = ids.mapNotNull { store[it] }
    override fun count(): Long = store.size.toLong()
    override fun deleteById(id: Long) { store.remove(id) }
    override fun delete(entity: Quote) { entity.id?.let { store.remove(it) } }
    override fun deleteAllById(ids: Iterable<Long>) { ids.forEach { store.remove(it) } }
    override fun deleteAll(entities: Iterable<Quote>) { entities.forEach { delete(it) } }
    override fun deleteAll() { store.clear() }
}
