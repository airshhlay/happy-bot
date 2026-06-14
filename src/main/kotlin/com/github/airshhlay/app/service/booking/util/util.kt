package com.github.airshhlay.app.service.booking.util

import java.time.Instant
import java.time.ZoneId

const val BOOKING_START_HOUR = 21
const val BOOKING_START_MIN = 0

private val SGT: ZoneId = ZoneId.of("Asia/Singapore")

data class BookingWindow(val startEpochSeconds: Long, val endEpochSeconds: Long)

fun calculateBookingWindow(classEpochSeconds: Long): BookingWindow {
    val classDate = Instant.ofEpochSecond(classEpochSeconds).atZone(SGT)

    val end = classDate.minusDays(1)
        .withHour(BOOKING_START_HOUR)
        .withMinute(BOOKING_START_MIN)
        .withSecond(0)
        .withNano(0)

    val start = classDate.minusDays(7)
        .withHour(BOOKING_START_HOUR)
        .withMinute(BOOKING_START_MIN)
        .withSecond(0)
        .withNano(0)

    return BookingWindow(start.toEpochSecond(), end.toEpochSecond())
}