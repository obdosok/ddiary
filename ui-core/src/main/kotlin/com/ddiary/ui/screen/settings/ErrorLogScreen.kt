package com.ddiary.ui.screen.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.common.Severity
import com.ddiary.ui.R
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val TRACE_CHIP_CHARS = 8
private const val TEXT_PLAIN = "text/plain"

/** Error log per UI spec 0005 section 10: the app's own log, Problems by default, with a manual Share. */
@Composable
fun errorLogScreen(
    viewModel: ErrorLogViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.onScreenOpened() }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is ErrorLogUiEffect.Share) {
                try {
                    context.startActivity(shareChooser(context, effect.file))
                } catch (failure: IllegalArgumentException) {
                    viewModel.onShareLaunchFailed(failure)
                } catch (failure: ActivityNotFoundException) {
                    viewModel.onShareLaunchFailed(failure)
                } catch (failure: SecurityException) {
                    viewModel.onShareLaunchFailed(failure)
                }
            }
        }
    }
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(modifier = modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier.fillMaxSize().padding(contentPadding).padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.settings_error_log),
                    style = typography.title,
                    color = colors.glucoseValue,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TextButton(
                    onClick = viewModel::onShareClicked,
                    enabled = !state.isExporting,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                ) { Text(text = stringResource(R.string.error_log_share), style = typography.label) }
            }
            filterChips(state, viewModel)
            if (state.exportFailed) messageText(R.string.error_log_export_failed)
            errorLogBody(state, viewModel)
        }
    }
}

private fun shareChooser(context: android.content.Context, file: File): Intent {
    // The log export shares the meal-photo FileProvider; its `log-export/` cache-path is in each app's file_paths.xml.
    val authority = context.packageName + MealPhotoSupport.FILE_AUTHORITY_SUFFIX
    val uri = FileProvider.getUriForFile(context, authority, file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(TEXT_PLAIN)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun filterChips(state: ErrorLogUiState, viewModel: ErrorLogViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val chipModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        val trace = state.traceFilter
        if (trace != null) {
            FilterChip(
                selected = true,
                onClick = viewModel::onTraceFilterCleared,
                modifier = chipModifier,
                label = {
                    Text(text = stringResource(R.string.error_log_trace_chip, trace.take(TRACE_CHIP_CHARS)))
                },
                trailingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.error_log_trace_clear),
                    )
                },
            )
            return
        }
        listOf(
            ErrorLogFilter.PROBLEMS to R.string.error_log_filter_problems,
            ErrorLogFilter.ALL to R.string.error_log_filter_all,
        ).forEach { (filter, label) ->
            FilterChip(
                selected = state.filter == filter,
                onClick = { viewModel.onFilterSelected(filter) },
                modifier = chipModifier,
                label = { Text(text = stringResource(label), style = typography.label) },
            )
        }
    }
}

@Composable
private fun errorLogBody(state: ErrorLogUiState, viewModel: ErrorLogViewModel) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    when {
        state.isLoading -> Unit
        state.readFailed -> {
            messageText(R.string.error_log_read_failed)
            TextButton(
                onClick = viewModel::onRetryLoad,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) { Text(text = stringResource(R.string.common_retry), style = typography.label) }
        }
        state.rows.isEmpty() -> Text(text = stringResource(R.string.error_log_empty), style = typography.body)
        else -> {
            val formatter = rememberTimeFormatter()
            LazyColumn(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                items(state.rows, key = { it.index }) { row ->
                    logRow(
                        record = row.record,
                        timeText = formatter.format(row.localTime()),
                        expanded = state.expandedIndex == row.index,
                        onClick = { viewModel.onRowClicked(row.index) },
                        onShowTrace = { viewModel.onShowTraceClicked(row.record.traceId) },
                    )
                }
            }
        }
    }
}

private fun ErrorLogRow.localTime() =
    Instant.ofEpochMilli(record.utcEpochMs).atOffset(ZoneOffset.ofTotalSeconds(utcOffsetSeconds))

@Composable
private fun rememberTimeFormatter(): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale)
    }
}

@Composable
private fun messageText(messageRes: Int) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(messageRes),
        style = typography.body,
        color = colors.validationError,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun logRow(
    record: ErrorLogEntry,
    timeText: String,
    expanded: Boolean,
    onClick: () -> Unit,
    onShowTrace: () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        Text(
            text = "$timeText · ${stringResource(levelLabel(record.severity))}",
            style = typography.meta,
            color = colors.glucoseUnit,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
            Text(
                text = record.eventCode,
                style = typography.body,
                fontFamily = FontFamily.Monospace,
                color = colors.glucoseValue,
            )
            if (record.repeatCount > 1) {
                Text(text = stringResource(R.string.error_log_repeat, record.repeatCount), style = typography.body)
            }
        }
        record.errorType?.let { Text(text = it, style = typography.meta, color = colors.glucoseUnit) }
        if (expanded) logDetails(record, onShowTrace)
    }
}

@Composable
private fun logDetails(record: ErrorLogEntry, onShowTrace: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = "${stringResource(R.string.error_log_trace_id)}: ${record.traceId}",
        style = typography.meta,
        fontFamily = FontFamily.Monospace,
    )
    record.stackTrace?.let { stackTrace ->
        SelectionContainer {
            Text(text = stackTrace, style = typography.meta, fontFamily = FontFamily.Monospace)
        }
    }
    TextButton(onClick = onShowTrace, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
        Text(text = stringResource(R.string.error_log_show_trace), style = typography.label)
    }
}

private fun levelLabel(severity: Severity): Int = when (severity) {
    Severity.ERROR -> R.string.error_log_level_error
    Severity.WARN -> R.string.error_log_level_warn
    Severity.INFO -> R.string.error_log_level_info
    Severity.DEBUG -> R.string.error_log_level_debug
}
