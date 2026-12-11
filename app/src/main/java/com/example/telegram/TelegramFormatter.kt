package com.example.telegram

import com.example.data.local.ExecutionLogEntity
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@JsonClass(generateAdapter = true)
data class TelegramApiErrorDto(
    val ok: Boolean = false,
    @Json(name = "error_code") val errorCode: Int? = null,
    val description: String? = null,
    val parameters: TelegramErrorParametersDto? = null
)

@JsonClass(generateAdapter = true)
data class TelegramErrorParametersDto(
    @Json(name = "retry_after") val retryAfter: Long? = null
)

@JsonClass(generateAdapter = true)
data class TelegramGetUpdatesResponseDto(
    val ok: Boolean = false,
    val result: List<TelegramUpdateDto> = emptyList(),
    @Json(name = "error_code") val errorCode: Int? = null,
    val description: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramUpdateDto(
    @Json(name = "update_id") val updateId: Long = 0L,
    val message: TelegramMessageDto? = null,
    @Json(name = "channel_post") val channelPost: TelegramMessageDto? = null
)

@JsonClass(generateAdapter = true)
data class TelegramMessageDto(
    val chat: TelegramChatDto? = null,
    val text: String? = null
)

@JsonClass(generateAdapter = true)
data class TelegramChatDto(
    val id: Long = 0L
)

@JsonClass(generateAdapter = true)
data class TelegramSendMessageRequestDto(
    @Json(name = "chat_id") val chatId: String,
    val text: String
)

object TelegramFormatter {
    const val MAX_MESSAGE_LENGTH = 4000

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val apiErrorAdapter = moshi.adapter(TelegramApiErrorDto::class.java)
    private val updatesAdapter = moshi.adapter(TelegramGetUpdatesResponseDto::class.java)
    private val sendRequestAdapter = moshi.adapter(TelegramSendMessageRequestDto::class.java)

    fun truncateMessage(text: String, maxLength: Int = MAX_MESSAGE_LENGTH): String {
        if (maxLength <= 0) return ""
        if (text.length <= maxLength) return text
        return if (maxLength <= 3) {
            text.take(maxLength)
        } else {
            text.take(maxLength - 3) + "..."
        }
    }

    fun formatTimeHms(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(millis))
    }

    fun formatLogLine(
        phoneName: String,
        log: ExecutionLogEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cleanPhone = phoneName.trim().ifEmpty { "HP" }
        val timeStr = formatTimeHms(log.finishedAtMillis.takeIf { it > 0L } ?: log.startedAtMillis, timeZone)
        val durationMs = (log.finishedAtMillis - log.startedAtMillis).coerceAtLeast(0L)
        val durationStr = if (durationMs < 1000L) "${durationMs}ms" else String.format(Locale.US, "%.1fs", durationMs / 1000.0)
        val body = "${log.profileName} - ${log.result.name} ($durationStr) • ${log.triggerSource} • ${log.message}"
        return truncateMessage("[$cleanPhone] $timeStr $body")
    }

    fun formatTestMessage(phoneName: String): String {
        val cleanPhone = phoneName.trim().ifEmpty { "HP" }
        return truncateMessage("[$cleanPhone] tes koneksi berhasil")
    }

    fun formatStatusReply(phoneName: String, lastStatusSummary: String): String {
        val cleanPhone = phoneName.trim().ifEmpty { "HP" }
        val cleanSummary = lastStatusSummary.trim().ifEmpty { "idle" }
        return truncateMessage("[$cleanPhone] masih jalan - status terakhir: $cleanSummary")
    }

    fun isStatusCommand(rawText: String?): Boolean {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val firstToken = trimmed.split(Regex("\\s+"), limit = 2).firstOrNull()?.lowercase(Locale.US)
            ?: return false
        return firstToken == "/status" || firstToken.startsWith("/status@")
    }

    fun parseRetryAfterSeconds(errorBody: String?): Long? {
        if (errorBody.isNullOrBlank()) return null
        return runCatching {
            apiErrorAdapter.fromJson(errorBody)?.parameters?.retryAfter
        }.getOrNull()
    }

    fun parseErrorDescription(errorBody: String?): String? {
        if (errorBody.isNullOrBlank()) return null
        return runCatching {
            apiErrorAdapter.fromJson(errorBody)?.description
        }.getOrNull()
    }

    fun parseUpdates(json: String): TelegramGetUpdatesResponseDto? {
        return runCatching { updatesAdapter.fromJson(json) }.getOrNull()
    }

    fun encodeSendMessageRequest(chatId: String, text: String): String {
        return sendRequestAdapter.toJson(
            TelegramSendMessageRequestDto(
                chatId = chatId.trim(),
                text = truncateMessage(text)
            )
        )
    }
}
