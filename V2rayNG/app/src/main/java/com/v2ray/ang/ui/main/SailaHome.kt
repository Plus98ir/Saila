package com.v2ray.ang.ui.main

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Process
import android.telephony.TelephonyManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.AutoSwitchManager
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.extension.toSpeedString
import com.v2ray.ang.extension.toTrafficString
import com.v2ray.ang.handler.CountryFlag
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.UpdateCheckerManager
import com.v2ray.ang.ui.compose.LocalDarkTheme
import com.v2ray.ang.ui.compose.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val HealthGood = Color(0xFF22C55E)
private val HealthBad = Color(0xFFEF4444)
private val HealthWarn = Color(0xFFF59E0B)
private val MutedSlate = Color(0xFF94A3B8)
private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
private const val TRAFFIC_POINTS = 28

private fun deeper(c: Color, factor: Float = 0.45f) = lerp(c, Color.Black, factor)
private fun lighter(c: Color, factor: Float = 0.22f) = lerp(c, Color.White, factor)

/** Health of the running connection as shown next to the status. */
private enum class Health { Unknown, Checking, Good, Bad }

/**
 * Saila's redesigned Home screen (parity with Windows):
 * Status header + Secure/Disconnected pill, concentric dot-matrix halo & glowing double-ring orb
 * (full accent even when disconnected), unified 3-column glass metrics bar (Ping | Remaining +
 * progress bar | Days left), Live Traffic card with real-time sparkline wave, active server card
 * with protocol badge & ping pill, auto-switch line, and floating 5-tab bottom dock.
 */
@Composable
internal fun SailaHome(
    uiState: MainUiState,
    rows: List<ServerRowUiModel>,
    onAction: (MainAction) -> Unit,
    onMenuClick: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdate: () -> Unit,
    onRefreshSelected: () -> Unit,
    openImportMenu: Boolean = false,
    onImportMenuDismissed: () -> Unit = {},
) {
    val isRunning = uiState.isRunning
    val profile = remember(uiState.selectedGuid) {
        uiState.selectedGuid?.let { MmkvManager.decodeServerConfig(it) }
    }
    val serverName = profile?.remarks
    val serverHost = profile?.server
    val status = uiState.status
    val health = when {
        !isRunning -> Health.Unknown
        status is MainStatus.Testing -> Health.Checking
        status is MainStatus.ConnectionTest && status.result.delayMillis >= 0 -> Health.Good
        status is MainStatus.ConnectionTest -> Health.Bad
        else -> Health.Unknown
    }
    val pingMs = (status as? MainStatus.ConnectionTest)?.result?.delayMillis?.takeIf { it >= 0 }
        ?: rows.firstOrNull { it.guid == uiState.selectedGuid }?.testDelayMillis?.takeIf { !isRunning && it > 0 }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(isRunning, lifecycleOwner) {
        if (!isRunning) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(1500)
            onAction(MainAction.TestCurrentServer)
            while (true) {
                delay(5000)
                onRefreshSelected()
            }
        }
    }

    var lastGuid by remember { mutableStateOf(uiState.selectedGuid) }
    var switchedTo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.selectedGuid) {
        val previous = lastGuid
        lastGuid = uiState.selectedGuid
        if (isRunning && previous != null && previous != uiState.selectedGuid && serverName != null) {
            switchedTo = CountryFlag.stripFlag(serverName)
            delay(6000)
            switchedTo = null
        }
    }

    val group = uiState.groups.firstOrNull { it.id == uiState.selectedGroupId }
    val usage = group?.usageInfo ?: uiState.groups.firstNotNullOfOrNull { it.usageInfo }
    val network = rememberNetworkName(isRunning)
    val healthy = remember(rows) { rows.count { it.testDelayMillis > 0L } }
    val autoSwitch = remember(isRunning, uiState.selectedGuid) { AutoSwitchManager.isEnabled() }
    val reserveName = remember(isRunning, uiState.selectedGuid) {
        MmkvManager.decodeSettingsString(AppConfig.PREF_RESERVE_SERVER)
            ?.takeIf { it.isNotBlank() && it != AutoSwitchManager.RESERVE_AUTO }
            ?.let { MmkvManager.decodeServerConfig(it)?.remarks }
            ?.let { CountryFlag.stripFlag(it) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StatusHeader(
                    isRunning = isRunning,
                    health = health,
                    network = network?.let { if (healthy > 0) stringResource(R.string.saila_healthy_count, it, healthy) else it },
                )
                UpdateBanner(onOpen = onOpenUpdate)
                AnimatedVisibility(visible = switchedTo != null) {
                    SwitchBanner(stringResource(R.string.saila_switched_to, switchedTo.orEmpty()))
                }
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Orb(
                        size = minOf(maxWidth, maxHeight, 320.dp),
                        isRunning = isRunning,
                        onClick = { onAction(MainAction.ToggleService) }
                    )
                }
                UnifiedMetricsCard(
                    pingMs = pingMs,
                    checking = health == Health.Checking,
                    usage = usage,
                    onTest = { if (isRunning) onAction(MainAction.TestCurrentServer) }
                )
                Spacer(Modifier.height(8.dp))
                LiveTrafficCard(isRunning = isRunning)
                Spacer(Modifier.height(8.dp))
                ServerCard(
                    profile = profile,
                    serverName = serverName,
                    serverHost = serverHost,
                    subtitle = group?.remarks?.takeIf { it.isNotBlank() } ?: serverHost,
                    pingMs = pingMs,
                    failed = health == Health.Bad,
                    onOpenServers = onOpenServers,
                )
                Spacer(Modifier.height(4.dp))
                AutoSwitchLine(
                    text = if (autoSwitch) {
                        stringResource(R.string.saila_auto_switch_on, reserveName ?: stringResource(R.string.saila_reserve_auto))
                    } else {
                        stringResource(R.string.saila_auto_switch_off)
                    },
                    on = autoSwitch,
                    onClick = onOpenSettings
                )
                // Clean clearance for the floating 5-tab dock
                Spacer(Modifier.height(84.dp))
            }
            SailaBottomNav(
                selected = SailaTab.Home,
                onSelect = { tab ->
                    when (tab) {
                        SailaTab.Home -> {}
                        SailaTab.Servers -> onOpenServers()
                        SailaTab.Add -> {}
                        SailaTab.Settings -> onOpenSettings()
                        SailaTab.Menu -> onMenuClick()
                    }
                },
                onImportAction = onAction,
                openImportMenu = openImportMenu,
                onImportMenuDismissed = onImportMenuDismissed,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun rememberNetworkName(isRunning: Boolean): String? {
    val context = LocalContext.current.applicationContext
    val wifi = stringResource(R.string.saila_wifi)
    val name by produceState<String?>(null, isRunning) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) return@runCatching wifi
                val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                tm.networkOperatorName?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }
    return name
}

@Composable
private fun StatusHeader(isRunning: Boolean, health: Health, network: String?) {
    val dark = LocalDarkTheme.current
    val badgeColor = when {
        health == Health.Bad -> HealthBad
        health == Health.Checking -> HealthWarn
        isRunning -> HealthGood
        else -> if (dark) MutedSlate else Color(0xFF64748B)
    }
    val pillText = when {
        health == Health.Bad -> stringResource(R.string.saila_connection_failed)
        health == Health.Checking -> stringResource(R.string.saila_checking)
        isRunning -> stringResource(R.string.saila_secure)
        else -> stringResource(R.string.saila_disconnected)
    }
    val pillBg = when {
        health == Health.Bad -> HealthBad.copy(alpha = 0.14f)
        health == Health.Checking -> HealthWarn.copy(alpha = 0.14f)
        isRunning -> HealthGood.copy(alpha = 0.14f)
        dark -> Color.White.copy(alpha = 0.08f)
        else -> Color(0xFFF1F5F9)
    }
    val pillBorder = when {
        health == Health.Bad -> HealthBad.copy(alpha = 0.40f)
        health == Health.Checking -> HealthWarn.copy(alpha = 0.40f)
        isRunning -> HealthGood.copy(alpha = 0.38f)
        dark -> Color.White.copy(alpha = 0.14f)
        else -> Color(0xFFE2E7F0)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(42.dp)
                .glass(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_saila_shield), null, tint = badgeColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (isRunning) R.string.saila_connected else R.string.saila_not_connected),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (network != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_saila_signal), null,
                        tint = if (isRunning) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        network,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pillBg)
                .border(1.dp, pillBorder, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = pillText,
                color = badgeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SwitchBanner(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HealthWarn.copy(alpha = 0.14f))
            .border(1.dp, HealthWarn.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_saila_shuffle), null, tint = HealthWarn, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Unified 3-column dark glass metrics card: Ping | Remaining + progress bar | Days left. */
@Composable
private fun UnifiedMetricsCard(
    pingMs: Long?,
    checking: Boolean,
    usage: SubscriptionUsageInfo?,
    onTest: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val dividerColor = if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E7F0)
    val iconNeutral = if (dark) Color(0xFFE2E8F0) else Color(0xFF334155)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .glass(RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Col 1: Ping
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onTest)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(R.drawable.ic_saila_swap), null,
                tint = if (pingMs != null) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    checking -> "…"
                    pingMs != null -> stringResource(R.string.saila_ping_ms, pingMs)
                    else -> "—"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (pingMs != null) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            TileLabel(stringResource(R.string.saila_ping))
        }

        Box(
            Modifier
                .fillMaxHeight()
                .padding(vertical = 6.dp)
                .width(1.dp)
                .background(dividerColor)
        )

        // Col 2: Remaining / Total + Progress bar
        Column(
            modifier = Modifier
                .weight(1.3f)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(R.drawable.ic_saila_database), null,
                tint = iconNeutral,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.height(4.dp))
            if (usage == null || usage.total <= 0L) {
                Text(
                    stringResource(R.string.saila_unlimited),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                TileLabel(stringResource(R.string.saila_remaining_traffic))
            } else {
                val left = (usage.total - usage.used).coerceAtLeast(0L)
                val fraction = (left.toFloat() / usage.total.toFloat()).coerceIn(0f, 1f)
                val barColor = if (fraction < 0.10f) HealthBad else accent
                Text(
                    "${left.toTrafficString()} / ${usage.total.toTrafficString()}",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TileLabel(stringResource(R.string.saila_remaining_traffic))
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E7F0))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction.coerceAtLeast(if (left > 0L) 0.04f else 0f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(barColor)
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxHeight()
                .padding(vertical = 6.dp)
                .width(1.dp)
                .background(dividerColor)
        )

        // Col 3: Days Left
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(R.drawable.ic_saila_calendar), null,
                tint = iconNeutral,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.height(4.dp))
            val expireMillis = usage?.expire?.takeIf { it > 0L }?.let { it * 1000L }
            Text(
                when {
                    expireMillis == null -> stringResource(R.string.saila_unlimited)
                    expireMillis <= now -> stringResource(R.string.saila_expired)
                    else -> ((expireMillis - now + DAY_MILLIS - 1) / DAY_MILLIS).toString()
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (expireMillis != null && expireMillis <= now) HealthBad else accent,
                maxLines = 1
            )
            TileLabel(stringResource(R.string.saila_days_left))
        }
    }
}

@Composable
private fun TileLabel(text: String) {
    Text(
        text,
        fontSize = 10.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Live Traffic glass card with live down/up speeds and real-time accent sparkline waveform.
 * Owns its own 1-second polling state and pauses automatically when the app is backgrounded
 * so ticks never recompose the rest of SailaHome or run while minimized.
 */
@Composable
private fun LiveTrafficCard(
    isRunning: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var downBps by remember { mutableLongStateOf(0L) }
    var upBps by remember { mutableLongStateOf(0L) }
    val samples = remember { mutableStateListOf<Float>() }

    LaunchedEffect(isRunning, lifecycleOwner) {
        if (!isRunning) {
            downBps = 0L
            upBps = 0L
            samples.clear()
            return@LaunchedEffect
        }
        val uid = Process.myUid()
        fun readRx(): Long {
            val u = TrafficStats.getUidRxBytes(uid)
            return if (u != TrafficStats.UNSUPPORTED.toLong()) u else TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        }
        fun readTx(): Long {
            val u = TrafficStats.getUidTxBytes(uid)
            return if (u != TrafficStats.UNSUPPORTED.toLong()) u else TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var prevRx = readRx()
            var prevTx = readTx()
            var prevTime = System.currentTimeMillis()
            while (true) {
                delay(1000)
                val now = System.currentTimeMillis()
                val curRx = readRx()
                val curTx = readTx()
                val dtSec = ((now - prevTime).coerceAtLeast(250L)) / 1000.0
                val dRx = ((curRx - prevRx).coerceAtLeast(0L) / dtSec).toLong()
                val dTx = ((curTx - prevTx).coerceAtLeast(0L) / dtSec).toLong()
                prevRx = curRx
                prevTx = curTx
                prevTime = now
                downBps = dRx
                upBps = dTx
                if (samples.size >= TRAFFIC_POINTS) {
                    samples.removeAt(0)
                }
                samples.add((dRx + dTx).toFloat())
            }
        }
    }

    val downText = "↓ ${if (isRunning) downBps.toSpeedString() else "0 B/s"}"
    val upText = "↑ ${if (isRunning) upBps.toSpeedString() else "0 B/s"}"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .glass(RoundedCornerShape(18.dp))
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(R.drawable.ic_saila_pulse),
            contentDescription = null,
            tint = if (isRunning) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.saila_live_traffic),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    downText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRunning) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    upText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRunning) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        LiveTrafficWave(
            isRunning = isRunning,
            samples = samples,
            accent = accent,
            dark = dark,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun LiveTrafficWave(
    isRunning: Boolean,
    samples: List<Float>,
    accent: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val linePath = remember { Path() }
    val areaPath = remember { Path() }
    val pts = remember { Array(TRAFFIC_POINTS) { Offset.Zero } }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 8f || h <= 8f) return@Canvas
        val padTop = 5.dp.toPx()
        val padBottom = 3.dp.toPx()
        val baseY = h - padBottom
        val usableH = (h - padTop - padBottom).coerceAtLeast(4f)

        if (!isRunning || samples.size < 2) {
            drawLine(
                color = accent.copy(alpha = if (dark) 0.24f else 0.28f),
                start = Offset(0f, baseY - 2f),
                end = Offset(w, baseY - 2f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val maxVal = max(1024f, samples.maxOrNull() ?: 1024f)
        val n = TRAFFIC_POINTS
        val stepX = w / (n - 1)
        val padZeros = n - samples.size
        for (i in 0 until n) {
            val v = if (i < padZeros) 0f else samples[i - padZeros]
            val norm = sqrt((v / maxVal).coerceIn(0f, 1f))
            pts[i] = Offset(i * stepX, baseY - norm * usableH)
        }

        linePath.reset()
        linePath.moveTo(pts[0].x, pts[0].y)
        areaPath.reset()
        areaPath.moveTo(pts[0].x, baseY)
        areaPath.lineTo(pts[0].x, pts[0].y)
        for (i in 0 until n - 1) {
            val p0 = pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[(i + 2).coerceAtMost(n - 1)]
            val cp1x = p1.x + (p2.x - p0.x) / 6f
            val cp1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(padTop, baseY)
            val cp2x = p2.x - (p3.x - p1.x) / 6f
            val cp2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(padTop, baseY)
            linePath.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
            areaPath.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
        }
        areaPath.lineTo(w, baseY)
        areaPath.close()

        drawPath(
            areaPath,
            Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = if (dark) 0.42f else 0.28f), accent.copy(alpha = 0f)),
                startY = padTop,
                endY = baseY
            )
        )
        drawPath(
            linePath,
            color = accent.copy(alpha = 0.26f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            linePath,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to accent.copy(alpha = 0.14f),
                    0.25f to accent,
                    1f to lighter(accent, 0.20f)
                )
            ),
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun ServerCard(
    profile: ProfileItem?,
    serverName: String?,
    serverHost: String?,
    subtitle: String?,
    pingMs: Long?,
    failed: Boolean,
    onOpenServers: () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val protoBadge = remember(profile) { profile?.let { formatProtocolTag(it) } }

    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenServers)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ServerAvatar(remarks = serverName.orEmpty(), host = serverHost, size = 42.dp, selected = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    serverName?.let { CountryFlag.stripFlag(it) } ?: stringResource(R.string.saila_no_server),
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!protoBadge.isNullOrBlank()) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = protoBadge,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (dark) Color.White.copy(alpha = 0.09f) else Color(0xFFF1F5F9))
                            .border(
                                1.dp,
                                if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E7F0),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                if (serverName == null) stringResource(R.string.saila_add_first) else subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val chip = when {
            failed -> stringResource(R.string.saila_server_failed) to HealthBad
            pingMs != null -> stringResource(R.string.saila_ping_ms, pingMs) to HealthGood
            else -> null
        }
        if (chip != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                chip.first,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = chip.second,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(chip.second.copy(alpha = 0.14f))
                    .border(1.dp, chip.second.copy(alpha = 0.32f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            painterResource(R.drawable.ic_saila_chevron),
            stringResource(R.string.saila_servers),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun formatProtocolTag(profile: ProfileItem): String {
    val desc = serverProtocolDescription(profile)
    val parts = desc.split("·").map { it.trim() }.filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0]
        else -> "${parts.first()} · ${parts.last().replaceFirstChar { it.uppercase() }}"
    }
}

@Composable
private fun AutoSwitchLine(text: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_saila_shuffle), null,
            tint = if (on) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Concentric dot-matrix halo + glowing double neon ring + accent sphere.
 * Dot ring geometry is computed once per size/theme via drawWithCache and smoothly counter-rotated
 * on GPU graphicsLayers — zero per-frame allocations, trig math, or recompositions.
 * Full vivid accent color even when disconnected (per Sadeq's preference).
 */
@Composable
private fun Orb(size: Dp, isRunning: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val deep = deeper(accent, 0.45f)
    val darkest = deeper(accent, 0.78f)
    val bright = lighter(accent, 0.22f)

    // Seamless 360° / -180° loop (both are exact multiples of the 90° 4-lobe ring symmetry)
    val transition = rememberInfiniteTransition(label = "orb")
    val angle = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isRunning) 45000 else 110000, easing = LinearEasing)),
        label = "angle"
    )

    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // Static cached ambient bloom behind the rings
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val maxR = min(this.size.width, this.size.height) / 2f
                    val bloom = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.32f to accent.copy(alpha = if (dark) 0.42f else 0.22f),
                            0.68f to accent.copy(alpha = if (dark) 0.14f else 0.08f),
                            1.0f to Color.Transparent
                        ),
                        center = c,
                        radius = maxR.coerceAtLeast(1f)
                    )
                    onDrawBehind {
                        drawCircle(brush = bloom, radius = maxR, center = c)
                    }
                }
        )

        // Even concentric dot rings — precomputed once, rotated purely on GPU graphicsLayer
        OrbDotRingLayer(
            evenLayer = true,
            accent = accent,
            dark = dark,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle.value }
        )

        // Odd concentric dot rings — gentle counter-rotation on GPU graphicsLayer
        OrbDotRingLayer(
            evenLayer = false,
            accent = accent,
            dark = dark,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = -angle.value * 0.5f }
        )

        // Outer neon ring halo
        Box(
            Modifier
                .size(size * 0.63f)
                .clip(CircleShape)
                .background(if (dark) Color.Black.copy(alpha = 0.28f) else accent.copy(alpha = 0.08f))
                .border(2.dp, accent.copy(alpha = 0.62f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Clickable inner glowing sphere
            Box(
                Modifier
                    .size(size * 0.55f)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to accent.copy(alpha = 0.92f),
                                0.62f to deep.copy(alpha = 0.94f),
                                1f to darkest.copy(alpha = 0.97f)
                            )
                        )
                    )
                    .border(2.dp, bright.copy(alpha = 0.88f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = Color.White),
                        onClick = onClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isRunning) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_saila_lock_shield),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.10f)
                        )
                        Spacer(Modifier.height(4.dp))
                        ConnectionTimer(fontSize = (size.value * 0.082f).coerceIn(19f, 26f).sp)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(darkest.copy(alpha = 0.62f))
                                .border(1.dp, bright.copy(alpha = 0.42f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.saila_disconnect),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_saila_power),
                            contentDescription = stringResource(R.string.acc_start),
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.135f)
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            stringResource(R.string.saila_tap_to_connect),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(7.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(darkest.copy(alpha = 0.62f))
                                .border(1.dp, bright.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 15.dp, vertical = 5.dp)
                        ) {
                            Text(
                                stringResource(R.string.saila_connect),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Pre-computed concentric dot ring layer drawn once per size/accent via drawWithCache. */
@Composable
private fun OrbDotRingLayer(
    evenLayer: Boolean,
    accent: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val c = Offset(size.width / 2f, size.height / 2f)
            val maxR = min(size.width, size.height) / 2f
            val rings = 9
            val dots = 64
            val maxA = if (dark) 0.96f else 0.78f
            val cachedRings = buildList {
                for (i in 0 until rings) {
                    if ((i % 2 == 0) != evenLayer) continue
                    val t = i / (rings - 1f)
                    val base = maxR * (0.64f + 0.34f * t)
                    val angleOffset = if (i % 2 == 0) 0f else (PI / dots).toFloat()
                    val pts = List(dots) { j ->
                        val a = (2.0 * PI * j / dots).toFloat() + angleOffset
                        val pulse = 1f + 0.018f * sin(4f * a - i * 0.45f)
                        val r = base * pulse
                        Offset(c.x + r * cos(a), c.y + r * sin(a))
                    }
                    val color = accent.copy(alpha = ((1f - t * 0.80f) * maxA).coerceIn(0.08f, 1f))
                    val stroke = (4.2f - 1.9f * t) * density / 2.5f
                    add(Triple(pts, color, stroke))
                }
            }
            onDrawBehind {
                for (k in cachedRings.indices) {
                    val (pts, color, stroke) = cachedRings[k]
                    drawPoints(
                        points = pts,
                        pointMode = PointMode.Points,
                        color = color,
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    )
}

/** hh:mm:ss since the service connected (stored by the service, so it survives reopening the app). */
@Composable
private fun ConnectionTimer(fontSize: TextUnit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var since by remember {
        mutableLongStateOf(MmkvManager.decodeSettingsLong(AppConfig.PREF_CONNECTED_SINCE, 0L))
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            since = MmkvManager.decodeSettingsLong(AppConfig.PREF_CONNECTED_SINCE, 0L)
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    val base = since.takeIf { it > 0L } ?: now
    val s = ((now - base) / 1000).coerceAtLeast(0)
    Text(
        text = "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold
    )
}

/** Asks GitHub once per app start whether a newer Saila is out and offers it. */
@Composable
private fun UpdateBanner(onOpen: () -> Unit) {
    var latest by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        latest = withContext(Dispatchers.IO) {
            runCatching { UpdateCheckerManager.checkForUpdate() }.getOrNull()
                ?.takeIf { it.hasUpdate }?.latestVersion
        }
    }
    val version = latest ?: return
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(50))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_check_update_24dp), null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.saila_update_available, version),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(stringResource(R.string.saila_update_now), color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}
