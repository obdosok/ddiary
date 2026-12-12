package com.ddiary.common

interface Clock {
    fun nowUtcEpochMs(): Long

    fun currentUtcOffsetSeconds(): Int
}
