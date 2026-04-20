package com.github.airshhlay.app.telegram.commands

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.llm.AnalysisResult
import com.github.airshhlay.app.repository.ScrapeTarget
import com.github.airshhlay.app.repository.ScrapeTargetRepository
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.command
import com.github.kotlintelegrambot.entities.ChatId
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Instant

sealed class ParseResult {
    data class Ok(val name: String, val url: String, val trigger: String) : ParseResult()
    data object Invalid : ParseResult()
}

object ScrapeCommand {
    const val COMMAND = "scrape"
    private val REGEX = Regex("""^/scrape\s+<([^>]+)>\s+<(\S+)>\s+<(.+)>\s*$""")

    fun parse(text: String): ParseResult {
        val m = REGEX.matchEntire(text.trim()) ?: return ParseResult.Invalid
        val (name, url, trigger) = m.destructured
        return ParseResult.Ok(name.trim(), url.trim(), trigger.trim())
    }

    const val USAGE: String =
        "Usage: /scrape <name> <url> <trigger>\n" +
            "Tip: the trigger works best when it names the value you see now, " +
            "then says when to alert — e.g. " +
            "`the price is currently \$59.99, alert when it drops below \$50`. " +
            "The \"currently\" clause anchors the selector; the \"alert when\" clause " +
            "becomes the trigger condition."
}

class ScrapeCommandHandler(
    private val analyse: (url: String, triggerPhrase: String) -> AnalysisResult,
    private val repository: ScrapeTargetRepository,
    private val telegramProperties: TelegramProperties,
    private val clock: Clock = Clock.systemUTC(),
    private val mapper: ObjectMapper = jacksonObjectMapper(),
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun handleScrape(dispatcher: Dispatcher) {
        dispatcher.command(ScrapeCommand.COMMAND) {
            if (message.from?.id != telegramProperties.ash) {
                bot.sendMessage(chatId = ChatId.fromId(message.chat.id), text = "Sorry, only Ashleigh can do that.")
                return@command
            }
            val text = message.text.orEmpty()
            logger.info("Received /scrape from chat {}: {}", message.chat.id, text)
            val reply = try {
                process(text)
            } catch (e: Exception) {
                logger.error("Failed to handle /scrape: {}", text, e)
                "Sorry, something went wrong."
            }
            logger.info("Replying to chat {}: {}", message.chat.id, reply)
            bot.sendMessage(chatId = ChatId.fromId(message.chat.id), text = reply)
        }
    }

    fun process(text: String): String {
        val parsed = ScrapeCommand.parse(text)
        if (parsed !is ParseResult.Ok) {
            logger.info("Rejected /scrape command: invalid syntax")
            return ScrapeCommand.USAGE
        }
        logger.info("Parsed /scrape name={} url={} trigger={}", parsed.name, parsed.url, parsed.trigger)
        val result = try {
            analyse(parsed.url, parsed.trigger)
        } catch (e: Exception) {
            logger.error("Failed to analyse {} for trigger {}", parsed.url, parsed.trigger, e)
            return "Sorry, I couldn't analyse that page: ${e.message ?: e.javaClass.simpleName}"
        }
        logger.info("Analysis complete for {}: spec={} trigger={}", parsed.url, result.spec, result.trigger)
        val now = Instant.now(clock).toString()
        val saved = repository.save(
            ScrapeTarget(
                name = parsed.name,
                url = parsed.url,
                scrapeDetails = mapper.writeValueAsString(result.spec),
                triggerCondition = mapper.writeValueAsString(result.trigger),
                isActive = 1,
                createdAt = now,
                updatedAt = now,
            )
        )
        logger.info("Registered scrape target id={} name={}", saved.id, saved.name)
        return "Registered job #${saved.id} \"${saved.name}\". I'll check daily."
    }
}
