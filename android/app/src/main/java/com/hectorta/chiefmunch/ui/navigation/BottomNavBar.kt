package com.hectorta.chiefmunch.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.ui.theme.*

// Matches stitch: #09090b bg, cyan active, muted inactive
// Tabs: Home · Progress · Coach · Settings · About

private data class NavItem(
    val route: String,
    val label: String,
    val iconSelected: ImageVector,
    val iconUnselected: ImageVector
)

private val navItems = listOf(
    NavItem("home",     "Home",     Icons.Filled.Home,        Icons.Outlined.Home),
    NavItem("progress", "Progress", Icons.Filled.BarChart,    Icons.Outlined.BarChart),
    NavItem("coach",    "Coach",    Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    NavItem("settings", "Settings", Icons.Filled.Settings,    Icons.Outlined.Settings),
    NavItem("about",    "About",    Icons.Filled.Info,        Icons.Outlined.Info)
)

@Composable
fun ChiefMunchBottomNavBar(
    currentRoute: String?,
    showAboutBadge: Boolean,
    onTap: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgBase)
            .border(
                width = 0.5.dp,
                color = BgOverlay
            )
            .navigationBarsPadding()
            .height(64.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        navItems.forEach { item ->
            val selected = currentRoute == item.route
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                BadgedBox(
                    badge = {
                        if (item.route == "about" && showAboutBadge) {
                            Badge(containerColor = CyanAccent)
                        }
                    }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTap(item.route) }
                            )
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) item.iconSelected else item.iconUnselected,
                            contentDescription = item.label,
                            tint = if (selected) CyanAccent else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) CyanAccent else TextMuted
                        )
                    }
                }
            }
        }
    }
}
