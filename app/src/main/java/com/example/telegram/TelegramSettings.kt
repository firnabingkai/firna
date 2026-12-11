package com.example.telegram

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

@JsonClass(generateAdapter = true)
data class TelegramSettings(
    val phoneName: String = "",
    val botToken: String = "",
    val chatId: String = "",
    val enabled: Boolean = false
) {
    fun normalized(): TelegramSettings = copy(
        phoneName = phoneName.trim(),
        botToken = botToken.trim(),
        chatId = chatId.trim()
    )

    fun isReadyToSend(): Boolean {
        val clean = normalized()
        return clean.enabled && clean.botToken.isNotEmpty() && clean.chatId.isNotEmpty()
    }

    fun hasCredentials(): Boolean {
        val clean = normalized()
        return clean.botToken.isNotEmpty() && clean.chatId.isNotEmpty()
    }

    fun effectivePhoneName(fallback: String = "HP"): String {
        val clean = phoneName.trim()
        return clean.ifEmpty { fallback }
    }

    companion object {
        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        private val adapter = moshi.adapter(TelegramSettings::class.java).indent("  ")

        fun toJson(settings: TelegramSettings): String = adapter.toJson(settings.normalized())

        fun fromJson(json: String): TelegramSettings? =
            runCatching { adapter.fromJson(json)?.normalized() }.getOrNull()
    }
}

class TelegramSettingsStore(private val filesDir: File) {

    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val settingsFile: File
        get() = File(filesDir, FILE_NAME)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<TelegramSettings> = _settings.asStateFlow()

    fun load(): TelegramSettings {
        val loaded = runCatching {
            if (!settingsFile.exists()) {
                TelegramSettings()
            } else {
                TelegramSettings.fromJson(settingsFile.readText(Charsets.UTF_8)) ?: TelegramSettings()
            }
        }.getOrDefault(TelegramSettings()).normalized()
        return loaded
    }

    fun reload(): TelegramSettings {
        val loaded = load()
        _settings.value = loaded
        return loaded
    }

    fun save(settings: TelegramSettings): TelegramSettings {
        val clean = settings.normalized()
        runCatching {
            if (!filesDir.exists()) filesDir.mkdirs()
            settingsFile.writeText(TelegramSettings.toJson(clean), Charsets.UTF_8)
        }
        _settings.value = clean
        return clean
    }

    companion object {
        const val FILE_NAME = "telegram_settings.json"
    }
}
