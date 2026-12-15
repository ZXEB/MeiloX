package com.ljyh.mei.playback

import com.ljyh.mei.data.model.melox.ListeningStatsBin
import com.ljyh.mei.data.model.melox.ListeningStatsPeriod
import com.ljyh.mei.data.model.melox.ListeningStatsReport
import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningProbeTest {
    private val now = Instant.parse("2026-12-13T16:01:00Z").toEpochMilli()
    private val probe = ListeningProbe()
    private fun report(minutes: Long, date: String = "2026-12-14") = ListeningStatsReport(
        ListeningStatsPeriod.Week, now - 86_400_000, now, minutes + 9, 2,
        listOf(ListeningStatsBin("2026-12-13", 9), ListeningStatsBin(date, minutes)), true,
    )

    @Test fun dailyChangeCanPrecedeLifetimeChange() {
        probe.sample(report(33), 1000, now)
        val result = probe.sample(report(38), 1000, now)
        assertTrue(result.contains("今日 38 分钟，较基准变化 5 分钟"))
        assertTrue(result.contains("较基准变化 0 秒"))
    }

    @Test fun failuresDoNotResetEitherBaseline() {
        probe.sample(report(33), 1000, now)
        assertTrue(probe.sample(null, null, now).contains("暂不可用"))
        val result = probe.sample(report(37), 1276, now)
        assertTrue(result.contains("变化 4 分钟"))
        assertTrue(result.contains("变化 276 秒"))
    }

    @Test fun historicalOrMissingDayIsNotZero() {
        assertTrue(probe.sample(report(12).copy(isCurrent = false), null, now).contains("今日时长暂不可用"))
        assertTrue(probe.sample(report(12, "2026-12-15"), null, now).contains("今日时长暂不可用"))
        assertTrue(probe.sample(report(33), null, now).contains("今日基准 33 分钟"))
    }

    @Test fun midnightResetsOnlyDailyBaseline() {
        probe.sample(report(33), 1000, now)
        val result = probe.sample(report(1, "2026-12-15"), 1060, now + 86_400_000)
        assertTrue(result.contains("已跨日，今日基准 1 分钟"))
        assertTrue(result.contains("变化 60 秒"))
    }
}
