package com.github.airshhlay.app.service.scrape

enum class Transform { NUMBER, TRIM, NONE }

data class FieldSpec(
    val selector: String,
    val attribute: String? = null,
    val regex: String? = null,
    val transform: Transform = Transform.NONE,
)

data class ScrapeSpec(
    val fields: Map<String, FieldSpec>,
)
