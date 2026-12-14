package com.ljyh.mei.playback

import com.ljyh.mei.data.model.melox.ListeningStatsPeriod
import com.ljyh.mei.data.model.melox.ListeningStatsReport
import java.time.Instant
import java.time.ZoneId

/** The daily report and the lifetime counter can update independently. */
internal class ListeningProbe {
    private var day: String? = null
    private var minutes: Long? = null
    private var seconds: Long? = null

    fun sample(report: ListeningStatsReport?, total: Long?, nowMs: Long): String {
        val today = Instant.ofEpochMilli(nowMs).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().toString()
        val current = report?.takeIf { it.period == ListeningStatsPeriod.Week && it.isCurrent }
            ?.bins?.singleOrNull { it.period == today }?.durationMinutes
        val daily = when {
            current == null -> "今日时长暂不可用"
            day != today -> {
                val prefix = if (day == null) "今日基准" else "已跨日，今日基准"
                day = today
                minutes = current
                "$prefix $current 分钟"
            }
            else -> "今日 $current 分钟，较基准变化 ${current - requireNotNull(minutes)} 分钟"
        }
        val lifetime = when {
            total == null -> "累计时长暂不可用"
            seconds == null -> {
                seconds = total
                "累计基准 $total 秒"
            }
            else -> "累计 $total 秒，较基准变化 ${total - requireNotNull(seconds)} 秒"
        }
        return "$daily\n$lifetime"
    }
}
