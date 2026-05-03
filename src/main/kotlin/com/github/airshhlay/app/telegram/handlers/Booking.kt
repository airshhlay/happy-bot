package com.github.airshhlay.app.telegram.handlers

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.service.booking.BookingService
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.command

class Booking(
    private val telegramProperties: TelegramProperties,
    private val service: BookingService
    ) {

    companion object {
        const val BOOK_CLASS_COMMAND = "book_class"
        const val ADD_SCHEDULE_COMMAND = "add_schedule"
        const val CANCEL_CLASS_COMMAND = "cancel_class"
    }

    fun registerCommands(dispatcher: Dispatcher): Unit {
        dispatcher.command(BOOK_CLASS_COMMAND) {
            handleBookClass(message=message, bot=bot)
        }
        dispatcher.command(ADD_SCHEDULE_COMMAND) {
            handleAddSchedule(message=message, bot=bot)
        }
        dispatcher.command(CANCEL_CLASS_COMMAND) {
            handleCancelClass(message=message, bot=bot)
        }
    }

    fun handleBookClass(message: com.github.kotlintelegrambot.entities.Message, bot: com.github.kotlintelegrambot.Bot) {
        // fetch available classes

    }

    fun handleCancelClass(message: com.github.kotlintelegrambot.entities.Message, bot: com.github.kotlintelegrambot.Bot) {}

    fun handleAddSchedule(message: com.github.kotlintelegrambot.entities.Message, bot: com.github.kotlintelegrambot.Bot) {}
}