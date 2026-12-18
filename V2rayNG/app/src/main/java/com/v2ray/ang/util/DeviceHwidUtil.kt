package com.v2ray.ang.util

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.v2ray.ang.AngApplication
import com.v2ray.ang.AppConfig
import com.v2ray.ang.handler.MmkvManager
import java.util.UUID

/**
 * Saila: builds standard subscription HWID headers (x-hwid, x-device-os, x-ver-os, x-device-model).
 */
object DeviceHwidUtil {
    private const val PREF_FALLBACK_HWID = "pref_saila_fallback_hwid"

    fun isEnabled(): Boolean = MmkvManager.decodeSettingsBool(AppConfig.PREF_SEND_HWID, true)

    fun buildHeaders(context: Context? = runCatching { AngApplication.application }.getOrNull()): Map<String, String> {
        val hwid = sanitizeHeaderValue(getDeviceId(context))
        val osVersion = sanitizeHeaderValue(Build.VERSION.RELEASE.orEmpty())
        val model = sanitizeHeaderValue(formatDeviceModel(Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty()))

        val map = LinkedHashMap<String, String>(4)
        if (hwid.isNotEmpty()) map["x-hwid"] = hwid
        map["x-device-os"] = "Android"
        if (osVersion.isNotEmpty()) map["x-ver-os"] = osVersion
        if (model.isNotEmpty()) map["x-device-model"] = model
        return map
    }

    @SuppressLint("HardwareIds")
    private fun getDeviceId(context: Context?): String {
        val androidId = runCatching {
            context?.contentResolver?.let {
                Settings.Secure.getString(it, Settings.Secure.ANDROID_ID)
            }
        }.getOrNull()?.trim()

        if (!androidId.isNullOrBlank() && !androidId.equals("9774d56d682e549c", ignoreCase = true)) {
            return androidId
        }

        val saved = runCatching { MmkvManager.decodeSettingsString(PREF_FALLBACK_HWID) }.getOrNull()
        if (!saved.isNullOrBlank()) return saved

        val generated = UUID.randomUUID().toString().replace("-", "")
        runCatching { MmkvManager.encodeSettings(PREF_FALLBACK_HWID, generated) }
        return generated
    }

    internal fun formatDeviceModel(manufacturer: String, model: String): String {
        val mfg = manufacturer.trim()
        val mdl = model.trim()
        if (mfg.isEmpty()) return mdl
        if (mdl.isEmpty()) return mfg
        return if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl"
    }

    /** Strips control / non-ASCII chars so OkHttp header validation never rejects a device name. */
    internal fun sanitizeHeaderValue(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value.trim()) {
            if (ch.code in 0x20..0x7E) {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }
}
