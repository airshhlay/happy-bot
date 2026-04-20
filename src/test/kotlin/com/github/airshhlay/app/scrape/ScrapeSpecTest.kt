package com.github.airshhlay.app.scrape

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ScrapeSpecTest {

    private val mapper = jacksonObjectMapper()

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

        val json = mapper.writeValueAsString(spec)
        val parsed = mapper.readValue(json, ScrapeSpec::class.java)

        assertEquals(spec, parsed)
    }
}
