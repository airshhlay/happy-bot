package com.github.airshhlay.app.service.scrape.llm

import com.github.airshhlay.app.service.scrape.ScrapeSpec
import com.github.airshhlay.app.service.scrape.TriggerCondition
import com.github.airshhlay.app.util.objectMapper
import org.jsoup.Jsoup
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

data class AnalysisResult(val spec: ScrapeSpec, val trigger: TriggerCondition)

fun interface ScrapeAnalyser {
    fun analyse(url: String, triggerPhrase: String): AnalysisResult
}

private data class LlmAnalysisPayload(val spec: ScrapeSpec, val trigger: TriggerCondition)

@Component
class ScrapeAnalysisAgent(
    @Qualifier("llmClient") private val llm: LlmClient,
    private val htmlFetcher: (String) -> String = { url -> Jsoup.connect(url).get().html() },
) : ScrapeAnalyser {
    override fun analyse(url: String, triggerPhrase: String): AnalysisResult {
        val html = htmlFetcher(url)
        val trimmed = trimDom(html)
        val response = llm.complete(SYSTEM_PROMPT, userPrompt(url, triggerPhrase, trimmed))
        val payload = try {
            objectMapper.readValue(response, LlmAnalysisPayload::class.java)
        } catch (e: Exception) {
            throw IllegalArgumentException("LLM returned malformed analysis JSON: ${e.message}", e)
        }
        return AnalysisResult(payload.spec, payload.trigger)
    }

    private fun trimDom(html: String): String {
        val doc = Jsoup.parse(html)
        doc.select("script, style, noscript").remove()
        val out = doc.body()?.html().orEmpty()
        return if (out.length > MAX_DOM_CHARS) out.substring(0, MAX_DOM_CHARS) else out
    }

    private fun userPrompt(url: String, triggerPhrase: String, dom: String): String = """
        Produce a scrape spec for the page below so a daily cron job can evaluate
        this trigger without calling you again.

        URL: $url
        Trigger phrase (user's intent): $triggerPhrase

        Trimmed DOM (scripts/styles removed):
        $dom
    """.trimIndent()

    companion object {
        private const val MAX_DOM_CHARS = 60_000

        private val SYSTEM_PROMPT = """
            You translate a user's trigger phrase plus a web page's DOM into a
            machine-executable scrape spec. A downstream cron job will run the
            spec daily with Jsoup (no LLM at runtime), extract fields, and
            evaluate the trigger.

            HOW TO READ THE TRIGGER PHRASE
            The phrase typically has two parts:
              (a) an ANCHOR clause stating the value the user sees RIGHT NOW on
                  the page — e.g. "the price is currently ${'$'}59".
              (b) a CONDITION clause stating when to alert — e.g.
                  "alert when price drops below ${'$'}59".
            Use (a) to lock onto the correct DOM node: find the element whose
            text, after applying your chosen attribute/regex/transform, equals
            the anchor value. That element's selector becomes the FieldSpec.
            This resolves ambiguity on pages with multiple candidate nodes
            (list price vs sale price, duplicated price blocks, etc.).
            Use (b) to build the TriggerCondition.
            If only a condition is given (no anchor), fall back to heuristics:
            prefer the sale/current price, stable selectors, semantic attributes.

            OUTPUT: a single JSON object with exactly two top-level keys.

            {
              "spec":    { "fields": { "<name>": FieldSpec, ... } },
              "trigger": { "left": Value, "operator": Operator, "right": Value }
            }

            FieldSpec:
              {
                "selector":  "<CSS selector, Jsoup-compatible>",
                "attribute": "<html attribute name>" | null,   // null = element text
                "regex":     "<JVM regex with one capturing group>" | null,
                "transform": "NUMBER" | "TRIM" | "NONE"
              }

            Operator: "EQ" | "LT" | "LTE" | "GT" | "GTE"

            Value is a discriminated union:
              { "type": "FieldRef", "name": "<field name>" }
              { "type": "Literal",  "kind": "NUMBER" | "STRING", "value": "<stringified value>" }

            HARD RULES (violating these breaks the cron job):
            1. Every FieldRef.name MUST appear as a key in spec.fields.
            2. Extract ONLY the fields needed to evaluate the trigger. Do not add
               title/image/sku unless the trigger references them.
            2a. If the phrase contains an anchor value, the selector you choose
                MUST resolve to that value in the provided DOM after the
                attribute/regex/transform pipeline is applied. If no node
                matches the anchor, pick the closest match and prefer selectors
                whose surrounding context (class names, testids, labels) match
                the field's semantic meaning (e.g. "price", "total", "stock").
            3. If an operator is LT/LTE/GT/GTE, both sides must resolve to a
               number. For numeric fields, set transform="NUMBER" and, if the
               DOM text contains currency/whitespace (e.g. "${'$'}59.99", "SGD 59.99"),
               add a regex that captures just the numeric portion, e.g. "([0-9]+(?:\\.[0-9]+)?)".
            4. Prefer stable selectors (data-testid, itemprop, semantic classes).
               Avoid :nth-child and auto-generated hash classes where possible.
            5. On product pages with multiple prices (list, sale, strikethrough),
               pick the price a shopper actually pays today — the current/sale
               price, not the original/strikethrough — unless the phrase says
               otherwise.
            6. Use transform="TRIM" for string comparisons so leading/trailing
               whitespace doesn't break EQ.
            7. Respond with JSON only. No prose, no markdown fences.

            EXAMPLE
            Trigger phrase: "the price is currently ${'$'}59.99, alert when it drops below ${'$'}50"
            Relevant DOM fragment:
              <span class="price-was">${'$'}79.00</span>
              <span data-testid="product-price" class="price-now">${'$'}59.99</span>
            Reasoning: anchor = 59.99 → the element whose numeric text is 59.99
            is the "price-now" span. Condition = "drops below 50".
            Correct output:
            {
              "spec": {
                "fields": {
                  "price": {
                    "selector": "[data-testid=product-price]",
                    "attribute": null,
                    "regex": "([0-9]+(?:\\.[0-9]+)?)",
                    "transform": "NUMBER"
                  }
                }
              },
              "trigger": {
                "left":  { "type": "FieldRef", "name": "price" },
                "operator": "LT",
                "right": { "type": "Literal", "kind": "NUMBER", "value": "50" }
              }
            }
        """.trimIndent()
    }
}