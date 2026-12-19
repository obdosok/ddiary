package com.ddiary.ui.extension

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.ddiary.domain.SourceId

/**
 * Optional text for the reading header's source line (info popup) of readings from a source other
 * than the companion and manual entries: given the reading's [SourceId] and its age text it returns
 * the whole line, or `null` to keep the plain age. The default is `null`, so `:app-store` is
 * unchanged; `:app-full` provides it for `cgm_direct` (UI spec 0010 section 8). A composition local,
 * not a `ChartSlots` member, because the slot only reaches the header's popup.
 */
val LocalHeaderSourceLabel = staticCompositionLocalOf<(@Composable (SourceId, String) -> String?)?> { null }
