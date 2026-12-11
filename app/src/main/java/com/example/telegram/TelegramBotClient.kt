package com.example.telegram

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed class TelegramSendResult {
    data object Success : TelegramSendResult()
    data class RateLimited(val retryAfterSeconds: Long) : TelegramSendResult()
    data class ClientError(val httpCode: Int, val reason: String) : TelegramSendResult()
    data class TransientError(val reason: String) : TelegramSendResult()
}

sealed class TelegramPollResult {
    data class Success(val updates: List<TelegramUpdateDto>) : TelegramPollResult()
    data class Conflict409(val reason: String) : TelegramPollResult()
    data class RateLimited(val retryAfterSeconds: Long) : TelegramPollResult()
    data class ClientError(val httpCode: Int, val reason: String) : TelegramPollResult()
    data class TransientError(val reason: String) : TelegramPollResult()
}

class TelegramBotClient {

    fun sendMessage(
        botToken: String,
        chatId: String,
        text: String
    ): TelegramSendResult {
        val cleanToken = botToken.trim()
        val cleanChatId = chatId.trim()
        if (cleanToken.isEmpty() || cleanChatId.isEmpty()) {
            return TelegramSendResult.ClientError(400, "Bot token or Chat ID is empty")
        }
        if (cleanToken.any { it.isWhitespace() }) {
            return TelegramSendResult.ClientError(400, "Invalid Bot token format")
        }

        val payload = TelegramFormatter.encodeSendMessageRequest(cleanChatId, text)
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api.telegram.org/bot$cleanToken/sendMessage")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            conn.outputStream.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val body = readResponseBody(conn, code in 200..299)
            when {
                code in 200..299 -> TelegramSendResult.Success
                code == 429 -> {
                    val retryAfter = (TelegramFormatter.parseRetryAfterSeconds(body) ?: 5L)
                        .coerceIn(1L, 120L)
                    TelegramSendResult.RateLimited(retryAfter)
                }
                code in 400..499 -> {
                    val desc = TelegramFormatter.parseErrorDescription(body) ?: "HTTP $code"
                    TelegramSendResult.ClientError(code, desc)
                }
                else -> {
                    val desc = TelegramFormatter.parseErrorDescription(body) ?: "HTTP $code"
                    TelegramSendResult.TransientError(desc)
                }
            }
        } catch (e: IOException) {
            TelegramSendResult.TransientError(e.message ?: "Network error")
        } catch (t: Throwable) {
            TelegramSendResult.TransientError(t.message ?: "Unexpected error")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun getUpdates(
        botToken: String,
        offset: Long?,
        timeoutSeconds: Int,
        onConnectionOpened: (HttpURLConnection) -> Unit = {}
    ): TelegramPollResult {
        val cleanToken = botToken.trim()
        if (cleanToken.isEmpty() || cleanToken.any { it.isWhitespace() }) {
            return TelegramPollResult.ClientError(400, "Invalid Bot token")
        }

        val queryBuilder = StringBuilder("timeout=$timeoutSeconds")
        if (offset != null) {
            queryBuilder.append("&offset=").append(offset)
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://api.telegram.org/bot$cleanToken/getUpdates?$queryBuilder")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = (timeoutSeconds.coerceAtLeast(0) + 10) * 1000
                useCaches = false
            }
            onConnectionOpened(conn)

            val code = conn.responseCode
            val body = readResponseBody(conn, code in 200..299)
            when {
                code in 200..299 -> {
                    val parsed = TelegramFormatter.parseUpdates(body)
                    if (parsed != null && parsed.ok) {
                        TelegramPollResult.Success(parsed.result)
                    } else {
                        TelegramPollResult.TransientError(parsed?.description ?: "Invalid response")
                    }
                }
                code == 409 -> {
                    val desc = TelegramFormatter.parseErrorDescription(body) ?: "Conflict (409)"
                    TelegramPollResult.Conflict409(desc)
                }
                code == 429 -> {
                    val retryAfter = (TelegramFormatter.parseRetryAfterSeconds(body) ?: 5L)
                        .coerceIn(1L, 120L)
                    TelegramPollResult.RateLimited(retryAfter)
                }
                code in 400..499 -> {
                    val desc = TelegramFormatter.parseErrorDescription(body) ?: "HTTP $code"
                    TelegramPollResult.ClientError(code, desc)
                }
                else -> {
                    val desc = TelegramFormatter.parseErrorDescription(body) ?: "HTTP $code"
                    TelegramPollResult.TransientError(desc)
                }
            }
        } catch (e: IOException) {
            TelegramPollResult.TransientError(e.message ?: "Network error")
        } catch (t: Throwable) {
            TelegramPollResult.TransientError(t.message ?: "Unexpected error")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, isSuccess: Boolean): String {
        val stream = (if (isSuccess) conn.inputStream else conn.errorStream) ?: return ""
        return runCatching {
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
    }
}
