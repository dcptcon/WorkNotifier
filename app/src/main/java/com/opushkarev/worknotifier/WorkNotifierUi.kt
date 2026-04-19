package com.opushkarev.worknotifier

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class RootTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("Bridge", Icons.Outlined.NotificationsActive),
    Diagnostics("Diagnostics", Icons.Outlined.Analytics),
    Settings("Settings", Icons.Outlined.Tune),
}

@Composable
fun WorkNotifierApp(
    state: AppPreferencesState,
    runtimeSnapshot: RuntimeSnapshot,
    onAddPackage: suspend (String) -> String?,
    onRemovePackage: suspend (String) -> Unit,
    onSetMonitoringEnabled: suspend (Boolean) -> Unit,
    onSetCancelOriginal: suspend (Boolean) -> Unit,
    onSetForwardOngoing: suspend (Boolean) -> Unit,
    onResetDiagnostics: suspend () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestListenerRebind: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(RootTab.Home) }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                tonalElevation = 0.dp,
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ) {
                RootTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f),
                        )
                    )
                )
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when (currentTab) {
                RootTab.Home -> HomeScreen(
                    state = state,
                    runtimeSnapshot = runtimeSnapshot,
                    snackbarHostState = snackbarHostState,
                    onAddPackage = onAddPackage,
                    onRemovePackage = onRemovePackage,
                )

                RootTab.Diagnostics -> DiagnosticsScreen(
                    state = state,
                    runtimeSnapshot = runtimeSnapshot,
                    onOpenListenerSettings = onOpenListenerSettings,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestListenerRebind = onRequestListenerRebind,
                    onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                    onResetDiagnostics = {
                        scope.launch {
                            onResetDiagnostics()
                            snackbarHostState.showSnackbar("Diagnostics reset.")
                        }
                    },
                )

                RootTab.Settings -> SettingsScreen(
                    state = state,
                    snackbarHostState = snackbarHostState,
                    onSetMonitoringEnabled = onSetMonitoringEnabled,
                    onSetCancelOriginal = onSetCancelOriginal,
                    onSetForwardOngoing = onSetForwardOngoing,
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    state: AppPreferencesState,
    runtimeSnapshot: RuntimeSnapshot,
    snackbarHostState: SnackbarHostState,
    onAddPackage: suspend (String) -> String?,
    onRemovePackage: suspend (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var packageInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            HeroCard(
                title = "Build the bridge, then harden it",
                description = "This rewrite keeps the proven listener path, moves the UI to a modern Kotlin baseline, and makes diagnostics a first-class feature in every build.",
                stats = listOf(
                    "Monitored" to state.monitoredPackages.size.toString(),
                    "Callbacks" to state.diagnostics.callbackCount.toString(),
                    "Forwarded" to state.diagnostics.forwardedCount.toString(),
                ),
            )
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = "Add a monitored package",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Paste a package name like ru.oneme.app or a Play Store URL. Recent callback packages appear below so onboarding no longer depends on blind guesswork.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = packageInput,
                        onValueChange = { packageInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Package or Play Store URL") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val normalized = onAddPackage(packageInput)
                                    if (normalized == null) {
                                        snackbarHostState.showSnackbar("Enter a package name or Play Store URL.")
                                    } else {
                                        packageInput = ""
                                        snackbarHostState.showSnackbar("Monitoring $normalized")
                                    }
                                }
                            }
                        ) {
                            Text("Add package")
                        }

                        OutlinedButton(onClick = { packageInput = "" }) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        val suggestedPackages = state.recentPackages.filterNot(state.monitoredPackages::contains)
        if (suggestedPackages.isNotEmpty()) {
            item {
                SuggestionCard(
                    title = "Recent callback packages",
                    description = "These packages were actually observed by the listener on this device.",
                    packages = suggestedPackages,
                    enabled = true,
                    onChipClick = { packageName ->
                        scope.launch {
                            onAddPackage(packageName)
                            snackbarHostState.showSnackbar("Monitoring $packageName")
                        }
                    },
                )
            }
        }

        item {
            StatusSummaryCard(runtimeSnapshot = runtimeSnapshot)
        }

        item {
            SectionTitle(
                title = "Monitored packages",
                subtitle = if (state.monitoredPackages.isEmpty()) {
                    "No packages added yet."
                } else {
                    "These packages are eligible for forwarding."
                },
            )
        }

        if (state.monitoredPackages.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Nothing monitored yet",
                    body = "Add a package manually or tap one of the recent callback suggestions the next time a work-profile app sends a notification."
                )
            }
        } else {
            items(state.monitoredPackages, key = { it }) { packageName ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PowerSettingsNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = packageName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Forward notifications from this package through Work Bridge.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    onRemovePackage(packageName)
                                    snackbarHostState.showSnackbar("Removed $packageName")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove package",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsScreen(
    state: AppPreferencesState,
    runtimeSnapshot: RuntimeSnapshot,
    onOpenListenerSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestListenerRebind: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onResetDiagnostics: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            HeroCard(
                title = "Diagnostics stay in release",
                description = "The diagnostics surface is part of the product now. It should always help answer whether listener access, permissions, filtering, or reposting are the thing that broke.",
                stats = listOf(
                    "Listener" to yesNo(runtimeSnapshot.listenerAccess),
                    "Notifications" to yesNo(runtimeSnapshot.appNotificationsEnabled),
                    "POST_NOTIFICATIONS" to yesNo(runtimeSnapshot.postNotificationsGranted),
                ),
            )
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Quick actions", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onOpenListenerSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open listener settings")
                    }
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open notification settings")
                    }
                    OutlinedButton(
                        onClick = onOpenBatteryOptimizationSettings,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open battery settings")
                    }
                    OutlinedButton(
                        onClick = onRequestListenerRebind,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Request listener rebind")
                    }
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Request notification permission")
                    }
                    TextButton(
                        onClick = onResetDiagnostics,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Reset diagnostics")
                    }
                }
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        "Runtime report",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    DiagnosticsRow("Listener access", yesNo(runtimeSnapshot.listenerAccess))
                    DiagnosticsRow("Monitoring enabled", yesNo(state.monitoringEnabled))
                    DiagnosticsRow(
                        "Battery optimizations ignored",
                        yesNo(runtimeSnapshot.ignoringBatteryOptimizations),
                    )
                    DiagnosticsRow("Forward ongoing notifications", yesNo(state.forwardOngoing))
                    DiagnosticsRow("Cancel original after clone", yesNo(state.cancelOriginal))
                    DiagnosticsRow("Monitored packages", state.monitoredPackages.size.toString())
                    DiagnosticsRow(
                        "Last lifecycle event",
                        formatWithTimestamp(state.diagnostics.lifecycleEvent, state.diagnostics.lifecycleAt),
                    )
                    DiagnosticsRow(
                        "Last callback package",
                        formatWithTimestamp(
                            state.diagnostics.lastCallbackPackage,
                            state.diagnostics.lastCallbackAt,
                        ),
                    )
                    DiagnosticsRow(
                        "Last forwarded package",
                        formatWithTimestamp(
                            state.diagnostics.lastForwardedPackage,
                            state.diagnostics.lastForwardedAt,
                        ),
                    )
                    DiagnosticsRow(
                        "Last skip",
                        formatWithTimestamp(
                            listOfNotNull(
                                state.diagnostics.lastSkipPackage,
                                state.diagnostics.lastSkipReason,
                            ).joinToString(" / ").ifBlank { null },
                            state.diagnostics.lastSkipAt,
                        ),
                    )
                    DiagnosticsRow(
                        "Last error",
                        formatWithTimestamp(
                            state.diagnostics.lastError,
                            state.diagnostics.lastErrorAt,
                        ),
                    )
                    DiagnosticsRow("Callback count", state.diagnostics.callbackCount.toString())
                    DiagnosticsRow("Forwarded count", state.diagnostics.forwardedCount.toString())
                }
            }
        }

        if (state.recentPackages.isNotEmpty()) {
            item {
                SuggestionCard(
                    title = "Observed packages",
                    description = "Recent packages seen by the listener. This list survives diagnostics resets so onboarding stays easy.",
                    packages = state.recentPackages,
                    enabled = false,
                    onChipClick = {},
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    state: AppPreferencesState,
    snackbarHostState: SnackbarHostState,
    onSetMonitoringEnabled: suspend (Boolean) -> Unit,
    onSetCancelOriginal: suspend (Boolean) -> Unit,
    onSetForwardOngoing: suspend (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            HeroCard(
                title = "Product switches, not hidden flags",
                description = "Settings now describe explicit behavior choices for the rewrite: whether monitoring is live, whether ongoing notifications are allowed, and whether the original should be cancelled after a clone succeeds.",
                stats = listOf(
                    "Monitoring" to yesNo(state.monitoringEnabled),
                    "Ongoing" to yesNo(state.forwardOngoing),
                    "Cancel original" to yesNo(state.cancelOriginal),
                ),
            )
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Forwarding behavior",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    SettingsToggleRow(
                        title = "Monitoring enabled",
                        body = "Master switch for the listener forwarding pipeline.",
                        checked = state.monitoringEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                onSetMonitoringEnabled(enabled)
                                snackbarHostState.showSnackbar(
                                    if (enabled) "Forwarding enabled" else "Forwarding paused"
                                )
                            }
                        },
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "Forward ongoing notifications",
                        body = "Allow cloning non-clearable notifications such as VPN or persistent service alerts.",
                        checked = state.forwardOngoing,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                onSetForwardOngoing(enabled)
                                snackbarHostState.showSnackbar(
                                    if (enabled) "Ongoing notifications can now be forwarded"
                                    else "Ongoing notifications will be skipped"
                                )
                            }
                        },
                    )
                    HorizontalDivider()
                    SettingsToggleRow(
                        title = "Cancel original after clone",
                        body = "Experimental. Leave this off until the high-fidelity clone path is proven stable on-device.",
                        checked = state.cancelOriginal,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                onSetCancelOriginal(enabled)
                                snackbarHostState.showSnackbar(
                                    if (enabled) "Original notifications will be cancelled after cloning"
                                    else "Original notifications will remain visible"
                                )
                            }
                        },
                    )
                }
            }
        }

        item {
            EmptyStateCard(
                title = "Release builds keep diagnostics",
                body = "That is an intentional product requirement now. Diagnostics are part of supportability, not a developer-only mode."
            )
        }
    }
}

@Composable
private fun HeroCard(
    title: String,
    description: String,
    stats: List<Pair<String, String>>,
) {
    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary,
                        )
                    )
                )
                .padding(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    stats.forEach { (label, value) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusSummaryCard(runtimeSnapshot: RuntimeSnapshot) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Runtime essentials",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "These checks capture the common reasons forwarding appears broken on-device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill("Listener", runtimeSnapshot.listenerAccess)
                StatusPill("App notifications", runtimeSnapshot.appNotificationsEnabled)
                StatusPill("Permission", runtimeSnapshot.postNotificationsGranted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    title: String,
    description: String,
    packages: List<String>,
    enabled: Boolean,
    onChipClick: (String) -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                packages.forEach { packageName ->
                    if (enabled) {
                        AssistChip(
                            onClick = { onChipClick(packageName) },
                            label = { Text(packageName) },
                        )
                    } else {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            enabled = false,
                            label = { Text(packageName) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyStateCard(title: String, body: String) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, active: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (active) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$label: ${yesNo(active)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun DiagnosticsRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun yesNo(value: Boolean): String = if (value) "Yes" else "No"

private fun formatWithTimestamp(value: String?, timestamp: Long?): String {
    val body = value?.takeIf { it.isNotBlank() } ?: "None"
    val time = timestamp?.let(::formatTimestamp) ?: "Never"
    return "$body ($time)"
}

private fun formatTimestamp(timestamp: Long): String {
    return DateTimeFormatter.ofPattern("MMM d, uuuu HH:mm:ss", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(timestamp))
}
