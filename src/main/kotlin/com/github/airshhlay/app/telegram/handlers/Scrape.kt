package com.github.airshhlay.app.telegram.handlers

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.service.scrape.llm.ScrapeAnalyser
import com.github.airshhlay.app.service.scrape.repository.ScrapeTarget
import com.github.airshhlay.app.service.scrape.repository.ScrapeTargetRepository
import com.github.airshhlay.app.util.objectMapper
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.command
import com.github.kotlintelegrambot.entities.ChatId
import jakarta.annotation.PreDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Instant

sealed class ParseResult {
    data class Ok(val name: String, val url: String, val trigger: String) : ParseResult()
    data object Invalid : ParseResult()
}

@Component
class ScrapeHandler(
    private val analyser: ScrapeAnalyser,
    private val repository: ScrapeTargetRepository,
    private val telegramProperties: TelegramProperties,
    private val clock: Clock = Clock.systemUTC(),
    private val workerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    companion object  {
        const val SCRAPE_COMMAND = "scrape"
        private val REGEX = Regex("""^/scrape\s+<([^>]+)>\s+<(\S+)>\s+<(.+)>\s*$""")

        fun parse(text: String): ParseResult {
            val m = REGEX.matchEntire(text.trim()) ?: return ParseResult.Invalid
            val (name, url, trigger) = m.destructured
            return ParseResult.Ok(name.trim(), url.trim(), trigger.trim())
        }

        const val SCRAPE_USAGE: String =
            "Usage: /scrape <name> <url> <trigger>\n" +
                    "Tip: the trigger works best when it names the value you see now, " +
                    "then says when to alert — e.g. " +
                    "`the price is currently \$59.99, alert when it drops below \$50`. " +
                    "The \"currently\" clause anchors the selector; the \"alert when\" clause " +
                    "becomes the trigger condition."
    }

    @PreDestroy
    fun shutdown() {
        workerScope.cancel()
    }

    fun registerCommands(dispatcher: Dispatcher) {
        dispatcher.command(SCRAPE_COMMAND) {
            handleScrape(message=message, bot=bot)
        }
    }

    fun handleScrape(message: com.github.kotlintelegrambot.entities.Message, bot: com.github.kotlintelegrambot.Bot) {
        logger.info("scrape command")
        if (message.from?.id != telegramProperties.ash) {
            bot.sendMessage(chatId = ChatId.fromId(message.chat.id), text = "Sorry, only Ashleigh can do that.")
            return
        }
        val text = message.text.orEmpty()
        val chatID = ChatId.fromId(message.chat.id)
        val chatId = message.chat.id
        logger.info("Received /scrape from chat {}: {}", chatId, text)

        val processingMessage = bot.sendMessage(chatId = chatID, text = "Processing...").getOrNull()

        workerScope.launch {
            val reply = try {
                processScrapeInstructions(text)
            } catch (e: Exception) {
                logger.error("Failed to handle /scrape: {}", text, e)
                "Sorry, something went wrong."
            }
            logger.info("Replying to chat {}: {}", chatId, reply)

            if (processingMessage != null) {
                bot.editMessageText(chatId = chatID, text = reply, messageId = processingMessage.messageId)
            } else {
                bot.sendMessage(chatId = chatID, text = reply)
            }
        }
    }

    fun processScrapeInstructions(text: String): String {
        val parsed = parse(text)
        if (parsed !is ParseResult.Ok) {
            logger.info("Rejected /scrape command: invalid syntax")
            return SCRAPE_USAGE
        }
        logger.info("Parsed /scrape name={} url={} trigger={}", parsed.name, parsed.url, parsed.trigger)
        val result = try {
            analyser.analyse(parsed.url, parsed.trigger)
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
                scrapeDetails = objectMapper.writeValueAsString(result.spec),
                triggerCondition = objectMapper.writeValueAsString(result.trigger),
                isActive = 1,
                createdAt = now,
                updatedAt = now,
            )
        )
        logger.info("Registered scrape target id={} name={}", saved.id, saved.name)
        return "Registered job #${saved.id} \"${saved.name}\". I'll check daily."
    }
}
