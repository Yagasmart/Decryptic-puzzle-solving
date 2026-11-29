package dev.decryptic.claude

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.InternalServerException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.imaging.IntRect
import dev.decryptic.model.Grid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import kotlin.math.roundToInt

/** The outcome of reading clues from a picture. */
sealed interface ClueReadResult {
    data class Success(val clues: List<Clue>, val title: String, val notes: String) : ClueReadResult
    data class Failure(val reason: Reason, val detail: String = "") : ClueReadResult

    enum class Reason { NO_KEY, BAD_KEY, NO_ACCESS, RATE_LIMITED, NETWORK, REFUSED, TRUNCATED, SERVER, UNREADABLE, DEVICE_FAILED }
}

/**
 * Reads the clue text of a puzzle with Claude's vision. The grid itself is detected on the device;
 * Claude gets the whole page (the clues are around the grid), a crop of the grid so it knows which
 * puzzle on the page is meant, and the list of numbered entries so it can file each clue correctly.
 */
class ClueReader(
    private val apiKey: String,
    private val model: String = MODEL,
    /** Language for Claude's "notes", which the app shows as is. */
    private val notesInHebrew: Boolean = true,
) {

    suspend fun read(pageJpeg: ByteArray, gridJpeg: ByteArray, grid: Grid): ClueReadResult {
        if (apiKey.isBlank()) return ClueReadResult.Failure(ClueReadResult.Reason.NO_KEY)
        return withContext(Dispatchers.IO) {
            val client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
            try {
                interpret(client.messages().create(buildParams(pageJpeg, gridJpeg, grid)))
            } catch (e: UnauthorizedException) {
                ClueReadResult.Failure(ClueReadResult.Reason.BAD_KEY, e.message.orEmpty())
            } catch (e: PermissionDeniedException) {
                ClueReadResult.Failure(ClueReadResult.Reason.NO_ACCESS, e.message.orEmpty())
            } catch (e: NotFoundException) {
                ClueReadResult.Failure(ClueReadResult.Reason.NO_ACCESS, e.message.orEmpty())
            } catch (e: RateLimitException) {
                ClueReadResult.Failure(ClueReadResult.Reason.RATE_LIMITED, e.message.orEmpty())
            } catch (e: BadRequestException) {
                ClueReadResult.Failure(ClueReadResult.Reason.SERVER, e.message.orEmpty())
            } catch (e: InternalServerException) {
                ClueReadResult.Failure(ClueReadResult.Reason.SERVER, e.message.orEmpty())
            } catch (e: AnthropicServiceException) {
                ClueReadResult.Failure(ClueReadResult.Reason.SERVER, e.message.orEmpty())
            } catch (e: AnthropicIoException) {
                ClueReadResult.Failure(ClueReadResult.Reason.NETWORK, e.message.orEmpty())
            } finally {
                client.close()
            }
        }
    }

    fun buildParams(pageJpeg: ByteArray, gridJpeg: ByteArray, grid: Grid): MessageCreateParams =
        MessageCreateParams.builder()
            .model(model)
            .maxTokens(16000L)
            .system(SYSTEM_PROMPT + NOTES_LANGUAGE + (if (notesInHebrew) "Hebrew." else "English."))
            .outputConfig(
                OutputConfig.builder()
                    .effort(OutputConfig.Effort.MEDIUM)
                    .format(JsonOutputFormat.builder().schema(schema()).build())
                    .build(),
            )
            .addUserMessageOfContentBlockParams(
                listOf(
                    text("The whole page:"),
                    image(pageJpeg),
                    text("The grid of the puzzle whose clues you should transcribe, with the strip of page just above it, where its title is printed:"),
                    image(gridJpeg),
                    text(entryList(grid)),
                ),
            )
            // If a safety classifier declines the request, let the API retry it on a fallback model.
            .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
            .build()

    private fun text(s: String) = ContentBlockParam.ofText(TextBlockParam.builder().text(s).build())

    private fun image(jpeg: ByteArray) = ContentBlockParam.ofImage(
        ImageBlockParam.builder()
            .source(
                Base64ImageSource.builder()
                    .data(Base64.getEncoder().encodeToString(jpeg))
                    .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                    .build(),
            )
            .build(),
    )

    private fun schema(): JsonOutputFormat.Schema {
        val clue = mapOf(
            "type" to "object",
            "properties" to mapOf(
                "number" to mapOf("type" to "integer"),
                "direction" to mapOf("type" to "string", "enum" to listOf("across", "down")),
                "text" to mapOf("type" to "string"),
                "enumeration" to mapOf("type" to "string"),
            ),
            "required" to listOf("number", "direction", "text", "enumeration"),
            "additionalProperties" to false,
        )
        return JsonOutputFormat.Schema.builder()
            .putAdditionalProperty("type", JsonValue.from("object"))
            .putAdditionalProperty(
                "properties",
                JsonValue.from(
                    mapOf(
                        "title" to mapOf("type" to "string"),
                        "clues" to mapOf("type" to "array", "items" to clue),
                        "notes" to mapOf("type" to "string"),
                    ),
                ),
            )
            .putAdditionalProperty("required", JsonValue.from(listOf("title", "clues", "notes")))
            .putAdditionalProperty("additionalProperties", JsonValue.from(false))
            .build()
    }

    private fun interpret(message: Message): ClueReadResult {
        val stop = message.stopReason().orElse(null)
        if (stop == StopReason.REFUSAL) {
            val why = message.stopDetails().map { it.explanation().orElse("") }.orElse("")
            return ClueReadResult.Failure(ClueReadResult.Reason.REFUSED, why)
        }
        if (stop == StopReason.MAX_TOKENS) return ClueReadResult.Failure(ClueReadResult.Reason.TRUNCATED)
        val raw = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
        return parse(raw)
    }

    companion object {
        const val MODEL = "claude-sonnet-5-5"

        private const val NOTES_LANGUAGE = "\n\nWrite \"notes\" in "

        val SYSTEM_PROMPT = """
            You read crossword clues from photos and screenshots of newspaper puzzles. You get the whole page and, separately, a crop of the grid of the one puzzle the user is solving.

            Transcribe the clues of that puzzle exactly as printed, in their original language (usually Hebrew). Do not translate, correct, complete, explain or solve them, and never include answers.

            Hebrew puzzles list the across clues under "מאוזן" and the down clues under "מאונך". The page may also show other puzzles with their own clue lists, captions and adverts: leave those out.

            Put the length marks, such as (5) or (4,3), together with any short marker printed next to them such as (ש) or (מ), in "enumeration" rather than in "text". A clue that only points to another clue, such as "ראו 6 מאונך", is transcribed as printed. If part of a clue is cut off or unreadable, transcribe what is visible and say so in "notes". In "title", give the puzzle's title exactly as printed directly above its grid (for example "תרתי משמע מס' 2239"), without the author's name or a copyright sign; if nothing is printed there, give an empty string.
        """.trimIndent()

        /**
         * The part of the page sent as the puzzle's own image: the grid with a small margin, plus the strip
         * above it where the title is printed, so Claude knows which puzzle is meant and can read its title.
         */
        fun gridCrop(grid: IntRect, imageWidth: Int, imageHeight: Int): IntRect {
            val padX = (grid.width * 0.03f).roundToInt()
            val padBottom = (grid.height * 0.03f).roundToInt()
            val titleStrip = (grid.height * 0.18f).roundToInt()
            return IntRect(grid.left - padX, grid.top - titleStrip, grid.right + padX, grid.bottom + padBottom)
                .clampTo(imageWidth, imageHeight)
        }

        /** The numbered entries of the grid, so Claude can match each printed clue to its slot. */
        fun entryList(grid: Grid): String = buildString {
            appendLine("The grid has these entries (number and length in letters):")
            append("Across: ")
            appendLine(grid.across.joinToString(", ") { "${it.number} (${it.length})" })
            append("Down: ")
            appendLine(grid.down.joinToString(", ") { "${it.number} (${it.length})" })
            append("Return the printed clue for each entry. If the printed numbering does not match this list, follow the page and say so in notes.")
        }

        private val json = Json { ignoreUnknownKeys = true }

        @Serializable
        private data class Output(val title: String = "", val clues: List<OutputClue> = emptyList(), val notes: String = "")

        @Serializable
        private data class OutputClue(val number: Int, val direction: String, val text: String, val enumeration: String = "")

        private val trailingEnumeration = Regex("""\s*((?:\(\s*[\d][\d\s,\-–־.]*\)\s*)(?:\(\s*[^()\d]{1,4}\s*\)\s*)*)$""")

        /** Parses Claude's JSON answer; tolerant of stray text around the JSON object. */
        fun parse(raw: String): ClueReadResult {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return ClueReadResult.Failure(ClueReadResult.Reason.UNREADABLE, raw.take(200))
            val out = runCatching { json.decodeFromString<Output>(raw.substring(start, end + 1)) }.getOrElse {
                return ClueReadResult.Failure(ClueReadResult.Reason.UNREADABLE, it.message.orEmpty())
            }
            val clues = out.clues.mapNotNull { c ->
                val direction = when (c.direction.trim().lowercase()) {
                    "across", "a", "מאוזן" -> Direction.ACROSS
                    "down", "d", "מאונך" -> Direction.DOWN
                    else -> return@mapNotNull null
                }
                var text = c.text.trim()
                var enumeration = c.enumeration.trim()
                if (enumeration.isEmpty()) {
                    trailingEnumeration.find(text)?.let { m ->
                        enumeration = m.groupValues[1].trim()
                        text = text.substring(0, m.range.first).trim()
                    }
                }
                Clue(c.number, direction, text, enumeration)
            }.distinctBy { it.number to it.direction }
                .sortedWith(compareBy({ it.direction }, { it.number }))
            return ClueReadResult.Success(clues, out.title.trim(), out.notes.trim())
        }
    }
}
