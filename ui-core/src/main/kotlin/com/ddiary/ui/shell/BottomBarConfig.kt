package com.ddiary.ui.shell

/** Bottom-bar items, selection, and callbacks supplied by the owning app shell. */
data class BottomBarConfig(
    val selectedItem: BottomBarItem,
    val items: List<BottomBarItem>,
    val onItemSelected: (BottomBarItem) -> Unit,
    val onAddClicked: () -> Unit,
)
