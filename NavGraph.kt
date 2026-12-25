package com.example.ytdownloader.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The five bottom-nav destinations. NOTE: tabs are NOT switched through a
 * NavHost anymore — MainActivity keeps every destination screen permanently
 * composed (see AppTabs in MainActivity.kt) so the YouTube WebView, players and
 * scroll state survive tab switches.
 */
enum class AppDestination(val route: String, val label: String, val icon: ImageVector) {
    YouTube("youtube", "YouTube", Icons.Default.Home),
    Player("player", "Player", Icons.Default.PlayArrow),
    Videos("videos", "Videos", Icons.Default.List),
    Music("music", "Music", Icons.Default.Star),
    Settings("settings", "Settings", Icons.Default.Settings),
}
