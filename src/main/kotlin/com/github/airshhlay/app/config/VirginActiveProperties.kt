package com.github.airshhlay.app.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "virginactive")
data class VirginActiveProperties(
    val baseURL: String = "https://hal.virginactive.com.sg",
    val referrer: String = "https://mylocker.virginactive.com.sg",
    val origin: String = "https://mylocker.virginactive.com.sg",
    val username: String,
    val password: String,
)