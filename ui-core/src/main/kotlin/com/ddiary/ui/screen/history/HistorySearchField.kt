package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography

/** Local-only History search field with the spec hint and label (UI spec 0004). */
@Composable
internal fun historySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val label = stringResource(R.string.history_search_content_description)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        placeholder = {
            Text(
                text = stringResource(R.string.history_search_hint),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_history_search),
                contentDescription = null,
            )
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = typography.body,
    )
}
