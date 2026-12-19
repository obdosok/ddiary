package com.ddiary.cgmdirect

import java.io.IOException

interface Oop2PinStore {
    @Throws(IOException::class)
    fun pinned(): String?

    @Throws(IOException::class)
    fun pin(digest: String)
}
