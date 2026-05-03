package com.github.airshhlay.app.service.scrape

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import kotlin.test.assertEquals

class ScrapeRunnerTest {

    private val html = """
        <html><body>
          <h1 data-title="Clean Title">  Padded Title  </h1>
          <span class="price">Now $59.99 only</span>
          <a id="buy" href="https://example.com/buy">Buy</a>
        </body></html>
    """.trimIndent()

    private fun runnerWith(doc: Document) = ScrapeRunner(fetcher = { doc })

    @Test
    fun `extracts element text by selector`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(fields = mapOf("title" to FieldSpec(selector = "h1")))

        val result = runnerWith(doc).run("http://x", spec)

        assertEquals("Padded Title", result["title"])
    }

    @Test
    fun `extracts attribute value when attribute is set`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(fields = mapOf("link" to FieldSpec(selector = "#buy", attribute = "href")))

        val result = runnerWith(doc).run("http://x", spec)

        assertEquals("https://example.com/buy", result["link"])
    }

    @Test
    fun `applies regex to capture substring`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(fields = mapOf("price" to FieldSpec(selector = ".price", regex = """[\d.]+""")))

        val result = runnerWith(doc).run("http://x", spec)

        assertEquals("59.99", result["price"])
    }

    @Test
    fun `NUMBER transform parses to Double`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(
            fields = mapOf(
                "price" to FieldSpec(selector = ".price", regex = """[\d.]+""", transform = Transform.NUMBER)
            )
        )

        val result = runnerWith(doc).run("http://x", spec)

        assertEquals(59.99, result["price"])
    }

    @Test
    fun `TRIM transform strips whitespace from attribute`() {
        val doc = Jsoup.parse("""<p id="x" data-raw="  hello  ">ignore</p>""")
        val spec = ScrapeSpec(
            fields = mapOf(
                "greeting" to FieldSpec(selector = "#x", attribute = "data-raw", transform = Transform.TRIM)
            )
        )

        val result = runnerWith(doc).run("http://x", spec)

        assertEquals("hello", result["greeting"])
    }

    @Test
    fun `throws ScrapeException when selector matches nothing`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(fields = mapOf("missing" to FieldSpec(selector = ".nope")))

        assertThrows<ScrapeException> { runnerWith(doc).run("http://x", spec) }
    }

    @Test
    fun `throws ScrapeException when fetch fails`() {
        val runner = ScrapeRunner(fetcher = { throw IOException("boom") })
        val spec = ScrapeSpec(fields = mapOf("title" to FieldSpec(selector = "h1")))

        assertThrows<ScrapeException> { runner.run("http://x", spec) }
    }

    @Test
    fun `throws ScrapeException when regex does not match`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(
            fields = mapOf(
                "price" to FieldSpec(selector = "h1", regex = """\d+""")
            )
        )

        assertThrows<ScrapeException> { runnerWith(doc).run("http://x", spec) }
    }

    @Test
    fun `throws ScrapeException when NUMBER transform fails`() {
        val doc = Jsoup.parse(html)
        val spec = ScrapeSpec(
            fields = mapOf(
                "title" to FieldSpec(selector = "h1", transform = Transform.NUMBER)
            )
        )

        assertThrows<ScrapeException> { runnerWith(doc).run("http://x", spec) }
    }
}
