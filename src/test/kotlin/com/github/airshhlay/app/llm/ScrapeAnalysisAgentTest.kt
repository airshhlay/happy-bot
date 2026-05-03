package com.github.airshhlay.app.llm

import com.github.airshhlay.app.service.scrape.LiteralKind
import com.github.airshhlay.app.service.scrape.Operator
import com.github.airshhlay.app.service.scrape.Transform
import com.github.airshhlay.app.service.scrape.Value
import com.github.airshhlay.app.service.scrape.llm.LlmClient
import com.github.airshhlay.app.service.scrape.llm.ScrapeAnalysisAgent
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrapeAnalysisAgentTest {

    private val rawHtml = """
        <html><body><span class="price">59.99</span></body></html>
    """.trimIndent()

    @Test
    fun `parses canned LLM response into AnalysisResult`() {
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
        val llm = FakeLlmClient(cannedJson)
        val agent = ScrapeAnalysisAgent(llm, htmlFetcher = { _ -> rawHtml })

        val result = agent.analyse("https://example.com/item", "price drops below 59.99")

        val price = result.spec.fields["price"]!!
        assertEquals(".price", price.selector)
        assertEquals(Transform.NUMBER, price.transform)
        assertEquals(Operator.LT, result.trigger.operator)
        assertEquals(Value.FieldRef("price"), result.trigger.left)
        assertEquals(Value.Literal(LiteralKind.NUMBER, "59.99"), result.trigger.right)
    }

    @Test
    fun `malformed LLM JSON throws clear error`() {
        val llm = FakeLlmClient("{not valid json")
        val agent = ScrapeAnalysisAgent(llm, htmlFetcher = { _ -> rawHtml })
        val ex = assertThrows<IllegalArgumentException> {
            agent.analyse("https://example.com", "anything")
        }
        assertTrue(ex.message!!.contains("LLM"), "expected LLM in message, got: ${ex.message}")
    }

    @Test
    fun `trims script and style from HTML before sending to LLM`() {
        val dirty = """
            <html><head><style>.x{color:red}</style></head>
            <body><script>alert(1)</script>
            <span class="price">59.99</span></body></html>
        """.trimIndent()
        val llm = FakeLlmClient(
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
        val agent = ScrapeAnalysisAgent(llm, htmlFetcher = { _ -> dirty })
        agent.analyse("https://example.com", "whatever")
        val sent = llm.lastUserPrompt!!
        assertTrue(!sent.contains("<script"), "script not stripped: $sent")
        assertTrue(!sent.contains("<style"), "style not stripped: $sent")
        assertTrue(sent.contains("59.99"), "content missing: $sent")
    }

    private class FakeLlmClient(private val response: String) : LlmClient {
        var lastUserPrompt: String? = null
        override fun complete(systemPrompt: String, userPrompt: String): String {
            lastUserPrompt = userPrompt
            return response
        }
    }
}