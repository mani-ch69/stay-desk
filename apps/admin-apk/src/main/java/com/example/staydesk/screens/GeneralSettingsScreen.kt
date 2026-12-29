package com.example.staydesk.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.staydesk.ui.theme.StayDeskGlass
import com.example.staydesk.ui.theme.StayDeskThemeController

@Composable
fun GeneralSettingsScreen(
    onBackClick: () -> Unit,
    onEditProfileClick: () -> Unit = {},
    onBusinessDetailsClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val darkThemeEnabled = StayDeskThemeController.isDarkTheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = StayDeskGlass.cardColors(),
                elevation = StayDeskGlass.cardElevation(),
                border = StayDeskGlass.cardBorder()
            ) {
                Column {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (darkThemeEnabled) Icons.Default.DarkMode else Icons.Default.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = "Dark Theme",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = StayDeskGlass.TextPrimary
                                )
                                Text(
                                    text = if (darkThemeEnabled) "Dark mode is on" else "Switch app appearance to dark mode",
                                    fontSize = 12.sp,
                                    color = StayDeskGlass.TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = darkThemeEnabled,
                            onCheckedChange = { checked ->
                                StayDeskThemeController.setDarkTheme(context, checked)
                            }
                        )
                    }
                }
            }
        }
    }
}
