package com.v2ray.ang.handler

import com.v2ray.ang.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NotificationStatusIconTest {

    @Test
    fun `resolves idle when both uplink and downlink are below threshold`() {
        assertEquals(R.drawable.ic_stat_idle, NotificationManager.resolveStatusIcon(0L, 0L))
        assertEquals(R.drawable.ic_stat_idle, NotificationManager.resolveStatusIcon(511L, 511L))
    }

    @Test
    fun `resolves upload when only uplink reaches threshold`() {
        assertEquals(R.drawable.ic_stat_upload, NotificationManager.resolveStatusIcon(512L, 0L))
        assertEquals(R.drawable.ic_stat_upload, NotificationManager.resolveStatusIcon(4096L, 200L))
    }

    @Test
    fun `resolves download when only downlink reaches threshold`() {
        assertEquals(R.drawable.ic_stat_download, NotificationManager.resolveStatusIcon(0L, 512L))
        assertEquals(R.drawable.ic_stat_download, NotificationManager.resolveStatusIcon(200L, 8192L))
    }

    @Test
    fun `resolves active when both uplink and downlink reach threshold`() {
        assertEquals(R.drawable.ic_stat_active, NotificationManager.resolveStatusIcon(512L, 512L))
        assertEquals(R.drawable.ic_stat_active, NotificationManager.resolveStatusIcon(10240L, 65536L))
    }
}
