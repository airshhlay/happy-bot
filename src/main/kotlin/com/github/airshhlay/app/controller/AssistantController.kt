package com.github.airshhlay.app.controller

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class AssistantController {

    @GetMapping("/health")
    fun health(): Map<String, String> {
        return mapOf("status" to "ok")
    }

    @GetMapping("/ask")
    fun ask(): Map<String, String> {
        return mapOf("response" to "I'm here to assist you!")
    }
}