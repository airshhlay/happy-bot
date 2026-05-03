package com.github.airshhlay.app.service.scrape.llm

import com.github.airshhlay.app.config.KimiProperties
import com.github.airshhlay.app.util.objectMapper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

@Component
class KimiClient(
    private val props: KimiProperties,
    private val model: String = "",
    private val baseHttp: OkHttpClient,
) : LlmClient {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val http: OkHttpClient = baseHttp.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()


    override fun complete(systemPrompt: String, userPrompt: String): String {
        logger.info("Kimi request model={} userPromptChars={}", model, userPrompt.length)
        val payload = objectMapper.createObjectNode().apply {
            put("model", model)
            put("temperature", 0.0)
            putObject("response_format").put("type", "json_object")
            putArray("messages").apply {
                addObject().apply { put("role", "system"); put("content", systemPrompt) }
                addObject().apply { put("role", "user"); put("content", userPrompt) }
            }
        }
        val body = objectMapper.writeValueAsBytes(payload)
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url("${props.apiBaseUrl.trimEnd('/')}/v1/chat/completions")
            .addHeader("Authorization", "Bearer ${props.apiKey}")
            .post(body)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            require(resp.isSuccessful) { "Kimi HTTP ${resp.code}: $text" }
            val node = objectMapper.readTree(text)
            val content = node.path("choices").path(0).path("message").path("content").asText().ifBlank {
                throw IllegalStateException("Kimi response missing message.content: $text")
            }
            logger.info("Kimi response chars={}", content.length)
            return content
        }
    }
}
