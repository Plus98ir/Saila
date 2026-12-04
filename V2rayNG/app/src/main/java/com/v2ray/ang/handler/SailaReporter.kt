package com.v2ray.ang.handler

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import com.tencent.mmkv.MMKV
import com.v2ray.ang.AppConfig
import com.v2ray.ang.BuildConfig
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Saila operator reports: real-ping results of subscription servers, with the network they ran on,
 * sent to the subscription's panel (POST <sub url>/report) so the admin sees which config fails on
 * which operator. A separate owner from MmkvManager: its own queue store (one key per result, so
 * the test processes and the sender never rewrite each other) and its own WorkManager job.
 */
object SailaReporter {
    data class Network(
        val type: String,
        val operator: String = "",
        val mccmnc: String = "",
        val asn: Int = 0,
        val isp: String = "",
        val country: String = "",
    )

    data class TestResult(
        val t: Long,
        val proto: String,
        val address: String,
        val port: Int,
        val network: String,
        val sni: String,
        val host: String,
        val path: String,
        val ok: Boolean,
        val ms: Long,
        val reason: String,
    )

    data class Entry(val sub: String, val net: Network, val r: TestResult)

    data class Batch(val app: String, val platform: String, val network: Network, val results: List<TestResult>)

    private data class Isp(val asn: Int, val isp: String, val country: String)

    private const val QUEUE_ID = "SAILA_REPORTS"
    private const val TASK_NAME = "saila_report_send"
    private const val KEY_RESULT = "r_"
    private const val KEY_NO_PANEL = "np_"
    private const val KEY_LAST_SENT = "last_sent"
    private const val MAX_QUEUE = 1000
    private const val MAX_BATCH = 200
    private const val MAX_AGE_MS = 6L * 24 * 3600 * 1000
    private const val SEND_EVERY_MS = 10L * 60 * 1000
    private const val FIRST_SEND_DELAY_MS = 60_000L
    private const val BACKGROUND_EVERY_MS = 30L * 60 * 1000
    private const val NO_PANEL_PAUSE_MS = 24L * 3600 * 1000
    private const val TIMEOUT_MS = 15_000

    private val queue by lazy { MMKV.mmkvWithID(QUEUE_ID, MMKV.MULTI_PROCESS_MODE) }
    private val lastBackground = ConcurrentHashMap<String, Long>()

    fun isEnabled() = MmkvManager.decodeSettingsBool(AppConfig.PREF_SAILA_REPORTS, true)

    /** Turning reports off also drops what is still queued. */
    fun setEnabled(context: Context, on: Boolean) {
        MmkvManager.encodeSettings(AppConfig.PREF_SAILA_REPORTS, on)
        if (!on) {
            queue.clearAll()
            RemoteWorkManager.getInstance(context).cancelUniqueWork(TASK_NAME)
        }
    }

    /**
     * Queues one test round (guid to delay: > 0 ok, < 0 failed, 0 not tested). A round where nothing
     * worked is dropped unless [internetProven]: then the phone was most likely offline, not the
     * configs dead. [background] rounds (auto-switch) keep at most one ok and one failed result per
     * server every 30 minutes.
     */
    fun recordRound(
        context: Context,
        results: List<Pair<String, Long>>,
        background: Boolean = false,
        internetProven: Boolean = false,
    ) {
        if (!isEnabled() || !shouldRecordRound(results, internetProven)) return
        try {
            val now = System.currentTimeMillis()
            val net = currentNetwork(context)
            var queued = 0
            for ((guid, delay) in results) {
                if (background && !backgroundDue(guid, delay > 0, now)) continue
                val profile = MmkvManager.decodeServerConfig(guid) ?: continue
                if (panelPaused(profile.subscriptionId, now)) continue
                val result = toResult(profile, delay, now) ?: continue
                queue.encode("$KEY_RESULT${now}_${guid}_$queued", JsonUtil.toJson(Entry(profile.subscriptionId, net, result)))
                queued++
            }
            if (queued > 0) {
                LogUtil.i(AppConfig.TAG, "SailaReporter: queued $queued results on ${net.type} ${net.operator} ${net.mccmnc}")
                schedule(context)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "SailaReporter: queueing a test round failed", e)
        }
    }

    internal fun shouldRecordRound(results: List<Pair<String, Long>>, internetProven: Boolean) =
        results.isNotEmpty() && (internetProven || results.any { it.second > 0 })

    private fun backgroundDue(guid: String, ok: Boolean, now: Long): Boolean {
        val key = "$guid:$ok"
        val last = lastBackground[key] ?: 0L
        if (now - last < BACKGROUND_EVERY_MS) return false
        lastBackground[key] = now
        return true
    }

    /** A test result named by where the config connects: never its id, password or keys. */
    internal fun toResult(profile: ProfileItem, delay: Long, now: Long): TestResult? {
        if (delay == 0L || profile.subscriptionId.isEmpty()) return null
        val proto = protocolName(profile.configType) ?: return null
        val address = profile.server?.trim().orEmpty()
        val port = profile.serverPort?.trim()?.toIntOrNull() ?: return null
        if (address.isEmpty()) return null
        val network = profile.network?.trim().orEmpty()
        val path = if (network == "grpc") profile.serviceName else profile.path
        return TestResult(
            t = now,
            proto = proto,
            address = address,
            port = port,
            network = network,
            sni = profile.sni?.trim().orEmpty(),
            host = profile.host?.trim().orEmpty(),
            path = path?.trim().orEmpty(),
            ok = delay > 0,
            ms = delay.coerceAtLeast(0),
            reason = if (delay > 0) "" else "fail",
        )
    }

    internal fun protocolName(type: EConfigType): String? = when (type) {
        EConfigType.VMESS -> "vmess"
        EConfigType.VLESS -> "vless"
        EConfigType.TROJAN -> "trojan"
        EConfigType.SHADOWSOCKS -> "shadowsocks"
        EConfigType.WIREGUARD -> "wireguard"
        EConfigType.HYSTERIA2 -> "hysteria2"
        EConfigType.HYSTERIA -> "hysteria"
        EConfigType.SOCKS -> "socks"
        EConfigType.HTTP -> "http"
        else -> null
    }

    /** <sub url without query or fragment>/report, or null when the link has no sub id path. */
    internal fun reportUrl(subUrl: String): String? {
        val uri = runCatching { URI(subUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if ((scheme != "http" && scheme != "https") || uri.rawAuthority.isNullOrEmpty()) return null
        val path = uri.rawPath.orEmpty().trimEnd('/')
        if (path.isEmpty()) return null
        return "$scheme://${uri.rawAuthority}$path/report"
    }

    /** The network the phone tests on now: the SIM operator on mobile data, else Wi-Fi / other. */
    internal fun currentNetwork(context: Context): Network {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val cell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        if (cell && !wifi) {
            val tm = context.getSystemService(TelephonyManager::class.java)
            return Network(
                type = "cell",
                operator = tm?.networkOperatorName?.trim().orEmpty(),
                mccmnc = tm?.networkOperator?.trim().orEmpty(),
                country = tm?.networkCountryIso?.trim()?.uppercase().orEmpty(),
            )
        }
        return Network(if (wifi) "wifi" else "other")
    }

    private fun panelPaused(subId: String, now: Long): Boolean {
        val since = queue.decodeLong(KEY_NO_PANEL + subId, 0L)
        return since > 0 && now - since < NO_PANEL_PAUSE_MS
    }

    private fun schedule(context: Context) {
        val now = System.currentTimeMillis()
        val wait = (queue.decodeLong(KEY_LAST_SENT, 0L) + SEND_EVERY_MS - now).coerceAtLeast(FIRST_SEND_DELAY_MS)
        val request = OneTimeWorkRequestBuilder<SendTask>()
            .setInitialDelay(wait, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, SEND_EVERY_MS, TimeUnit.MILLISECONDS)
            .build()
        RemoteWorkManager.getInstance(context).enqueueUniqueWork(TASK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /** Sends every queued result; false when some must be tried again later. */
    private fun sendQueued(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val keys = queue.allKeys()?.filter { it.startsWith(KEY_RESULT) }?.sorted().orEmpty()
        keys.dropLast(MAX_QUEUE).forEach { queue.removeValueForKey(it) }
        val entries = keys.takeLast(MAX_QUEUE).mapNotNull { key ->
            val entry = queue.decodeString(key)?.let { JsonUtil.fromJsonSafe(it, Entry::class.java) }
            if (entry == null || now - entry.r.t > MAX_AGE_MS) {
                queue.removeValueForKey(key)
                null
            } else {
                key to entry
            }
        }
        if (entries.isEmpty()) return true
        queue.encode(KEY_LAST_SENT, now)

        val here = currentNetwork(context)
        val isp = if (here.type != "cell" && entries.any { it.second.net.type == here.type }) lookupIsp() else null
        var allDone = true
        for ((subId, items) in entries.groupBy { it.second.sub }) {
            if (!sendSubscription(subId, items, here, isp, now)) allDone = false
        }
        return allDone
    }

    private fun sendSubscription(
        subId: String,
        items: List<Pair<String, Entry>>,
        here: Network,
        isp: Isp?,
        now: Long,
    ): Boolean {
        val url = MmkvManager.decodeSubscription(subId)?.url?.let { reportUrl(it) }
        if (url == null || panelPaused(subId, now)) {
            items.forEach { queue.removeValueForKey(it.first) }
            return true
        }
        var allDone = true
        val byNetwork = items.groupBy { withIsp(it.second.net, here, isp) }
        for ((net, group) in byNetwork) {
            for (chunk in group.chunked(MAX_BATCH)) {
                val body = JsonUtil.toJson(Batch(BuildConfig.VERSION_NAME, "android", net, chunk.map { it.second.r }))
                var code = HttpUtil.postJson(url, body, TIMEOUT_MS)
                if (code < 0) code = HttpUtil.postJson(url, body, TIMEOUT_MS, SettingsManager.getHttpPort())
                LogUtil.i(AppConfig.TAG, "SailaReporter: sent ${chunk.size} results for sub $subId (${net.type}): HTTP $code")
                when (code) {
                    200, 204, 400, 413 -> chunk.forEach { queue.removeValueForKey(it.first) }
                    404 -> {
                        // Not a Saila panel (or the sub is gone): stop sending to it for a day.
                        LogUtil.i(AppConfig.TAG, "SailaReporter: no report endpoint for sub $subId, pausing")
                        queue.encode(KEY_NO_PANEL + subId, now)
                        items.forEach { queue.removeValueForKey(it.first) }
                        return true
                    }
                    else -> allDone = false
                }
            }
        }
        return allDone
    }

    private fun withIsp(net: Network, here: Network, isp: Isp?): Network =
        if (isp != null && net.isp.isEmpty() && net.type != "cell" && net.type == here.type) {
            net.copy(asn = isp.asn, isp = isp.isp, country = isp.country)
        } else {
            net
        }

    /** The ISP of this phone's own connection; the app's traffic is outside the VPN. */
    private fun lookupIsp(): Isp? = try {
        val conn = URL("https://ipwho.is/?fields=success,country_code,connection").openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 6000
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val connection = json.optJSONObject("connection")
        if (!json.optBoolean("success") || connection == null) {
            null
        } else {
            Isp(connection.optInt("asn"), connection.optString("isp").take(128), json.optString("country_code"))
        }
    } catch (e: Exception) {
        LogUtil.w(AppConfig.TAG, "SailaReporter: ISP lookup failed: ${e.javaClass.simpleName}")
        null
    }

    class SendTask(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
            if (!isEnabled()) return@withContext Result.success()
            try {
                if (sendQueued(applicationContext)) Result.success() else Result.retry()
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "SailaReporter: sending reports failed", e)
                Result.retry()
            }
        }
    }
}
