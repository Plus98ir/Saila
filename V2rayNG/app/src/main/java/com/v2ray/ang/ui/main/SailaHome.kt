package com.v2ray.ang.ui.main

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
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
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.extension.toTrafficString
import com.v2ray.ang.handler.CountryFlag
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.compose.LocalDarkTheme
import com.v2ray.ang.ui.compose.glass
import com.v2ray.ang.ui.compose.sailaMenuBorder
import com.v2ray.ang.ui.compose.sailaMenuColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.v2ray.ang.handler.UpdateCheckerManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val HealthGood = Color(0xFF22C55E)
private val HealthBad = Color(0xFFEF4444)
private val HealthWarn = Color(0xFFF59E0B)
/** Second stop of the accent gradients: the same hue, a bit deeper. */
private fun deeper(c: Color) = lerp(c, Color.Black, 0.22f)
private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** Health of the running connection as shown next to the server name. */
private enum class Health { Unknown, Checking, Good, Bad }

/**
 * Saila's home (look "3", 2026-12-03): status and network on top, the living particle orb around
 * the connect button (accent colour, timer inside while connected), three small tiles (ping,
 * remaining traffic, days), the current server, the auto-switch line and the floating nav bar.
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

    // Check the connection right after connecting, then keep the shown server in sync with
    // auto-switch, which changes the selected server from the service side.
    LaunchedEffect(isRunning) {
        if (!isRunning) return@LaunchedEffect
        delay(1500)
        onAction(MainAction.TestCurrentServer)
        while (true) {
            delay(5000)
            onRefreshSelected()
        }
    }

    // A server change while connected (auto-switch or a pick in the list) shows a short banner.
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
    val healthy = rows.count { it.testDelayMillis > 0L }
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
            // Fits any screen: header and the cards keep their size, the orb takes the space left.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StatusHeader(
                    isRunning = isRunning,
                    health = health,
                    network = network?.let { if (healthy > 0) stringResource(R.string.saila_healthy_count, it, healthy) else it },
                    onAction = onAction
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
                        size = minOf(maxWidth, maxHeight, 340.dp),
                        isRunning = isRunning,
                        onClick = { onAction(MainAction.ToggleService) }
                    )
                }
                Text(
                    when {
                        health == Health.Checking -> stringResource(R.string.saila_checking)
                        health == Health.Bad -> stringResource(R.string.saila_connection_failed)
                        isRunning -> stringResource(R.string.saila_connected)
                        else -> stringResource(R.string.saila_tap_to_connect)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        health == Health.Checking -> HealthWarn
                        health == Health.Bad -> HealthBad
                        isRunning -> HealthGood
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(Modifier.height(12.dp))
                StatTiles(
                    pingMs = pingMs,
                    checking = health == Health.Checking,
                    usage = usage,
                    onTest = { if (isRunning) onAction(MainAction.TestCurrentServer) }
                )
                Spacer(Modifier.height(10.dp))
                ServerCard(
                    serverName = serverName,
                    serverHost = serverHost,
                    subtitle = profile?.let { serverProtocolDescription(it) },
                    pingMs = pingMs,
                    failed = health == Health.Bad,
                    onOpenServers = onOpenServers,
                )
                Spacer(Modifier.height(8.dp))
                AutoSwitchLine(
                    text = if (autoSwitch) {
                        stringResource(R.string.saila_auto_switch_on, reserveName ?: stringResource(R.string.saila_reserve_auto))
                    } else {
                        stringResource(R.string.saila_auto_switch_off)
                    },
                    on = autoSwitch,
                    onClick = onOpenSettings
                )
                // Room for the floating nav bar.
                Spacer(Modifier.height(92.dp))
            }
            SailaBottomNav(
                selected = SailaTab.Home,
                onSelect = { tab ->
                    when (tab) {
                        SailaTab.Home -> {}
                        SailaTab.Servers -> onOpenServers()
                        SailaTab.Settings -> onOpenSettings()
                        SailaTab.Menu -> onMenuClick()
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

/**
 * Name of the network the tests run on: "Wi-Fi", or the SIM operator (e.g. "Hamrah-e Aval").
 * Read off the main thread and again whenever the connection starts or stops.
 */
@Composable
private fun rememberNetworkName(isRunning: Boolean): String? {
    val context = LocalContext.current.applicationContext
    val wifi = stringResource(R.string.saila_wifi)
    val name by produceState<String?>(null, isRunning) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                // While the VPN runs, its capabilities carry the transports of the network under it.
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
private fun StatusHeader(isRunning: Boolean, health: Health, network: String?, onAction: (MainAction) -> Unit) {
    var showImportMenu by remember { mutableStateOf(false) }
    val badge = when {
        health == Health.Bad -> HealthBad
        isRunning -> HealthGood
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(46.dp)
                .glass(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_saila_shield), null, tint = badge, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(if (isRunning) R.string.saila_connected else R.string.saila_not_connected),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (network != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_saila_signal), null,
                        tint = if (isRunning) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        network,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(modifier = Modifier.wrapContentSize(Alignment.TopEnd)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { showImportMenu = true }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.ic_add_24dp), null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.saila_add),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            DropdownMenu(
                expanded = showImportMenu,
                onDismissRequest = { showImportMenu = false },
                containerColor = sailaMenuColor(),
                border = sailaMenuBorder(),
            ) {
                ImportMenuContent(onAction = { action ->
                    showImportMenu = false
                    onAction(action)
                })
            }
        }
    }
}

@Composable
private fun SwitchBanner(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HealthWarn.copy(alpha = 0.14f))
            .border(1.dp, HealthWarn.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_saila_shuffle), null, tint = HealthWarn, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ping, remaining traffic (ring) and days left, side by side. */
@Composable
private fun StatTiles(pingMs: Long?, checking: Boolean, usage: SubscriptionUsageInfo?, onTest: () -> Unit) {
    val now = System.currentTimeMillis()
    Row(
        Modifier
            .fillMaxWidth()
            .height(84.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatTile(Modifier.weight(1f).clickable(onClick = onTest)) {
            Text(
                when {
                    checking -> "…"
                    pingMs != null -> stringResource(R.string.saila_ping_ms, pingMs)
                    else -> "—"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (pingMs != null) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            TileLabel(stringResource(R.string.saila_ping))
        }
        StatTile(Modifier.weight(1f)) {
            if (usage == null || usage.total <= 0L) {
                Text(
                    stringResource(R.string.saila_unlimited),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                TileLabel(stringResource(R.string.saila_remaining_traffic))
            } else {
                val left = (usage.total - usage.used).coerceAtLeast(0L)
                UsageRing(fraction = left.toFloat() / usage.total, size = 34.dp)
                TileLabel(left.toTrafficString() + " " + stringResource(R.string.saila_of_total, usage.total.toTrafficString()))
            }
        }
        StatTile(Modifier.weight(1f)) {
            val expireMillis = usage?.expire?.takeIf { it > 0L }?.let { it * 1000L }
            Text(
                when {
                    expireMillis == null -> stringResource(R.string.saila_unlimited)
                    expireMillis <= now -> stringResource(R.string.saila_expired)
                    else -> ((expireMillis - now + DAY_MILLIS - 1) / DAY_MILLIS).toString()
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (expireMillis != null && expireMillis <= now) HealthBad else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            TileLabel(stringResource(R.string.saila_days_left))
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .glass(RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) { content() }
}

@Composable
private fun TileLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Share of the traffic still left, as an accent ring (turns red under 10 %). */
@Composable
private fun UsageRing(fraction: Float, size: Dp) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val color = if (fraction < 0.1f) HealthBad else accent
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.13f
        val style = Stroke(width = stroke, cap = StrokeCap.Round)
        val inset = stroke / 2
        val arcSize = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = style)
        drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = style)
    }
}

@Composable
private fun ServerCard(
    serverName: String?,
    serverHost: String?,
    subtitle: String?,
    pingMs: Long?,
    failed: Boolean,
    onOpenServers: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenServers)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ServerAvatar(remarks = serverName.orEmpty(), host = serverHost, size = 44.dp, selected = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                serverName?.let { CountryFlag.stripFlag(it) } ?: stringResource(R.string.saila_no_server),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            Text(
                chip.first,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = chip.second,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(chip.second.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            painterResource(R.drawable.ic_saila_chevron),
            stringResource(R.string.saila_servers),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AutoSwitchLine(text: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(R.drawable.ic_saila_shuffle), null,
            tint = if (on) HealthGood else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Particle orb: rings of dots bent by slow waves, turning faster while connected. */
@Composable
private fun Orb(size: Dp, isRunning: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val transition = rememberInfiniteTransition(label = "orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (isRunning) 7000 else 18000, easing = LinearEasing)),
        label = "phase"
    )
    val dotColor = accent
    // Full accent also while disconnected, as on Windows (Sadeq 2026-12-03: the greyed red looked dull).
    val coreTop by animateColorAsState(accent, tween(500), label = "core")

    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val maxR = min(this.size.width, this.size.height) / 2
            val rings = 16
            val dots = 84
            val points = ArrayList<Offset>(dots)
            for (i in 0 until rings) {
                val t = i / (rings - 1f)
                val base = maxR * (0.50f + 0.46f * t)
                points.clear()
                for (j in 0 until dots) {
                    val a = (2 * PI * j / dots).toFloat()
                    val wave = 1f +
                        0.07f * sin(3 * a + phase + i * 0.35f) +
                        0.04f * sin(5 * a - phase * 1.4f + i * 0.2f)
                    val r = base * wave
                    points.add(Offset(c.x + r * cos(a), c.y + r * sin(a)))
                }
                drawPoints(
                    points = points,
                    pointMode = PointMode.Points,
                    color = dotColor.copy(alpha = (1f - t * 0.55f).coerceAtMost(if (dark) 1f else 0.9f)),
                    strokeWidth = 3.4f + 2.0f * (1f - t),
                    cap = StrokeCap.Round
                )
            }
        }
        // Dark socket around the button, like a lens.
        Box(
            Modifier
                .size(size * 0.57f)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (dark) 0.55f else 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(size * 0.43f)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(coreTop, deeper(coreTop))))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(),
                        onClick = onClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isRunning) {
                    ConnectionTimer(fontSize = (size.value * 0.085f).sp)
                } else {
                    Icon(
                        painterResource(R.drawable.ic_saila_power),
                        stringResource(R.string.acc_start),
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.17f)
                    )
                }
            }
        }
    }
}

/** hh:mm:ss since the service connected (stored by the service, so it survives reopening the app). */
@Composable
private fun ConnectionTimer(fontSize: TextUnit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val since = MmkvManager.decodeSettingsLong(AppConfig.PREF_CONNECTED_SINCE, 0L).takeIf { it > 0L } ?: now
    val s = ((now - since) / 1000).coerceAtLeast(0)
    Text(
        text = "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60),
        color = Color.White,
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold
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
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(50))
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_check_update_24dp), null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(R.string.saila_update_available, version),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(stringResource(R.string.saila_update_now), color = accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}
