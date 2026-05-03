package com.github.airshhlay.app.service.booking

import com.github.airshhlay.app.service.booking.external.VirginActive
import com.github.airshhlay.app.service.booking.repository.ClassBookingRepository
import com.github.airshhlay.app.service.booking.repository.ClassScheduleRepository
import org.springframework.stereotype.Component

@Component
class BookingService(
    val virginActive: VirginActive,
    val classBookings: ClassBookingRepository,
    val classSchedules: ClassScheduleRepository,
)