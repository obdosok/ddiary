package com.ddiary.app.full

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.settings.AlertSystemStatus
import com.ddiary.ui.full.settings.GlucoseAlertSettingsActions
import com.ddiary.ui.full.settings.GlucoseAlertSettingsViewModel
import com.ddiary.ui.full.settings.glucoseAlertSettingsScreen
import com.ddiary.ui.full.settings.glucoseAlertsRow
import com.ddiary.ui.screen.settings.BackgroundSystem

/** What the glucose alert settings screen reads from and opens in the system (UI spec 0017 sections 3 and 5). */
internal interface AlertSettingsSystem {
    fun read(): AlertSystemStatus

    fun openNotificationSettings()

    fun openDndAccessSettings()

    /** Turns on the "Background updates" setting of UI spec 0015, which the alerts run in. */
    fun turnOnBackgroundUpdates()
}

internal class AndroidAlertSettingsSystem(
    private val context: Context,
    private val background: BackgroundSystem,
) : AlertSettingsSystem {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun read() = AlertSystemStatus(
        notificationsOff = !NotificationManagerCompat.from(context).areNotificationsEnabled(),
        backgroundUpdatesOff = !background.read().enabled,
        dndAllowed = manager.isNotificationPolicyAccessGranted,
    )

    override fun openNotificationSettings() = background.openNotificationSettings()

    /** Falls back to the app's own details page on a phone without the policy access page. */
    override fun openDndAccessSettings() {
        try {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    override fun turnOnBackgroundUpdates() = background.setEnabled(true)
}

/** The alert settings state holder with its system port, passed to the shell as one unit. */
internal class AlertSettingsHost(
    val viewModel: GlucoseAlertSettingsViewModel,
    val system: AlertSettingsSystem,
    val open: MutableState<Boolean>,
)

/** Builds the alert settings state holder around the shared Level B store and target range. */
internal fun DdiaryApplication.alertSettingsViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        GlucoseAlertSettingsViewModel(
            store = SharedPreferencesLevelBSettingsStore(this@alertSettingsViewModelFactory),
            observeTargetRange = levelB.observeTargetRange,
            idGenerator = logging.idGenerator,
            clock = logging.clock,
            logger = logging.logger,
        )
    }
}

/** The "Glucose alerts" row of the full Settings block; it opens the alert settings overlay. */
@Composable
internal fun alertsRow(host: AlertSettingsHost) {
    val state by host.viewModel.state.collectAsStateWithLifecycle()
    glucoseAlertsRow(
        lowEnabled = state.settings.lowEnabled,
        highEnabled = state.settings.highEnabled,
        onClick = { host.open.value = true },
    )
}

/** The alert settings overlay of the shell, in the Settings screen's display unit. */
@Composable
internal fun alertSettingsOverlay(settings: SettingsViewModels): Boolean {
    if (!settings.alerts.open.value) return false
    val unit = settings.settings.state.collectAsStateWithLifecycle().value.displayUnit
    return alertSettingsOverlay(settings.alerts, unit)
}

/** The alert settings host of the shell: its state holder, the system status port and whether it is open. */
@Composable
internal fun rememberAlertSettingsHost(application: DdiaryApplication) = AlertSettingsHost(
    viewModel = viewModel(
        key = "alert-settings",
        factory = remember(application) { application.alertSettingsViewModelFactory() },
    ),
    system = remember(application) { AndroidAlertSettingsSystem(application, application.backgroundSystem) },
    open = rememberSaveable { mutableStateOf(false) },
)

/**
 * The alert settings screen over the shell, opened from the Settings row. The system status is read again
 * each time the screen resumes, because the user changes it in a system screen. Returns true while it is open.
 */
@Composable
internal fun alertSettingsOverlay(host: AlertSettingsHost, unit: DisplayUnit): Boolean {
    val open = host.open
    if (!open.value) return false
    val state by host.viewModel.state.collectAsStateWithLifecycle()
    var status by remember(host) { mutableStateOf(host.system.read()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = host.system.read() }
    BackHandler { open.value = false }
    val viewModel = host.viewModel
    val system = host.system
    val actions = GlucoseAlertSettingsActions(
        onBack = { open.value = false },
        onLowEnabledChanged = viewModel::onLowEnabledChanged,
        onHighEnabledChanged = viewModel::onHighEnabledChanged,
        onRescuePauseEnabledChanged = viewModel::onRescuePauseEnabledChanged,
        onPickerOpen = viewModel::onPickerOpen,
        onPickerChosen = viewModel::onPickerChosen,
        onPickerCancel = viewModel::onPickerCancel,
        onOpenNotificationSettings = system::openNotificationSettings,
        onTurnOnBackgroundUpdates = {
            system.turnOnBackgroundUpdates()
            status = system.read()
        },
        onOpenDndSettings = system::openDndAccessSettings,
    )
    Scaffold { padding -> glucoseAlertSettingsScreen(state, status, actions, unit, padding) }
    return true
}
