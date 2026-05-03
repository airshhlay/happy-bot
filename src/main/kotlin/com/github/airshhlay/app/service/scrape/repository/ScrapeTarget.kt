package com.github.airshhlay.app.service.scrape.repository

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table

@Table("scrape_targets")
data class ScrapeTarget(
    @Id
    val id: Long? = null,
    val name: String,
    val url: String,
    @Column("scrape_details")
    val scrapeDetails: String,
    @Column("trigger_condition")
    val triggerCondition: String,
    @Column("is_active")
    val isActive: Int = 1,
    @Column("created_at")
    val createdAt: String,
    @Column("updated_at")
    val updatedAt: String,
)
