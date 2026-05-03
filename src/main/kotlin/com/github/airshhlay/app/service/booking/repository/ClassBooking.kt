package com.github.airshhlay.app.service.booking.repository

import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Column
import org.springframework.data.relational.core.mapping.Table
import java.time.LocalDate
import java.time.LocalDateTime

@Table("class_bookings")
data class ClassBooking(
    @Id
    val id: Long? = null,
    @Column("external_id")
    val externalId: Long = 0,
    @Column("site_id")
    val siteId: String,
    @Column("class_time")
    val classTime: String,
    @Column("class_date")
    val classDate: LocalDate,
    @Column("class_name")
    val className: String,
    @Column("seat_priorities")
    val seatPriorities: String? = null,
    @Column("booking_status")
    val bookingStatus: String,
    @Column("current_seat")
    val currentSeat: Int = 0,
    @Column("booking_starts_at")
    val bookingStartsAt: LocalDateTime,
    @Column("booking_ends_at")
    val bookingEndsAt: LocalDateTime,
    @Column("schedule_id")
    val scheduleId: Long? = null,
    @Column("class_extra")
    val classExtra: String? = null,
    @Column("created_at")
    val createdAt: LocalDateTime,
    @Column("updated_at")
    val updatedAt: LocalDateTime,
)