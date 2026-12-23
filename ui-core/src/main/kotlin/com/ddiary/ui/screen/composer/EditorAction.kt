package com.ddiary.ui.screen.composer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** One action of an editor: an icon over its caption. */
internal class EditorAction(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    val onClick: () -> Unit,
)

internal fun repeatAction(onClick: () -> Unit) =
    EditorAction(R.string.editor_action_repeat, R.drawable.ic_action_repeat, onClick)

internal fun onChartAction(onClick: () -> Unit) =
    EditorAction(R.string.editor_action_on_chart, R.drawable.ic_action_on_chart, onClick)

/** Equal buttons in one row under an editor's form (UI specs 0003 section 2a and 0013); nothing when empty. */
@Composable
internal fun editorActionRow(actions: List<EditorAction>, enabled: Boolean) {
    if (actions.isEmpty()) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        actions.forEach { action ->
            OutlinedButton(
                onClick = action.onClick,
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                // No side padding: a caption must not break inside a word at a large font.
                contentPadding = PaddingValues(vertical = DdiaryDimensions.space1),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = DdiaryDimensions.listRowMinHeight),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painter = painterResource(action.iconRes), contentDescription = null)
                    Text(
                        text = stringResource(action.labelRes),
                        style = typography.meta,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** The editor's Delete: a bin left of Save, which asks before it deletes. */
@Composable
internal fun deleteButton(enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(DdiaryDimensions.primaryActionHeight),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_action_delete),
            contentDescription = stringResource(R.string.composer_delete),
            tint = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
        )
    }
}
