package com.github.airshhlay.app.config

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import okhttp3.OkHttpClient
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.task.TaskExecutor
import org.springframework.scheduling.annotation.EnableScheduling
import java.util.concurrent.TimeUnit

@EnableScheduling
@Configuration
class AppConfig


@ConfigurationProperties(prefix = "telegram")
data class TelegramProperties(
    val botToken: String = "",
    val ash: Long = 0,
    /**
     * Chat allowlist for multi-user features (e.g. Quotes). Empty (the default) means allow the
     * current chat / any chat. `ash` stays for admin-only single-user features.
     */
    val allowedChatIds: List<Long> = emptyList(),
)

@Configuration
class HttpClientConfig {
    @Bean
    fun okHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}