package com.github.airshhlay.app.service.scrape.llm

interface LlmClient {
    fun complete(systemPrompt: String, userPrompt: String): String
}