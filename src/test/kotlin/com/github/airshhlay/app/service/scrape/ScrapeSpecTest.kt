package com.github.airshhlay.app.service.scrape

import com.github.airshhlay.app.util.objectMapper
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ScrapeSpecTest {

    @Test
    fun `ScrapeSpec round-trips through Jackson`() {
        val spec = ScrapeSpec(
            fields = mapOf(
                "price" to FieldSpec(
                    selector = ".price",
                    attribute = null,
                    regex = """[\d.]+""",
                    transform = Transform.NUMBER,
                ),
                "title" to FieldSpec(
                    selector = "h1",
                    attribute = "data-title",
                    regex = null,
                    transform = Transform.TRIM,
                ),
            ),
        )

        val json = objectMapper.writeValueAsString(spec)
        val parsed = objectMapper.readValue(json, ScrapeSpec::class.java)

        assertEquals(spec, parsed)
    }
}
