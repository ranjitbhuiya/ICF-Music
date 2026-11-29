package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AccentPreset
import com.example.model.AppThemeMode
import com.example.model.BottomNavTab
import com.example.ui.theme.NavBarDarkBackground
import com.example.ui.theme.NavPillActivePurple
import com.example.ui.theme.NavSelectedLavender
import com.example.ui.theme.NavUnselectedLavenderGrey

@Composable
fun IcfBottomNavigationBar(
    selectedTab: BottomNavTab,
    themeMode: AppThemeMode,
    accentPreset: AccentPreset,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = when (themeMode) {
        AppThemeMode.OBSIDIAN_BLACK, AppThemeMode.MIDNIGHT_SLATE -> true
        AppThemeMode.CRISP_LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val navContainerColor = if (isDark) NavBarDarkBackground else MaterialTheme.colorScheme.surface
    val pillColor = if (isDark && accentPreset == AccentPreset.ROYAL_PURPLE) {
        NavPillActivePurple
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val selectedContentColor = if (isDark) NavSelectedLavender else MaterialTheme.colorScheme.primary
    val unselectedContentColor = if (isDark) NavUnselectedLavenderGrey else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = navContainerColor,
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_navigation_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val (selectedIcon, unselectedIcon) = tab.icons()
                    BottomNavItem(
                        label = stringResource(tab.labelRes),
                        icon = if (isSelected) selectedIcon else unselectedIcon,
                        selected = isSelected,
                        pillColor = pillColor,
                        selectedColor = selectedContentColor,
                        unselectedColor = unselectedContentColor,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bottom_nav_${tab.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    pillColor: Color,
    selectedColor: Color,
    unselectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillWidth by animateDpAsState(
        targetValue = if (selected) 56.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_pill_width"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        label = "nav_content_color"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 34.dp),
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .height(32.dp)
                .width(56.dp),
            contentAlignment = Alignment.Center
        ) {
            if (pillWidth > 2.dp) {
                Box(
                    modifier = Modifier
                        .width(pillWidth)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.sp
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun BottomNavTab.icons(): Pair<ImageVector, ImageVector> = when (this) {
    BottomNavTab.HOME -> Icons.Filled.Home to Icons.Outlined.Home
    BottomNavTab.EXPLORE -> Icons.Filled.Explore to Icons.Outlined.Explore
    BottomNavTab.LIBRARY -> Icons.Filled.LibraryMusic to Icons.Outlined.LibraryMusic
    BottomNavTab.PLAY -> Icons.Filled.PlayCircle to Icons.Outlined.PlayCircle
    BottomNavTab.PROFILE -> Icons.Filled.Person to Icons.Outlined.Person
}
