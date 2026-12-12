package com.ddiary.common

/** Separate from [Clock] so UTC-only external sources can resolve historical offsets (docs/adr/0005). */
interface LocalOffsetResolver {
    fun offsetSecondsAt(utcEpochMs: Long): Int
}
