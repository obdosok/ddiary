package com.ddiary.ui.extension

/**
 * One more meta line of a Home stat tile and the text appended to the tile's spoken description; both are
 * already formatted by the caller (UI spec 0013 section 2). A null slot leaves the tile unchanged.
 */
class HomeTileLine(val text: String, val spokenSuffix: String)
