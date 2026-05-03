package com.github.airshhlay.app.service.scrape.llm

import com.github.airshhlay.app.config.GeminiProperties
import com.github.airshhlay.app.util.objectMapper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

@Component
class GeminiClient(
    private val props: GeminiProperties,
    private val baseHttp: OkHttpClient
) : LlmClient {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val http: OkHttpClient = baseHttp.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
    override fun complete(systemPrompt: String, userPrompt: String): String {
        logger.info("Gemini request model={} userPromptChars={}", props.model, userPrompt.length)
        val payload = objectMapper.createObjectNode().apply {
            putObject("systemInstruction")
                .putArray("parts")
                .addObject().put("text", systemPrompt)
            putArray("contents").addObject().apply {
                put("role", "user")
                putArray("parts").addObject().put("text", userPrompt)
            }
            putObject("generationConfig").apply {
                put("temperature", 0.0)
                put("responseMimeType", "application/json")
            }
        }
        val body = objectMapper.writeValueAsBytes(payload)
            .toRequestBody("application/json".toMediaType())
        val url = "${props.apiBaseUrl.trimEnd('/')}/v1beta/models/${props.model}:generateContent?key=${props.apiKey}"
        val req = Request.Builder().url(url).post(body).build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            require(resp.isSuccessful) { "Gemini HTTP ${resp.code}: $text" }
            val node = objectMapper.readTree(text)
            val content = node.path("candidates").path(0)
                .path("content").path("parts").path(0).path("text").asText()
            if (content.isNullOrBlank()) {
                throw IllegalStateException("Gemini response missing candidate text: $text")
            }
            logger.info("Gemini response chars={}", content.length)
            return content
        }
    }
}
