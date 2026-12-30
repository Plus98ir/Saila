package com.v2ray.ang.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.v2ray.ang.R
import com.v2ray.ang.ui.compose.LocalDarkTheme
import com.v2ray.ang.ui.compose.glass
import com.v2ray.ang.ui.compose.sailaMenuBorder
import com.v2ray.ang.ui.compose.sailaMenuColor

/** The five places of Saila's floating bottom dock (matching Windows). */
enum class SailaTab { Home, Servers, Add, Settings, Menu }

/**
 * Saila's 5-tab floating glass dock, shared by Home, Servers and Settings so it stays anchored
 * in place across pages. When [onImportAction] is provided, tapping Add opens the import menu
 * directly from the dock; otherwise it forwards [SailaTab.Add] through [onSelect].
 */
@Composable
fun SailaBottomNav(
    selected: SailaTab,
    onSelect: (SailaTab) -> Unit,
    modifier: Modifier = Modifier,
    onImportAction: ((MainAction) -> Unit)? = null,
    openImportMenu: Boolean = false,
    onImportMenuDismissed: () -> Unit = {},
) {
    var localImportMenu by remember { mutableStateOf(false) }
    val showImport = localImportMenu || openImportMenu

    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp), strong = true)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem(
            iconRes = R.drawable.ic_iconoir_home,
            label = stringResource(R.string.saila_home),
            selected = selected == SailaTab.Home,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(SailaTab.Home) }
        )
        NavItem(
            iconRes = R.drawable.ic_iconoir_server,
            label = stringResource(R.string.saila_servers),
            selected = selected == SailaTab.Servers,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(SailaTab.Servers) }
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .wrapContentSize(Alignment.BottomCenter)
        ) {
            NavItem(
                iconRes = R.drawable.ic_iconoir_add,
                label = stringResource(R.string.saila_add),
                selected = selected == SailaTab.Add || showImport,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (onImportAction != null) {
                        localImportMenu = true
                    } else {
                        onSelect(SailaTab.Add)
                    }
                }
            )
            if (onImportAction != null) {
                DropdownMenu(
                    expanded = showImport,
                    onDismissRequest = {
                        localImportMenu = false
                        onImportMenuDismissed()
                    },
                    containerColor = sailaMenuColor(),
                    border = sailaMenuBorder(),
                ) {
                    ImportMenuContent(onAction = { action ->
                        localImportMenu = false
                        onImportMenuDismissed()
                        onImportAction(action)
                    })
                }
            }
        }
        NavItem(
            iconRes = R.drawable.ic_iconoir_settings,
            label = stringResource(R.string.title_settings),
            selected = selected == SailaTab.Settings,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(SailaTab.Settings) }
        )
        NavItem(
            iconRes = R.drawable.ic_iconoir_more,
            label = stringResource(R.string.saila_more),
            selected = selected == SailaTab.Menu,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(SailaTab.Menu) }
        )
    }
}

@Composable
private fun NavItem(
    iconRes: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDarkTheme.current
    val inactiveColor = if (dark) Color(0xFF9CA3AF) else Color(0xFF64748B)
    val labelColor = when {
        selected && dark -> Color.White
        selected -> accent
        else -> inactiveColor
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(top = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(if (selected) accent.copy(alpha = 0.88f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = if (selected) Color.White else inactiveColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) accent else Color.Transparent)
        )
    }
}
