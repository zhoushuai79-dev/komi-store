package zed.rainxch.details.data.translation

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import zed.rainxch.details.domain.model.TranslationResult

internal class AiTranslator(
    private val httpClient: () -> HttpClient,
    private val json: Json,
    private val apiKey: String,
    private val baseUrl: String,
    private val model: String,
) : Translator {
    override val maxChunkSize: Int = 3_000

    override suspend fun translate(
        text: String,
        targetLanguage: String,
        sourceLanguage: String,
    ): TranslationResult {
        if (apiKey.isBlank()) {
            throw TranslationProviderNotConfiguredException("AI API Key is not configured")
        }

        val resolvedBaseUrl = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
        val resolvedModel = model.trim().ifBlank { DEFAULT_MODEL }

        val body =
            buildJsonObject {
                put("model", resolvedModel)
                put("temperature", 0.2)
                put("stream", false)
                putJsonArray("messages") {
                    addJsonObject {
                        put("role", "system")
                        put("content", systemPrompt(targetLanguage, sourceLanguage))
                    }
                    addJsonObject {
                        put("role", "user")
                        put("content", text)
                    }
                }
            }

        val response =
            httpClient().post("$resolvedBaseUrl/chat/completions") {
                header("Authorization", "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }

        val raw = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val message =
                runCatching {
                    json
                        .parseToJsonElement(raw)
                        .jsonObject["error"]
                        ?.jsonObject
                        ?.get("message")
                        ?.jsonPrimitive
                        ?.content
                }.getOrNull()
            throw RuntimeException(
                "AI HTTP ${response.status.value}: ${message ?: raw.take(200)}",
            )
        }

        val content =
            runCatching {
                json
                    .parseToJsonElement(raw)
                    .jsonObject["choices"]
                    ?.jsonArray
                    ?.firstOrNull()
                    ?.jsonObject
                    ?.get("message")
                    ?.jsonObject
                    ?.get("content")
                    ?.jsonPrimitive
                    ?.content
            }.getOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: throw RuntimeException("AI response missing message content")

        return TranslationResult(
            translatedText = content,
            detectedSourceLanguage = sourceLanguage.takeIf { it.isNotBlank() && it != "auto" },
        )
    }

    private fun systemPrompt(
        targetLanguage: String,
        sourceLanguage: String,
    ): String =
        buildString {
            append("你是软件商店的本地化助手。把用户给出的文本翻译成目标语言（语言代码：")
            append(targetLanguage.ifBlank { "zh" })
            append("）。")
            if (sourceLanguage.isNotBlank() && sourceLanguage != "auto") {
                append("原文语言代码：$sourceLanguage。")
            }
            append("保留 Markdown 结构、代码块、链接、占位符（形如 ⟦TR_0_END⟧）、产品名、版本号与专有名词原文，")
            append("只输出译文本身，不要添加解释、引号或任何多余说明。")
        }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_MODEL = "deepseek-chat"
    }
}
