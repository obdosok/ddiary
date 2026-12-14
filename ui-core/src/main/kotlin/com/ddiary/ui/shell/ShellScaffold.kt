package com.ddiary.ui.shell

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.ddiary.ui.theme.DdiaryColors

/**
 * Shared Level A shell frame: Scaffold with system-bar insets, the bottom bar around the centre ＋,
 * and a snackbar host. Each app's AppShell owns the selected destination, back handling, and
 * destination-to-screen mapping (docs/specs/ui/0013-home-and-app-shell.md).
 */
@Composable
fun shellScaffold(
    bottomBar: BottomBarConfig,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.screenBackground,
        contentWindowInsets = contentWindowInsets,
        bottomBar = { bottomBar(bottomBar) },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        content = content,
    )
}
