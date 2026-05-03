package com.github.airshhlay.app.service.booking.external

data class VirginActiveClass(
    val bookingID: Int,
    val className: String,
    val instructor: String,
    val plus2Identifier: String,
    val spacesRemaining: Int,
    val startDateTime: String,
    val endDateTime: String,
)


data class BookClassRequest(
    val plus2Identifier: String,
)

data class BookClassResult(
    val bookingID: Int,
)