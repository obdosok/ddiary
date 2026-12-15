package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Catalog list of the form's insulin choices; the current one is checked and an outside tap keeps
 * the previous selection (docs/specs/ui/0002-manual-insulin-logging.md section 4).
 */
@Composable
internal fun insulinPicker(
    insulins: List<InsulinCatalogEntry>,
    selectedId: String?,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.insulin_picker_title), style = typography.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                insulins.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DdiaryDimensions.minTouchTarget)
                            .clickable { onSelected(entry.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = entry.id == selectedId, onClick = null)
                        Text(text = entry.name, style = typography.body)
                    }
                }
            }
        },
        confirmButton = {},
    )
}
