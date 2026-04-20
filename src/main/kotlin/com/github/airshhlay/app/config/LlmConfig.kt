package com.github.airshhlay.app.config

import com.github.airshhlay.app.llm.KimiClient
import com.github.airshhlay.app.llm.OkHttpKimiClient
import com.github.airshhlay.app.llm.ScrapeAnalysisAgent
import com.github.airshhlay.app.repository.ScrapeTargetRepository
import com.github.airshhlay.app.telegram.commands.ScrapeCommandHandler
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@ConfigurationProperties(prefix = "kimi")
data class KimiProperties(
    val apiKey: String = "",
    val apiBaseUrl: String = "https://api.moonshot.cn",
    val model: String = "moonshot-v1-32k",
)

@Configuration
class LlmConfig {
    @Bean
    fun kimiClient(props: KimiProperties): KimiClient =
        OkHttpKimiClient(baseUrl = props.apiBaseUrl, apiKey = props.apiKey, model = props.model)

    @Bean
    fun scrapeAnalysisAgent(kimi: KimiClient): ScrapeAnalysisAgent = ScrapeAnalysisAgent(kimi)

    @Bean
    fun scrapeCommandHandler(
        agent: ScrapeAnalysisAgent,
        repository: ScrapeTargetRepository,
        telegramProperties: TelegramProperties,
    ): ScrapeCommandHandler = ScrapeCommandHandler(agent::analyse, repository, telegramProperties)
}
