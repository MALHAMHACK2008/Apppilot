package com.apppilot.ai.data

data class SelectedAppInfo(
    val name: String,
    val packageName: String,
    val versionName: String,
    val source: AppSource,
    val permissions: List<String> = emptyList(),
    val apkFileName: String? = null
)

enum class AppSource {
    INSTALLED,
    APK_FILE
}

data class ChatMessage(
    val role: ChatRole,
    val text: String
)

enum class ChatRole {
    USER,
    ASSISTANT
}

enum class AiProvider(val label: String, val defaultModel: String, val defaultBaseUrl: String) {
    GEMINI(
        label = "Google Gemini API",
        defaultModel = "gemini-2.0-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com"
    ),
    OPENAI_COMPATIBLE(
        label = "OpenAI-Compatible API",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1"
    )
}

data class AiSettings(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val model: String = AiProvider.GEMINI.defaultModel,
    val baseUrl: String = AiProvider.GEMINI.defaultBaseUrl
)
