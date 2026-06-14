package com.github.airshhlay.app.telegram

import com.github.airshhlay.app.config.TelegramProperties
import com.github.kotlintelegrambot.Bot
import com.github.kotlintelegrambot.bot
import com.github.kotlintelegrambot.dispatch
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Service


@Service
class TelegramBotService(
    private val telegramProperties: TelegramProperties,
) {
    private lateinit var bot: Bot
    private val logger = LoggerFactory.getLogger(javaClass)

    @PostConstruct
    fun initBot() {
        bot = bot {
            token = telegramProperties.botToken
            dispatch {
                // Command handlers are registered here, e.g. quotesHandler.registerCommands(this)
            }
        }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        logger.info("Starting Telegram bot")
        bot.startPolling()
    }
}
