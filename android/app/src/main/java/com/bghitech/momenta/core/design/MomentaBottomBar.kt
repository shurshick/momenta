package com.bghitech.momenta.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class BottomNavItem(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: String
) {
    TODAY("today", Icons.Filled.Bolt, Icons.Outlined.Bolt, "Момент"),
    FEED("feed", Icons.Filled.Language, Icons.Outlined.Language, "Мир сейчас"),
    CREATE("camera", Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt, "Создать"),
    PROFILE("profile", Icons.Filled.Person, Icons.Outlined.Person, "Профиль")
}

@Composable
fun MomentaBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    val configuration = LocalConfiguration.current
    val compact = configuration.screenWidthDp <= 360 || configuration.fontScale > 1.25f

    Surface(
        color = Color.Transparent,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .navigationBarsPadding(),
            ) {
                Surface(
                    color = MomentaSurface.copy(alpha = 0.94f),
                    shape = MomentaLargeShape,
                    border = BorderStroke(1.dp, MomentaDivider),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().selectableGroup()
                            .padding(horizontal = if (compact) 4.dp else 9.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomNavItem.entries.forEach { item ->
                            BottomBarItem(
                                item = item,
                                selected = currentRoute == item.route,
                                compact = compact,
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(item.route) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    item: BottomNavItem,
    selected: Boolean,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val isCreate = item == BottomNavItem.CREATE
    val active = selected || isCreate
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MomentaMediumShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = item.label }
            .padding(horizontal = if (compact) 2.dp else 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (isCreate && !compact) 45.dp else 34.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isCreate -> Color.Transparent
                        selected -> MomentaGreen.copy(alpha = 0.12f)
                        else -> MomentaBackground.copy(alpha = 0f)
                    }
                )
                .then(if (isCreate) Modifier.background(momentaPalette.action) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (isCreate) {
                Icon(
                    imageVector = item.selectedIcon,
                    contentDescription = null,
                    tint = MomentaInk,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = null,
                    tint = if (active) MomentaGreen else MomentaTextSecondary,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (compact && item == BottomNavItem.FEED) "Лента" else item.label,
            modifier = Modifier.clearAndSetSemantics { },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (active) MomentaGreen else MomentaTextSecondary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
