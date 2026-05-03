package com.github.airshhlay.app.service.booking.repository

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.time.LocalDateTime

@Table("class_schedules")
data class ClassSchedule(
    @Id
    val id: Long? = null,
    @Column("site_id")
    val siteId: String,
    @Column("class_name")
    val className: String,
    @Column("instructor")
    val instructor: String? = null,
    @Column("day_of_week")
    val dayOfWeek: Int,
    @Column("class_time")
    val classTime: String,
    @Column("seat_priorities")
    val seatPriorities: String? = null,
    @Column("active")
    val active: Boolean = true,
    @Column("created_at")
    val createdAt: LocalDateTime,
    @Column("updated_at")
    val updatedAt: LocalDateTime,
)