package com.motionforge.ui.project

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.motionforge.ui.theme.MotionForgeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    MotionForgeTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Settings") },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsItem(
                    icon = Icons.Default.Storage,
                    title = "Cache",
                    subtitle = "Clear proxy cache and temporary files"
                ) {
                    TextButton(onClick = { /* Clear cache */ }) {
                        Text("Clear")
                    }
                }

                HorizontalDivider()

                SettingsItem(
                    icon = Icons.Default.Info,
                    title = "About",
                    subtitle = "MotionForge Studio v0.1.0"
                ) {}

                SettingsItem(
                    icon = Icons.Default.Code,
                    title = "Open Source Licenses",
                    subtitle = "FFmpeg, Jetpack Compose, Kotlin"
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }

                HorizontalDivider()

                SettingsItem(
                    icon = Icons.Default.BugReport,
                    title = "Export Logs",
                    subtitle = "Save debug logs to storage"
                ) {
                    TextButton(onClick = { /* Export logs */ }) {
                        Text("Export")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        trailing()
    }
}
