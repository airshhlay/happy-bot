package com.github.airshhlay.app.telegram

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.telegram.handlers.ScrapeHandler
import com.github.kotlintelegrambot.Bot
import com.github.kotlintelegrambot.bot
import com.github.kotlintelegrambot.dispatch
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.message
import com.github.kotlintelegrambot.entities.ChatId
import com.github.kotlintelegrambot.extensions.filters.Filter
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service


@Service
class TelegramBotService(
    private val telegramProperties: TelegramProperties,
    private val scrapeHandler: ScrapeHandler,
) {
    private lateinit var bot : Bot
    private val logger = LoggerFactory.getLogger(javaClass)
    @PostConstruct
    fun initBot() {
        bot = bot {
            token = telegramProperties.botToken
            dispatch {
                scrapeHandler.registerCommands(this)
            }
        }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        logger.info("Starting Telegram bot")
        bot.startPolling()
    }
}