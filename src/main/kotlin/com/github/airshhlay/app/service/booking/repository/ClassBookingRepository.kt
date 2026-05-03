package com.github.airshhlay.app.service.booking.repository

import org.springframework.data.repository.CrudRepository

interface ClassBookingRepository : CrudRepository<ClassBooking, Long> {
    fun findAllByBookingStatus(status: String): List<ClassBooking>
    fun findAllByScheduleIdIsAndBookingStatusIs(scheduleID: Long, bookingStatus: String): List<ClassBooking?>
}