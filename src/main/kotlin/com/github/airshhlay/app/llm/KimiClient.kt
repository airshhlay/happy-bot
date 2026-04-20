package com.github.airshhlay.app.llm

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.slf4j.LoggerFactory
import java.util.concurrent.TimeUnit

interface KimiClient {
    fun complete(systemPrompt: String, userPrompt: String): String
}

class OkHttpKimiClient(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String = "moonshot-v1-32k",
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
    private val mapper: ObjectMapper = jacksonObjectMapper(),
) : KimiClient {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun complete(systemPrompt: String, userPrompt: String): String {
        logger.info("Kimi request model={} userPromptChars={}", model, userPrompt.length)
        val payload = mapper.createObjectNode().apply {
            put("model", model)
            put("temperature", 0.0)
            putObject("response_format").put("type", "json_object")
            putArray("messages").apply {
                addObject().apply { put("role", "system"); put("content", systemPrompt) }
                addObject().apply { put("role", "user"); put("content", userPrompt) }
            }
        }
        val body = mapper.writeValueAsBytes(payload)
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v1/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            require(resp.isSuccessful) { "Kimi HTTP ${resp.code}: $text" }
            val node = mapper.readTree(text)
            val content = node.path("choices").path(0).path("message").path("content").asText().ifBlank {
                throw IllegalStateException("Kimi response missing message.content: $text")
            }
            logger.info("Kimi response chars={}", content.length)
            return content
        }
    }
}
