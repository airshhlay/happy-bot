package com.github.airshhlay.app.service.scrape

import org.jsoup.Jsoup
import org.jsoup.nodes.Document

class ScrapeException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class ScrapeRunner(
    private val fetcher: (String) -> Document = { url -> Jsoup.connect(url).get() },
) {
    fun run(url: String, spec: ScrapeSpec): Map<String, Any> {
        val doc = try {
            fetcher(url)
        } catch (e: Exception) {
            throw ScrapeException("Failed to fetch $url: ${e.message}", e)
        }
        return spec.fields.mapValues { (name, field) ->
            val el = doc.selectFirst(field.selector)
                ?: throw ScrapeException("Selector '${field.selector}' matched nothing for field '$name'")
            val raw = if (field.attribute != null) el.attr(field.attribute) else el.text()
            val extracted = if (field.regex != null) {
                val match = Regex(field.regex).find(raw)
                    ?: throw ScrapeException("Regex '${field.regex}' did not match for field '$name'")
                if (match.groupValues.size > 1) match.groupValues[1] else match.value
            } else raw
            when (field.transform) {
                Transform.NUMBER -> extracted.toDoubleOrNull()
                    ?: throw ScrapeException("Could not parse '$extracted' as NUMBER for field '$name'")
                Transform.TRIM -> extracted.trim()
                Transform.NONE -> extracted
            }
        }
    }
}
