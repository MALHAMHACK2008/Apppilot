package com.apppilot.ai.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("apppilot_settings", Context.MODE_PRIVATE)

    fun load(): AiSettings {
        val providerName = prefs.getString("provider", AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        val provider = runCatching { AiProvider.valueOf(providerName) }.getOrDefault(AiProvider.GEMINI)
        return AiSettings(
            provider = provider,
            apiKey = prefs.getString("api_key", "") ?: "",
            model = prefs.getString("model", provider.defaultModel) ?: provider.defaultModel,
            baseUrl = prefs.getString("base_url", provider.defaultBaseUrl) ?: provider.defaultBaseUrl
        )
    }

    fun save(settings: AiSettings) {
        prefs.edit()
            .putString("provider", settings.provider.name)
            .putString("api_key", settings.apiKey.trim())
            .putString("model", settings.model.trim().ifEmpty { settings.provider.defaultModel })
            .putString("base_url", settings.baseUrl.trim().ifEmpty { settings.provider.defaultBaseUrl })
            .apply()
    }
}
