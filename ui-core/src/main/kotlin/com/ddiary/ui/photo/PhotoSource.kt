package com.ddiary.ui.photo

/**
 * An image to read: a camera cache file or a picked image, as a URI string. It is never logged; [temporary] marks
 * the camera cache file that the capture step deletes after reading it (UI spec 0003 section 9).
 */
class PhotoSource(val uri: String, val temporary: Boolean) {
    override fun toString(): String = "PhotoSource"
}
