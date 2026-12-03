package com.anki.stepbystep.ai

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Small, dependency-free OpenAI client for the optional study coach.
 * The key is supplied at runtime from SecureAiKeyStore and is never bundled in the APK.
 */
class OpenAiCoachClient {
    enum class Mode(val title: String) {
        EXPLAIN("اشرح البطاقة"),
        EXAMPLE("أعطني مثالاً"),
        QUIZ("اختبرني")
    }

    suspend fun ask(
        apiKey: String,
        questionHtml: String,
        answerHtml: String,
        mode: Mode
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "لم تتم إضافة مفتاح OpenAI بعد" }

            val question = plainText(questionHtml).take(MAX_CARD_CHARS)
            val answer = plainText(answerHtml).take(MAX_CARD_CHARS)
            require(question.isNotBlank()) { "لا يوجد نص واضح في البطاقة لإرساله" }

            val request = JSONObject()
                .put("model", MODEL)
                .put("instructions", instructions(mode))
                .put("input", buildInput(question, answer, mode))
                .put("max_output_tokens", 700)

            val connection = (URL(RESPONSES_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("X-Client-Request-Id", UUID.randomUUID().toString())
            }

            try {
                connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
                val responseBody = (if (connection.responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                })?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (connection.responseCode !in 200..299) {
                    throw OpenAiException(errorMessage(connection.responseCode, responseBody))
                }

                val text = extractOutputText(JSONObject(responseBody))
                if (text.isBlank()) throw OpenAiException("لم يُرجع الوكيل نصاً قابلاً للعرض")
                text.trim()
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun buildInput(question: String, answer: String, mode: Mode): String = buildString {
        append("نوع الطلب: ").append(mode.title).append('\n')
        append("السؤال:\n").append(question).append('\n')
        append("الإجابة المرجعية:\n").append(answer.ifBlank { "غير متاحة" })
    }

    private fun instructions(mode: Mode): String = """
        أنت مدرب دراسة عربي داخل تطبيق Anki Step by Step.
        أجب بالعربية الواضحة وباختصار مفيد، ولا تخترع معلومات خارج البطاقة.
        لا تكشف الإجابة مباشرة قبل تقديم تفسير يساعد على الفهم.
        الطلب الحالي هو: ${mode.title}.
        إذا كان الطلب اختباراً، اطرح سؤالاً واحداً فقط ولا تعرض الحل إلا بعد أن يجيب المستخدم.
        استخدم فقرات قصيرة وقائمة نقطية عند الحاجة، ولا تستخدم Markdown معقداً.
    """.trimIndent()

    private fun extractOutputText(response: JSONObject): String {
        val output = response.optJSONArray("output") ?: return ""
        val parts = mutableListOf<String>()
        for (index in 0 until output.length()) {
            val item = output.optJSONObject(index) ?: continue
            if (item.optString("type") != "message") continue
            val content = item.optJSONArray("content") ?: continue
            for (contentIndex in 0 until content.length()) {
                val block = content.optJSONObject(contentIndex) ?: continue
                if (block.optString("type") == "output_text") {
                    parts += block.optString("text")
                }
            }
        }
        return parts.joinToString("\n").trim()
    }

    private fun errorMessage(code: Int, body: String): String {
        val apiMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrNull().orEmpty()
        return when (code) {
            401 -> "مفتاح OpenAI غير صالح أو منتهي"
            429 -> "تم تجاوز حد الاستخدام مؤقتاً — حاول بعد قليل"
            else -> apiMessage.ifBlank { "تعذر الاتصال بالوكيل (رمز $code)" }
        }
    }

    private fun plainText(html: String): String = Uri.decode(
        html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>|</div>|</li>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
    )

    private class OpenAiException(message: String) : Exception(message)

    private companion object {
        const val RESPONSES_URL = "https://api.openai.com/v1/responses"
        const val MODEL = "gpt-5.6-luna"
        const val MAX_CARD_CHARS = 6_000
    }
}
