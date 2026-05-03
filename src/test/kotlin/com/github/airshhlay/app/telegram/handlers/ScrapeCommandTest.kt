package com.github.airshhlay.app.telegram.handlers

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.service.scrape.llm.AnalysisResult
import com.github.airshhlay.app.service.scrape.llm.ScrapeAnalyser
import com.github.airshhlay.app.service.scrape.repository.ScrapeTarget
import com.github.airshhlay.app.service.scrape.repository.ScrapeTargetRepository
import com.github.airshhlay.app.service.scrape.FieldSpec
import com.github.airshhlay.app.service.scrape.LiteralKind
import com.github.airshhlay.app.service.scrape.Operator
import com.github.airshhlay.app.service.scrape.ScrapeSpec
import com.github.airshhlay.app.service.scrape.Transform
import com.github.airshhlay.app.service.scrape.TriggerCondition
import com.github.airshhlay.app.service.scrape.Value
import org.junit.jupiter.api.Test
import java.util.Optional
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

class ScrapeCommandTest {

    private val wellFormed =
        "/scrape <Cotton On tee> <https://example.com/item> " +
            "<the price is currently \$59.99, alert when it drops below \$50>"

    private val sampleResult = AnalysisResult(
        spec = ScrapeSpec(mapOf("price" to FieldSpec(".price", transform = Transform.NUMBER))),
        trigger = TriggerCondition(
            left = Value.FieldRef("price"),
            operator = Operator.LT,
            right = Value.Literal(LiteralKind.NUMBER, "50"),
        ),
    )

    @Test
    fun `parses well-formed scrape command`() {
        val parsed = ScrapeHandler.parse(wellFormed)
        assertIs<ParseResult.Ok>(parsed)
        assertEquals("Cotton On tee", parsed.name)
        assertEquals("https://example.com/item", parsed.url)
        assertEquals(
            "the price is currently \$59.99, alert when it drops below \$50",
            parsed.trigger,
        )
    }

    @Test
    fun `success persists active row and replies with confirmation`() {
        val repo = RecordingRepository()
        val handler = newHandler(analyse = { _, _ -> sampleResult }, repo = repo)

        val reply = handler.processScrapeInstructions(wellFormed)

        assertEquals(1, repo.saved.size, "row should be persisted")
        val row = repo.saved.single()
        assertEquals("Cotton On tee", row.name)
        assertEquals("https://example.com/item", row.url)
        assertEquals(1, row.isActive)
        assertTrue(row.scrapeDetails.contains(".price"), "spec JSON missing selector: ${row.scrapeDetails}")
        assertTrue(row.triggerCondition.contains("\"operator\""), "trigger JSON malformed: ${row.triggerCondition}")
        assertEquals("Registered job #${row.id} \"Cotton On tee\". I'll check daily.", reply)
    }

    @Test
    fun `analyse failure replies with error and does not persist`() {
        val repo = RecordingRepository()
        val handler = newHandler(
            analyse = { _, _ -> throw RuntimeException("HTTP 503 from example.com") },
            repo = repo,
        )
        val reply = handler.processScrapeInstructions(wellFormed)
        assertEquals(0, repo.saved.size, "no row should be persisted on failure")
        assertEquals("Sorry, I couldn't analyse that page: HTTP 503 from example.com", reply)
    }

    @Test
    fun `malformed input replies with usage help including anchor example`() {
        val handler = newHandler(analyse = { _, _ -> fail("should not be called") })
        val reply = handler.processScrapeInstructions("/scrape not the right format")
        assertTrue(reply.contains("<name>"), "usage should show angle-bracket format: $reply")
        assertTrue(reply.contains("<url>"), "usage should show url slot: $reply")
        assertTrue(reply.contains("<trigger>"), "usage should show trigger slot: $reply")
        assertTrue(
            reply.contains("currently") && reply.contains("alert when"),
            "usage should teach the anchor convention: $reply",
        )
    }

    private fun newHandler(
        analyse: (String, String) -> AnalysisResult,
        repo: ScrapeTargetRepository = RecordingRepository(),
    ) = ScrapeHandler(
        ScrapeAnalyser { url, trigger -> analyse(url, trigger) },
        repo,
        TelegramProperties(botToken = "", ash = 0L),
    )

    private class RecordingRepository : ScrapeTargetRepository {
        val saved = mutableListOf<ScrapeTarget>()
        override fun <S : ScrapeTarget> save(entity: S): S {
            val withId = if (entity.id == null) entity.copy(id = (saved.size + 1).toLong()) else entity
            saved += withId
            @Suppress("UNCHECKED_CAST")
            return withId as S
        }
        override fun <S : ScrapeTarget> saveAll(entities: Iterable<S>): Iterable<S> =
            entities.map { save(it) }
        override fun findById(id: Long) = Optional.ofNullable(saved.firstOrNull { it.id == id })
        override fun existsById(id: Long) = saved.any { it.id == id }
        override fun findAll(): Iterable<ScrapeTarget> = saved.toList()
        override fun findAllById(ids: Iterable<Long>): Iterable<ScrapeTarget> {
            val s = ids.toSet(); return saved.filter { it.id in s }
        }
        override fun count() = saved.size.toLong()
        override fun deleteById(id: Long) { saved.removeAll { it.id == id } }
        override fun delete(entity: ScrapeTarget) { saved.remove(entity) }
        override fun deleteAllById(ids: Iterable<Long>) {
            val s = ids.toSet(); saved.removeAll { it.id in s }
        }
        override fun deleteAll(entities: Iterable<ScrapeTarget>) { saved.removeAll(entities.toSet()) }
        override fun deleteAll() { saved.clear() }
    }
}
