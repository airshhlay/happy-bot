package com.github.airshhlay.app.config

import com.github.airshhlay.app.service.scrape.llm.GeminiClient
import com.github.airshhlay.app.service.scrape.llm.KimiClient
import com.github.airshhlay.app.service.scrape.llm.LlmClient
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@ConfigurationProperties(prefix = "kimi")
data class KimiProperties(
    val apiKey: String = "",
    val apiBaseUrl: String = "",
    val model: String = "",
)

@ConfigurationProperties(prefix = "gemini")
data class GeminiProperties(
    val apiKey: String = "",
    val apiBaseUrl: String = "https://generativelanguage.googleapis.com",
    val model: String = "gemini-2.0-flash",
)

@ConfigurationProperties(prefix = "app.llm")
data class LlmProviderProperties(
    val provider: String = "gemini",
)

@Configuration
class LlmConfig {
    @Bean
    fun llmClient(
        selection: LlmProviderProperties,
        kimi: KimiClient,
        gemini: GeminiClient,
    ): LlmClient = when (selection.provider.lowercase()) {
        "kimi" -> kimi
        "gemini" -> gemini
        else -> throw IllegalArgumentException("Unknown app.llm.provider: ${selection.provider} (expected 'kimi' or 'gemini')")
    }
}
