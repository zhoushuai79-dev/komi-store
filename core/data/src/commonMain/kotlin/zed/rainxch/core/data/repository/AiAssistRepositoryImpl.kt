package zed.rainxch.core.data.repository

import eu.anifantakis.lib.ksafe.KSafe
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import zed.rainxch.core.data.network.TranslationClientProvider
import zed.rainxch.core.data.secure.safeGet
import zed.rainxch.core.data.secure.safePut
import zed.rainxch.core.domain.repository.AiAssistNotConfiguredException
import zed.rainxch.core.domain.repository.AiAssistRepository
import zed.rainxch.core.domain.repository.AiProjectSummaryRequest
import zed.rainxch.core.domain.repository.TweaksRepository

class AiAssistRepositoryImpl(
    private val clientProvider: TranslationClientProvider,
    private val tweaksRepository: TweaksRepository,
    private val ksafe: KSafe,
) : AiAssistRepository {
    private val httpClient: HttpClient get() = clientProvider.client

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    private val mutex = Mutex()
    private var translationsCache: MutableMap<String, String>? = null
    private var summariesCache: MutableMap<String, String>? = null

    override fun isChineseEnabled(): Flow<Boolean> =
        combine(tweaksRepository.getAiApiKey(), tweaksRepository.getAiChineseEnabled()) { key, enabled ->
            key.isNotBlank() && enabled
        }

    override fun isSummaryEnabled(): Flow<Boolean> =
        combine(tweaksRepository.getAiApiKey(), tweaksRepository.getAiSummaryEnabled()) { key, enabled ->
            key.isNotBlank() && enabled
        }

    override suspend fun translateToChinese(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.length < MIN_TRANSLATABLE_LENGTH) return null
        if (looksChinese(trimmed)) return null
        if (!isChineseEnabled().first()) return null

        cachedTranslation(trimmed)?.let { return it }

        val translated =
            runCatching {
                chat(
                    system = TRANSLATE_SYSTEM_PROMPT,
                    user = trimmed,
                )
            }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        storeTranslation(trimmed, translated)
        return translated
    }

    override suspend fun summarizeProject(request: AiProjectSummaryRequest): String {
        if (!isSummaryEnabled().first()) throw AiAssistNotConfiguredException()

        val cacheKey = request.fullName.lowercase()
        cachedSummary(cacheKey)?.let { return it }

        val readme = request.readmeMarkdown.orEmpty().take(README_LIMIT)
        val user =
            buildString {
                appendLine("项目全名：${request.fullName}")
                request.description?.takeIf { it.isNotBlank() }?.let { appendLine("项目简介：$it") }
                if (request.topics.isNotEmpty()) appendLine("标签：${request.topics.joinToString(", ")}")
                appendLine("README 节选：")
                appendLine(if (readme.isBlank()) "（无 README）" else readme)
            }

        val summary =
            chat(
                system = SUMMARY_SYSTEM_PROMPT,
                user = user,
            ).trim()

        if (summary.isEmpty()) throw RuntimeException("AI returned an empty summary")
        storeSummary(cacheKey, summary)
        return summary
    }

    private suspend fun chat(
        system: String,
        user: String,
    ): String {
        val apiKey = tweaksRepository.getAiApiKey().first().trim()
        if (apiKey.isEmpty()) throw AiAssistNotConfiguredException()

        val baseUrl = tweaksRepository.getAiBaseUrl().first().trim().ifEmpty { DEFAULT_BASE_URL }.trimEnd('/')
        val model = tweaksRepository.getAiModel().first().trim().ifEmpty { DEFAULT_MODEL }

        val body =
            buildJsonObject {
                put("model", model)
                put("temperature", 0.2)
                put("stream", false)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "system")
                                put("content", system)
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", user)
                            },
                        )
                    },
                )
            }

        val response =
            httpClient.post("$baseUrl/chat/completions") {
                header("Authorization", "Bearer $apiKey")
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
            throw RuntimeException("AI HTTP ${response.status.value}: ${message ?: raw.take(200)}")
        }

        val content =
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
        return content ?: throw RuntimeException("AI response missing message content")
    }

    private suspend fun cachedTranslation(text: String): String? =
        mutex.withLock {
            val map = translationsCache ?: loadCache(KEY_TRANSLATIONS).also { translationsCache = it }
            map[text]
        }

    private suspend fun storeTranslation(
        text: String,
        translated: String,
    ) {
        mutex.withLock {
            val map = translationsCache ?: loadCache(KEY_TRANSLATIONS).also { translationsCache = it }
            map[text] = translated
            persist(KEY_TRANSLATIONS, map)
        }
    }

    private suspend fun cachedSummary(key: String): String? =
        mutex.withLock {
            val map = summariesCache ?: loadCache(KEY_SUMMARIES).also { summariesCache = it }
            map[key]
        }

    private suspend fun storeSummary(
        key: String,
        summary: String,
    ) {
        mutex.withLock {
            val map = summariesCache ?: loadCache(KEY_SUMMARIES).also { summariesCache = it }
            map[key] = summary
            persist(KEY_SUMMARIES, map)
        }
    }

    private suspend fun loadCache(key: String): MutableMap<String, String> {
        val raw = ksafe.safeGet(key, "")
        if (raw.isBlank()) return linkedMapOf()
        return runCatching {
            json
                .parseToJsonElement(raw)
                .jsonObject
                .mapValuesTo(linkedMapOf()) { it.value.jsonPrimitive.content }
        }.getOrElse { linkedMapOf() }
    }

    private suspend fun persist(
        key: String,
        map: Map<String, String>,
    ) {
        val trimmed =
            if (map.size > MAX_CACHE_ENTRIES) {
                map.entries.toList().takeLast(MAX_CACHE_ENTRIES).associate { it.key to it.value }
            } else {
                map
            }
        val payload =
            buildJsonObject {
                trimmed.forEach { (k, v) -> put(k, v) }
            }
        ksafe.safePut(key, payload.toString())
    }

    private fun looksChinese(text: String): Boolean {
        var cjk = 0
        var latin = 0
        for (ch in text) {
            when {
                ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF -> cjk++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
            }
        }
        return cjk > 0 && cjk * 2 >= latin
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_MODEL = "deepseek-chat"
        const val MIN_TRANSLATABLE_LENGTH = 8
        const val README_LIMIT = 6000
        const val MAX_CACHE_ENTRIES = 800
        const val KEY_TRANSLATIONS = "ai_translation_cache"
        const val KEY_SUMMARIES = "ai_summary_cache"

        const val TRANSLATE_SYSTEM_PROMPT =
            "你是软件商店的本地化助手。把用户给出的应用简介翻译成简体中文，只输出译文本身，" +
                "保留产品名、版本号、协议名等专有名词原文，不要添加解释、引号或多余说明。"

        const val SUMMARY_SYSTEM_PROMPT =
            "你是软件商店的项目分析助手。根据项目名称、简介、标签和 README 节选，输出一份简体中文的项目解读报告，" +
                "让不熟悉英文的用户一眼看懂它是干什么用的。严格使用下面的纯文本结构，不要使用 Markdown 标题或代码块：\n" +
                "一句话结论：<这个项目是做什么的>\n" +
                "主要功能：\n" +
                "• <功能点1>\n" +
                "• <功能点2>\n" +
                "• <功能点3>\n" +
                "适合谁用：<适用人群或场景>\n" +
                "支持平台：<从 README 判断的平台，没有就写未知>\n" +
                "注意事项：<安装或使用上要注意的点，没有就写无>\n" +
                "总长度控制在 200 字以内，内容必须来自给定材料，不要编造。"
    }
}
