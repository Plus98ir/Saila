package com.v2ray.ang.handler

import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SailaReporterTest {

    private fun wsProfile() = ProfileItem(configType = EConfigType.VLESS).apply {
        subscriptionId = "sub-guid"
        server = " 104.24.80.134 "
        serverPort = "443"
        network = "ws"
        host = "ui.ggcore.ir"
        sni = "ui.ggcore.ir"
        path = "/developerbackend?ed=2048"
        password = "11111111-2222-4333-8444-555555555555"
    }

    @Test
    fun `a result names the config by where it connects, never by its id`() {
        val r = SailaReporter.toResult(wsProfile(), 312, 1_000)!!
        assertEquals(
            SailaReporter.TestResult(
                t = 1_000, proto = "vless", address = "104.24.80.134", port = 443, network = "ws",
                sni = "ui.ggcore.ir", host = "ui.ggcore.ir", path = "/developerbackend?ed=2048",
                ok = true, ms = 312, reason = "",
            ),
            r,
        )
        assertFalse(com.v2ray.ang.util.JsonUtil.toJson(r).contains("11111111"))
    }

    @Test
    fun `a failed test is reported as fail with no latency`() {
        val r = SailaReporter.toResult(wsProfile(), -1, 1_000)!!
        assertFalse(r.ok)
        assertEquals(0, r.ms)
        assertEquals("fail", r.reason)
    }

    @Test
    fun `grpc reports its service name as the path`() {
        val p = wsProfile().apply { network = "grpc"; serviceName = "grpc-svc"; path = null }
        assertEquals("grpc-svc", SailaReporter.toResult(p, 100, 1)!!.path)
    }

    @Test
    fun `untested, local and broken servers are not reported`() {
        assertNull(SailaReporter.toResult(wsProfile(), 0, 1))
        assertNull(SailaReporter.toResult(wsProfile().apply { subscriptionId = "" }, 100, 1))
        assertNull(SailaReporter.toResult(wsProfile().apply { serverPort = "x" }, 100, 1))
        assertNull(SailaReporter.toResult(wsProfile().apply { server = " " }, 100, 1))
        assertNull(SailaReporter.toResult(ProfileItem(configType = EConfigType.CUSTOM).apply { subscriptionId = "s" }, 100, 1))
    }

    // Every server failing usually means the phone was offline, not that all configs died.
    @Test
    fun `a round where nothing worked is dropped unless the internet was proven`() {
        assertFalse(SailaReporter.shouldRecordRound(listOf("a" to -1L, "b" to -1L), internetProven = false))
        assertTrue(SailaReporter.shouldRecordRound(listOf("a" to -1L), internetProven = true))
        assertTrue(SailaReporter.shouldRecordRound(listOf("a" to -1L, "b" to 250L), internetProven = false))
        assertFalse(SailaReporter.shouldRecordRound(emptyList(), internetProven = true))
    }

    @Test
    fun `the report url is the sub link plus report, without query or fragment`() {
        assertEquals("https://sub.example.com:2096/sub/abc123/report", SailaReporter.reportUrl("https://sub.example.com:2096/sub/abc123?format=json#My%20sub"))
        assertEquals("https://sub.example.com/json/abc123/report", SailaReporter.reportUrl(" https://sub.example.com/json/abc123/ "))
        assertNull(SailaReporter.reportUrl("https://sub.example.com"))
        assertNull(SailaReporter.reportUrl("ftp://sub.example.com/sub/abc"))
        assertNull(SailaReporter.reportUrl("not a url"))
    }
}
