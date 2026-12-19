package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * The Watch server row of UI spec 0015 section 2: the switch, the port field (1024–65535; an invalid
 * entry is marked and not saved) and the state line. The field is shown while the switch is on.
 */
@Composable
internal fun watchServerRow(setting: WatchServerSetting, actions: BackgroundActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(modifier = Modifier.fillMaxWidth()) {
        switchRow(
            label = stringResource(R.string.background_watch_server),
            checked = setting.enabled,
            onCheckedChange = actions.onWatchEnabledChange,
        )
        val stateLine = when (setting.status) {
            WatchServerStatus.LISTENING -> stringResource(R.string.background_watch_listening, setting.port)
            WatchServerStatus.BUSY -> stringResource(R.string.background_watch_busy, setting.port)
            WatchServerStatus.OFF -> stringResource(R.string.background_watch_off)
        }
        Text(text = stateLine, style = typography.meta, color = colors.glucoseUnit)
        Text(
            text = stringResource(R.string.background_watch_helper),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
        if (setting.enabled) watchPortField(setting.port, actions.onWatchPortChange)
    }
}

@Composable
private fun watchPortField(port: Int, onPortChange: (Int) -> Unit) {
    var text by rememberSaveable(port) { mutableStateOf(port.toString()) }
    val parsed = parseWatchPort(text)
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            parseWatchPort(it)?.let(onPortChange)
        },
        label = { Text(stringResource(R.string.background_watch_port)) },
        isError = parsed == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .padding(vertical = DdiaryDimensions.space2),
    )
}
