package com.ddiary.cgmdirect

sealed interface Oop2Outcome<out T> {
    data class Ok<T>(val value: T) : Oop2Outcome<T>

    data class Refused(val reason: RefusalReason) : Oop2Outcome<Nothing>
}
