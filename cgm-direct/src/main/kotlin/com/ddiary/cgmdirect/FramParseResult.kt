package com.ddiary.cgmdirect

sealed interface FramParseResult {
    data class Parsed(val image: FramImage) : FramParseResult

    data class Rejected(val reason: FramRejection) : FramParseResult
}
