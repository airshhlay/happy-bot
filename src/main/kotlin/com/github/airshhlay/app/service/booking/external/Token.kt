package com.github.airshhlay.app.service.booking.external

data class Token(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val memberID: String
)

