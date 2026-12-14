package com.ddiary.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Bottom bar around the centre ＋ slot: the first half of [items] sits left of ＋ and the rest
 * right of it, so `store` shows Home · History · ＋ · Settings
 * (docs/specs/ui/0013-home-and-app-shell.md).
 */
@Composable
internal fun bottomBar(config: BottomBarConfig) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        val splitIndex = (config.items.size + 1) / 2
        config.items.take(splitIndex).forEach { item ->
            destinationItem(item = item, selectedItem = config.selectedItem, onItemSelected = config.onItemSelected)
        }
        addButton(onAddClicked = config.onAddClicked)
        config.items.drop(splitIndex).forEach { item ->
            destinationItem(item = item, selectedItem = config.selectedItem, onItemSelected = config.onItemSelected)
        }
    }
}

@Composable
private fun RowScope.destinationItem(
    item: BottomBarItem,
    selectedItem: BottomBarItem,
    onItemSelected: (BottomBarItem) -> Unit,
) {
    NavigationBarItem(
        selected = selectedItem == item,
        onClick = { onItemSelected(item) },
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        icon = {
            Icon(
                painter = painterResource(item.iconRes),
                contentDescription = null,
            )
        },
        label = { barLabel(item) },
        colors = barItemColors(),
    )
}

@Composable
private fun RowScope.addButton(onAddClicked: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = DdiaryDimensions.minTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        FilledIconButton(
            onClick = onAddClicked,
            modifier = Modifier.size(DdiaryDimensions.minTouchTarget),
            shape = MaterialTheme.shapes.medium,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_nav_add),
                contentDescription = stringResource(R.string.nav_add_content_description),
            )
        }
    }
}

@Composable
private fun barLabel(item: BottomBarItem) {
    Text(
        text = stringResource(item.labelRes),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun barItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedTextColor = MaterialTheme.colorScheme.onSurface,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
)
