package com.ljyh.mei.playback

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackDiagnosticsTest {
    private fun describe(json: String) = PlaybackDiagnostics.describe(JsonParser.parseString(json))

    @Test fun separatesFileAcceptanceFromWeblogFailure() {
        assertEquals("Weblog 200/403 · NCBL 已接收 200/200", describe(
            """{"httpStatus":200,"code":403,"ncbl":{"fileAccepted":true,"httpStatus":200,"businessCode":200}}"""
        ))
    }

    @Test fun httpSuccessDoesNotProveFileAcceptance() {
        assertEquals("Weblog 200/200 · NCBL 未确认接收 200/200", describe(
            """{"httpStatus":200,"code":200,"ncbl":{"fileAccepted":false,"httpStatus":200,"businessCode":200}}"""
        ))
    }

    @Test fun skippedIsDistinctFromAbsent() {
        assertEquals("Weblog ?/? · NCBL 跳过", describe("""{"ncbl":{"skipped":true}}"""))
        assertEquals("无有效回执", describe("null"))
    }

    @Test fun malformedResultsCannotExposeRawValues() {
        assertEquals("Weblog ?/? · NCBL 未确认接收 ?/?", describe(
            """{"httpStatus":[],"code":"private","ncbl":{"error":"private","fileAccepted":"true","businessCode":{}}}"""
        ))
    }
}
