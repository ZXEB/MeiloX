package com.ljyh.mei.playback

import android.util.Log
import com.google.gson.JsonElement
import com.ljyh.mei.BuildConfig
import com.ljyh.mei.source.api.ProviderIds
import com.google.gson.JsonObject
import com.ljyh.mei.source.api.ContentRef
import com.ljyh.mei.source.api.TrackRef
import com.ljyh.mei.source.core.BoundSourceFeatures
import com.ljyh.mei.utils.log.logPlaybackHistory
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Serializes provider-owned platform reports independently of local playback history. */
internal class PlaybackHistoryReporter(private val bind: suspend (String, String) -> BoundSourceFeatures) {
    private class ActivePlayback(
        val mediaId: String,
        val startedAtMs: Long,
        val provider: String,
        val parameters: JsonObject,
        val owner: Deferred<BoundSourceFeatures>,
    )

    private val reporterJob = SupervisorJob()
    private val scope = CoroutineScope(reporterJob + Dispatchers.IO)
    private val lock = Any()
    private var activePlayback: ActivePlayback? = null
    private var submissionJob: Job? = null
    private var closed = false

    fun recordStart(mediaId: String, ref: TrackRef, startedAtMs: Long, title: String,
        artist: String, durationMs: Long?, origin: ContentRef? = null, selectedByUser: Boolean = false) {
        synchronized(lock) {
            if (closed || activePlayback?.let { it.mediaId == mediaId && it.startedAtMs == startedAtMs } == true) return
            // Freeze the origin now. The queue can change before the end report runs.
            val source = playbackHistoryOrigin(ref, origin)
            val parameters = JsonObject().apply {
                addProperty("songId", ref.trackId)
                addProperty("sourceId", source.id)
                addProperty("source", source.type)
                addProperty("startedAtMs", startedAtMs)
                addProperty("title", title)
                addProperty("artist", artist)
                durationMs?.takeIf { it > 0 }?.let { addProperty("durationMs", it) }
            }
            // Capture the playing account before waiting behind a previous track's report.
            val binding = scope.async(start = CoroutineStart.UNDISPATCHED) {
                bind(ref.providerId, "playback:${UUID.randomUUID()}")
            }
            val playback = ActivePlayback(mediaId, startedAtMs, ref.providerId, parameters, binding)
            activePlayback = playback
            if (selectedByUser) {
                enqueueLocked("selection", playback) {
                    val owner = binding.await()
                    if (!owner.supports("history", "recordPlaybackSelection")) return@enqueueLocked null
                    owner.invoke("history", "recordPlaybackSelection", parameters)
                }
            }
            enqueueLocked("start", playback) {
                val owner = binding.await()
                if (!owner.supports("history", "recordPlaybackStart")) return@enqueueLocked null
                owner.invoke("history", "recordPlaybackStart", parameters)
            }
        }
    }

    fun recordDuration(completed: CompletedPlaybackHistorySession, endedAtMs: Long): Boolean {
        synchronized(lock) {
            if (closed) return false
            val playback = activePlayback?.takeIf {
                it.mediaId == completed.mediaId && it.startedAtMs == completed.startedAtMs
            } ?: return false
            activePlayback = null
            enqueueLocked("duration", playback, completed.playedDurationMs) {
                val owner = playback.owner.await()
                if (!owner.supports("history", "recordPlaybackDuration")) return@enqueueLocked null
                val parameters = playback.parameters.deepCopy().apply {
                    addProperty("timeSeconds", completed.playedDurationMs.coerceAtLeast(0L) / 1_000L)
                    addProperty("playedDurationMs", completed.playedDurationMs.coerceAtLeast(0L))
                    addProperty("endedAtMs", endedAtMs)
                    addProperty("endReason", completed.endReason)
                }
                owner.invoke("history", "recordPlaybackDuration", parameters)
            }
            return true
        }
    }

    /** Starts a non-blocking drain and rejects all future events. */
    fun close() {
        val pending = synchronized(lock) {
            if (closed) return
            closed = true
            submissionJob
        }
        if (pending == null) { reporterJob.cancel(); return }
        scope.launch { pending.join(); reporterJob.cancel() }
    }

    private fun enqueueLocked(operation: String, playback: ActivePlayback, playedMs: Long? = null,
        block: suspend () -> JsonElement?) {
        val previous = submissionJob
        submissionJob = scope.launch {
            previous?.join()
            val debug = BuildConfig.DEBUG && playback.provider == ProviderIds.NETEASE
            fun report(status: String) {
                if (!debug) return
                val label = when (operation) {
                    "selection" -> "点播"
                    "start" -> "开始"
                    else -> "结束 ${(playedMs ?: 0L) / 1000L} 秒"
                }
                PlaybackDiagnostics.record(playback.provider, playback.startedAtMs,
                    label + " · " + playback.parameters.get("source").asString + " · " + status)
            }
            try {
                val result = block()
                if (debug) report(result?.let(PlaybackDiagnostics::describe) ?: "插件不支持")
            } catch (cancelled: CancellationException) {
                report("已取消")
                throw cancelled
            } catch (error: Exception) {
                report("调用异常")
                logPlaybackHistory(Log.WARN, "Source playback history unavailable action=%s exceptionType=%s",
                    operation, error.javaClass.simpleName)
            }
        }
    }
}
