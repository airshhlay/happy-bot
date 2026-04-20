package com.github.airshhlay.app.llm

import com.github.airshhlay.app.scrape.LiteralKind
import com.github.airshhlay.app.scrape.Operator
import com.github.airshhlay.app.scrape.Transform
import com.github.airshhlay.app.scrape.Value
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrapeAnalysisAgentTest {

    private val rawHtml = """
        <html><body><span class="price">59.99</span></body></html>
    """.trimIndent()

    @Test
    fun `parses canned Kimi response into AnalysisResult`() {
        val cannedJson = """
            {
              "spec": {
                "fields": {
                  "price": {
                    "selector": ".price",
                    "attribute": null,
                    "regex": null,
                    "transform": "NUMBER"
                  }
                }
              },
              "trigger": {
                "left": { "type": "FieldRef", "name": "price" },
                "operator": "LT",
                "right": { "type": "Literal", "kind": "NUMBER", "value": "59.99" }
              }
            }
        """.trimIndent()
        val kimi = FakeKimiClient(cannedJson)
        val agent = ScrapeAnalysisAgent(kimi, htmlFetcher = { _ -> rawHtml })

        val result = agent.analyse("https://example.com/item", "price drops below 59.99")

        val price = result.spec.fields["price"]!!
        assertEquals(".price", price.selector)
        assertEquals(Transform.NUMBER, price.transform)
        assertEquals(Operator.LT, result.trigger.operator)
        assertEquals(Value.FieldRef("price"), result.trigger.left)
        assertEquals(Value.Literal(LiteralKind.NUMBER, "59.99"), result.trigger.right)
    }

    @Test
    fun `malformed Kimi JSON throws clear error`() {
        val kimi = FakeKimiClient("{not valid json")
        val agent = ScrapeAnalysisAgent(kimi, htmlFetcher = { _ -> rawHtml })
        val ex = assertThrows<IllegalArgumentException> {
            agent.analyse("https://example.com", "anything")
        }
        assertTrue(ex.message!!.contains("Kimi"), "expected Kimi in message, got: ${ex.message}")
    }

    @Test
    fun `trims script and style from HTML before sending to Kimi`() {
        val dirty = """
            <html><head><style>.x{color:red}</style></head>
            <body><script>alert(1)</script>
            <span class="price">59.99</span></body></html>
        """.trimIndent()
        val kimi = FakeKimiClient(
            """
            {
              "spec": { "fields": {} },
              "trigger": {
                "left": { "type": "Literal", "kind": "NUMBER", "value": "1" },
                "operator": "EQ",
                "right": { "type": "Literal", "kind": "NUMBER", "value": "1" }
              }
            }
            """.trimIndent()
        )
        val agent = ScrapeAnalysisAgent(kimi, htmlFetcher = { _ -> dirty })
        agent.analyse("https://example.com", "whatever")
        val sent = kimi.lastUserPrompt!!
        assertTrue(!sent.contains("<script"), "script not stripped: $sent")
        assertTrue(!sent.contains("<style"), "style not stripped: $sent")
        assertTrue(sent.contains("59.99"), "content missing: $sent")
    }

    private class FakeKimiClient(private val response: String) : KimiClient {
        var lastUserPrompt: String? = null
        override fun complete(systemPrompt: String, userPrompt: String): String {
            lastUserPrompt = userPrompt
            return response
        }
    }
}