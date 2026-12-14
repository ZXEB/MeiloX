package com.ljyh.mei.playback

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.ljyh.mei.BuildConfig
import com.ljyh.mei.source.api.ProviderIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// Never retain raw responses, account data, song IDs or error messages.
internal object PlaybackDiagnostics {
    private val events = MutableStateFlow<List<String>>(emptyList())
    val history = events.asStateFlow()

    fun clear() { events.value = emptyList() }

    fun record(provider: String?, startedAt: Long, message: String) {
        if (!BuildConfig.DEBUG || provider != ProviderIds.NETEASE) return
        val time = java.time.Instant.ofEpochMilli(startedAt)
            .atZone(java.time.ZoneId.systemDefault()).toLocalTime().withNano(0)
        events.update { (listOf("$time  $message") + it).take(12) }
    }

    fun describe(result: JsonElement): String {
        if (!result.isJsonObject) return "无有效回执"
        val response = result.asJsonObject
        val file = response.get("ncbl")?.takeIf { it.isJsonObject }?.asJsonObject
        val status = when {
            file == null -> "未知"
            file.flag("skipped") -> "跳过"
            file.flag("fileAccepted") -> "已接收"
            else -> "未确认接收"
        }
        return "Weblog ${response.code("httpStatus")}/${response.code("code")} · NCBL $status" +
            if (file != null && !file.flag("skipped")) " ${file.code("httpStatus")}/${file.code("businessCode")}" else ""
    }

    private fun JsonObject.flag(key: String) = get(key)?.let {
        it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && it.asBoolean
    } == true

    private fun JsonObject.code(key: String) = get(key)?.takeIf { it.isJsonPrimitive }
        ?.asString?.toIntOrNull()?.toString() ?: "?"
}
