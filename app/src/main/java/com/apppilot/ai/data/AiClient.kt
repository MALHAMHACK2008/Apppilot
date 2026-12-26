package com.apppilot.ai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun askAssistant(
        settings: AiSettings,
        app: SelectedAppInfo,
        screenSnapshot: String,
        history: List<ChatMessage>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى إدخال مفتاح API أولاً في تبويب الإعدادات."))
        }

        val systemPrompt = buildSystemPrompt(app, screenSnapshot)

        runCatching {
            when (settings.provider) {
                AiProvider.GEMINI -> callGemini(settings, systemPrompt, history)
                AiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(settings, systemPrompt, history)
            }
        }
    }

    private fun buildSystemPrompt(app: SelectedAppInfo, screenSnapshot: String): String {
        val permsText = if (app.permissions.isEmpty()) {
            "لا توجد صلاحيات مقروءة"
        } else {
            app.permissions.take(15).joinToString(", ") { it.substringAfterLast('.') }
        }
        val screenSection = if (screenSnapshot.isBlank()) {
            "لم يتم التقاط محتوى شاشة حالي بعد (يمكن للمستخدم تفعيل خدمة إمكانية الوصول)."
        } else {
            "عناصر الشاشة الحالية الملتقطة:\n$screenSnapshot"
        }

        return """
            أنت مساعد ذكي باللغة العربية يعمل داخل تطبيق أندرويد.
            المستخدم اختار التطبيق التالي ويريد منك أن تسأله وتفهم ماذا يريد أن يفعل فيه، ثم ترشده خطوة بخطوة بوضوح واختصار:
            - اسم التطبيق: ${app.name}
            - الحزمة (Package): ${app.packageName}
            - الإصدار: ${app.versionName}
            - المصدر: ${if (app.source == AppSource.INSTALLED) "تطبيق مثبت" else "ملف APK (${app.apkFileName ?: ""})"}
            - أبرز الصلاحيات: $permsText

            $screenSection

            القواعد:
            1. ابدأ دائماً بسؤال واضح أو 2-3 خيارات قصيرة لفهم هدف المستخدم داخل هذا التطبيق.
            2. أجب باللغة العربية بأسلوب مباشر ومبسط.
            3. إذا طلب المستخدم تنفيذ مهمة حساسة (مثل الدفع، حذف بيانات، إرسال رسائل)، اطلب تأكيده الصريح قبل أي خطوة.
        """.trimIndent()
    }

    private fun callGemini(
        settings: AiSettings,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val base = settings.baseUrl.trimEnd('/')
        val url = "$base/v1beta/models/${settings.model}:generateContent?key=${settings.apiKey}"

        val contents = JSONArray()
        for (msg in history) {
            val role = if (msg.role == ChatRole.USER) "user" else "model"
            val parts = JSONArray().put(JSONObject().put("text", msg.text))
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }
        if (contents.length() == 0) {
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "عرّفني بإيجاز بهذا التطبيق واسألني شو بدي أعمل فيه.")))
            )
        }

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            .put("contents", contents)

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("خطأ من Gemini API (${response.code}): ${body.take(260)}")
            }
            val json = JSONObject(body)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("لم يرجع الذكاء الاصطناعي أي رد.")
            val text = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("الرد فارغ من النموذج.")
            return text
        }
    }

    private fun callOpenAiCompatible(
        settings: AiSettings,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val base = settings.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        for (msg in history) {
            val role = if (msg.role == ChatRole.USER) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", msg.text))
        }
        if (history.isEmpty()) {
            messages.put(
                JSONObject()
                    .put("role", "user")
                    .put("content", "عرّفني بإيجاز بهذا التطبيق واسألني شو بدي أعمل فيه.")
            )
        }

        val payload = JSONObject()
            .put("model", settings.model)
            .put("messages", messages)

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${settings.apiKey}")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("خطأ من API (${response.code}): ${body.take(260)}")
            }
            val json = JSONObject(body)
            val text = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("الرد فارغ من النموذج.")
            return text
        }
    }
}
