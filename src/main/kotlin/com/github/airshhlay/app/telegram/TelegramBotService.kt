package com.github.airshhlay.app.telegram

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.telegram.commands.ScrapeCommandHandler
import com.github.kotlintelegrambot.Bot
import com.github.kotlintelegrambot.bot
import com.github.kotlintelegrambot.dispatch
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.handlers.MessageHandlerEnvironment
import com.github.kotlintelegrambot.dispatcher.message
import com.github.kotlintelegrambot.dispatcher.text
import com.github.kotlintelegrambot.entities.ChatId
import com.github.kotlintelegrambot.entities.Message
import com.github.kotlintelegrambot.entities.Update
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
    private val messageHandler: MessageHandler,
    private val scrapeCommand: ScrapeCommandHandler,
) {
    private lateinit var bot : Bot
    private val logger = LoggerFactory.getLogger(javaClass)
    @PostConstruct
    fun initBot() {
        bot = bot {
            token = telegramProperties.botToken
            dispatch {
                scrapeCommand.handleScrape(this)
                messageHandler.respondToAshleigh(this)
            }
        }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        logger.info("Starting Telegram bot")
        bot.startPolling()
    }

}

@Component
class MessageHandler(
    private val telegramProperties: TelegramProperties,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    fun respondToAshleigh(dispatcher: Dispatcher) {
       dispatcher.message(Filter.User(telegramProperties.ash)) {
           val text = message.text.orEmpty()
           logger.info("Received message from chat {}: {}", message.chat.id, text)
           if (text.startsWith("/")) return@message
           val reply = "hello"
           logger.info("Replying to chat {}: {}", message.chat.id, reply)
           bot.sendMessage(chatId = ChatId.fromId(message.chat.id), text = reply)
       }
    }
}