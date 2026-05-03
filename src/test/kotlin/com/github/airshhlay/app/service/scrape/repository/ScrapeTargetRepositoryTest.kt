package com.github.airshhlay.app.service.scrape.repository

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.TestPropertySource
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@SpringBootTest
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:sqlite::memory:",
        "telegram.bot-token=test-token",
        "telegram.ash=1",
    ]
)
class ScrapeTargetRepositoryTest {

    @Autowired
    lateinit var repository: ScrapeTargetRepository

    @Test
    fun `saves and retrieves a scrape target with all fields`() {
        val now = Instant.parse("2026-04-19T09:00:00Z").toString()
        val target = ScrapeTarget(
            id = null,
            name = "cotton on shorts",
            url = "https://cottonon.com/shorts",
            scrapeDetails = """{"fields":{}}""",
            triggerCondition = """{"left":{"type":"FieldRef","name":"price"}}""",
            isActive = 1,
            createdAt = now,
            updatedAt = now,
        )

        val saved = repository.save(target)
        assertNotNull(saved.id)

        val loaded = repository.findById(saved.id!!).orElseThrow()
        assertEquals("cotton on shorts", loaded.name)
        assertEquals("https://cottonon.com/shorts", loaded.url)
        assertEquals("""{"fields":{}}""", loaded.scrapeDetails)
        assertEquals("""{"left":{"type":"FieldRef","name":"price"}}""", loaded.triggerCondition)
        assertEquals(1, loaded.isActive)
        assertEquals(now, loaded.createdAt)
        assertEquals(now, loaded.updatedAt)
    }
}