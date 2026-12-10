package com.transmitther

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

class TransmittherApp : Application() {
    override fun onCreate() {
        super.onCreate()
        I18n.initialize(this)
    }
}

/** Use Android resources in UI and background services, including isolated processes. */
object I18n {
    private lateinit var application: Context
    fun initialize(context: Context) { application = context.applicationContext }
    fun language(context: Context): String = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getString("app_language", "system")?.takeIf { it in listOf("ru", "en") } ?: "system"

    fun localized(context: Context): Context {
        val language = language(context)
        if (language == "system") return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(language))
        return context.createConfigurationContext(config)
    }

    fun text(id: Int, vararg args: Any): String = localized(application).getString(id, *args)

    // Older native libraries report these two errors in Russian. Keep diagnostic detail.
    fun message(raw: String): String = when {
        raw == "Источники не ответили за минуту. Проверьте ссылку и подключение." -> text(R.string.peer_timeout)
        raw.startsWith("Не удалось получить информацию: ") -> text(R.string.metadata_error, raw.substringAfter(": "))
        else -> raw
    }
}
