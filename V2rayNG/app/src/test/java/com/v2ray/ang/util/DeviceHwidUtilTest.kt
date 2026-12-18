package com.v2ray.ang.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeviceHwidUtilTest {

    @Test
    fun formatDeviceModel_avoidsDuplicateManufacturer() {
        assertEquals("Samsung SM-A556E", DeviceHwidUtil.formatDeviceModel("Samsung", "SM-A556E"))
        assertEquals("Google Pixel 8", DeviceHwidUtil.formatDeviceModel("Google", "Google Pixel 8"))
        assertEquals("samsung SM-A556E", DeviceHwidUtil.formatDeviceModel("Samsung", "samsung SM-A556E"))
        assertEquals("SM-A556E", DeviceHwidUtil.formatDeviceModel("", "SM-A556E"))
    }

    @Test
    fun sanitizeHeaderValue_stripsNonAsciiAndControlChars() {
        assertEquals("MyPC123", DeviceHwidUtil.sanitizeHeaderValue("  My\tPC\n123  "))
        assertEquals("Sadeq", DeviceHwidUtil.sanitizeHeaderValue("Sadeq صادق"))
    }

    @Test
    fun buildHeaders_returnsOsAndHwidEvenWithoutContext() {
        val headers = DeviceHwidUtil.buildHeaders(context = null)
        assertEquals("Android", headers["x-device-os"])
        assertTrue(!headers["x-hwid"].isNullOrBlank())
    }
}
